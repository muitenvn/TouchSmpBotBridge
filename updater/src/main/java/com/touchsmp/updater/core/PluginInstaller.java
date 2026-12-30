package com.touchsmp.updater.core;

import com.touchsmp.updater.config.UpdaterConfig;
import com.touchsmp.updater.model.UpdateTarget;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Handles locating installed plugin JARs, validating staged JARs & .mcpack files,
 * first-time installs for missing targets (e.g., TouchSmpOptimizer), safe atomic
 * self-updates via Paper's plugins/update/<running-jar-name>, and swapping other
 * plugins on shutdown (onDisable).
 *
 * NEVER deletes configs/data/secrets and NEVER deletes its own JAR in onDisable().
 */
public class PluginInstaller {
    public record InstalledPlugin(String name, String version, File jarFile) {}
    public record PendingUpdate(String pluginName, String targetVersion, String oldJarName, String stagedJarRel, String newJarName) {}
    public record PendingExtra(String pluginName, String stagedRel, String destPath, String type) {}

    private final JavaPlugin plugin;
    private final UpdaterConfig config;
    private final File pluginsDir;
    private final File stagedDir;
    private final File pendingFile;
    private final Map<String, PendingUpdate> pendingPlugins = new LinkedHashMap<>();
    private final List<PendingExtra> pendingExtras = new ArrayList<>();
    private String selfPendingVersion = "";
    private String selfPendingFileName = "";

    public PluginInstaller(JavaPlugin plugin, UpdaterConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.pluginsDir = plugin.getDataFolder().getParentFile();
        this.stagedDir = new File(plugin.getDataFolder(), "staged");
        this.pendingFile = new File(plugin.getDataFolder(), "pending.yml");
        loadPending();
        // If Paper already swapped us into the staged self-update version, clear the pending flag cleanly.
        if (!selfPendingVersion.isEmpty()
                && GitHubReleaseClient.compareVersions(getOwnVersion(plugin), selfPendingVersion) >= 0) {
            plugin.getLogger().info("[SelfUpdate] Successfully running TouchSmpAutoUpdater v" + getOwnVersion(plugin) + "!");
            selfPendingVersion = "";
            selfPendingFileName = "";
            savePending();
        }
    }

    /**
     * Reads this plugin's version from plugin.yml metadata (Paper getPluginMeta().getVersion(),
     * falling back to Spigot getDescription().getVersion()) — NEVER from the JAR filename.
     */
    public static String getOwnVersion(JavaPlugin plugin) {
        try {
            Method m = plugin.getClass().getMethod("getPluginMeta");
            Object meta = m.invoke(plugin);
            if (meta != null) {
                Method vm = meta.getClass().getMethod("getVersion");
                Object v = vm.invoke(meta);
                if (v != null && !String.valueOf(v).isBlank()) {
                    return String.valueOf(v).trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return plugin.getDescription().getVersion();
    }

    /**
     * Resolves the exact running JAR file of TouchSmpAutoUpdater on disk so Paper's
     * plugins/update/<same-filename> atomic swap always matches the real file.
     */
    public File getOwnJarFile() {
        try {
            URI uri = plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI();
            File f = new File(uri);
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                return f;
            }
        } catch (Throwable ignored) {
        }
        InstalledPlugin scanned = scanInstalledPlugins().get(plugin.getName().toLowerCase(Locale.ROOT));
        return scanned != null ? scanned.jarFile() : null;
    }

    public Map<String, InstalledPlugin> scanInstalledPlugins() {
        Map<String, InstalledPlugin> map = new LinkedHashMap<>();
        File[] files = pluginsDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (files == null) return map;
        for (File f : files) {
            Map<String, Object> yml = readPluginYml(f);
            if (yml == null) continue;
            String name = str(yml.get("name"));
            String ver = str(yml.get("version"));
            if (!name.isEmpty()) {
                map.put(name.toLowerCase(Locale.ROOT), new InstalledPlugin(name, ver, f));
            }
        }
        return map;
    }

    public void validateJar(File jarFile, String expectedPluginName) throws IOException {
        Map<String, Object> yml = readPluginYml(jarFile);
        if (yml == null) {
            throw new IOException("Missing or unreadable plugin.yml in " + jarFile.getName());
        }
        String foundName = str(yml.get("name"));
        if (!foundName.equalsIgnoreCase(expectedPluginName)) {
            throw new IOException("plugin.yml name mismatch: expected " + expectedPluginName + ", got " + foundName);
        }
        if (foundName.equalsIgnoreCase(plugin.getName())) {
            throw new IOException("Self-update JAR must be validated via validateSelfJar() and staged in plugins/update/");
        }
    }

    public void validateSelfJar(File jarFile) throws IOException {
        Map<String, Object> yml = readPluginYml(jarFile);
        if (yml == null) {
            throw new IOException("Missing or unreadable plugin.yml in " + jarFile.getName());
        }
        String foundName = str(yml.get("name"));
        if (!foundName.equalsIgnoreCase(plugin.getName())) {
            throw new IOException("Self-update plugin.yml name mismatch: expected " + plugin.getName() + ", got " + foundName);
        }
        if (str(yml.get("version")).isEmpty()) {
            throw new IOException("Self-update plugin.yml missing version in " + jarFile.getName());
        }
    }

    public void validateMcpack(File packFile) throws IOException {
        try (ZipFile zip = new ZipFile(packFile)) {
            if (zip.getEntry("manifest.json") == null) {
                throw new IOException("Invalid .mcpack: missing manifest.json");
            }
            if (zip.getEntry("ui/server_form.json") == null) {
                throw new IOException("Invalid .mcpack: missing ui/server_form.json");
            }
        }
    }

    public File stageFilePath(String pluginName, String fileName) {
        return new File(new File(stagedDir, sanitize(pluginName)), fileName);
    }

    /**
     * Stages a verified self-update directly into plugins/update/<exact-running-jar-name>
     * so Paper atomically replaces TouchSmpAutoUpdater on next restart.
     * NEVER deletes the currently running JAR in onDisable().
     */
    public synchronized String stageSelfUpdateToPaperFolder(File stagedJar, String targetVersion) throws IOException {
        validateSelfJar(stagedJar);
        File ownJar = getOwnJarFile();
        if (ownJar == null) {
            throw new IOException("Cannot locate running JAR filename for " + plugin.getName());
        }
        File updateDir = new File(pluginsDir, "update");
        if (!updateDir.exists() && !updateDir.mkdirs()) {
            throw new IOException("Cannot create plugins/update/");
        }
        Path dest = new File(updateDir, ownJar.getName()).toPath();
        Files.copy(stagedJar.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(stagedJar.toPath());
        selfPendingVersion = targetVersion;
        selfPendingFileName = ownJar.getName();
        savePending();
        return ownJar.getName();
    }

    public synchronized void recordPendingPlugin(String pluginName, String version, File oldJar, File stagedJar, String newJarName) {
        String rel = plugin.getDataFolder().toPath().relativize(stagedJar.toPath()).toString().replace('\\', '/');
        String oldName = oldJar != null ? oldJar.getName() : "";
        pendingPlugins.put(pluginName.toLowerCase(Locale.ROOT),
                new PendingUpdate(pluginName, version, oldName, rel, newJarName));
        savePending();
    }

    public synchronized void recordPendingExtra(String pluginName, File stagedFile, UpdateTarget.ExtraAsset extra) {
        String rel = plugin.getDataFolder().toPath().relativize(stagedFile.toPath()).toString().replace('\\', '/');
        pendingExtras.removeIf(e -> e.pluginName().equalsIgnoreCase(pluginName) && e.destPath().equals(extra.dest()));
        pendingExtras.add(new PendingExtra(pluginName, rel, extra.dest(), extra.type()));
        savePending();
    }

    public synchronized PendingUpdate getPending(String pluginName) {
        return pendingPlugins.get(pluginName.toLowerCase(Locale.ROOT));
    }

    public synchronized String getSelfPendingVersion() {
        return selfPendingVersion;
    }

    public synchronized int getPendingCount() {
        return pendingPlugins.size() + pendingExtras.size() + (selfPendingVersion.isEmpty() ? 0 : 1);
    }

    /**
     * Called during onDisable() for non-self plugins only.
     * Supports BOTH replacing an existing JAR AND first-time installing a missing plugin (oldJarName="").
     * NEVER touches or deletes TouchSmpAutoUpdater's own JAR!
     */
    public synchronized void applyPendingOnShutdown() {
        if (pendingPlugins.isEmpty() && pendingExtras.isEmpty()) return;

        String strategy = config.getReplaceStrategy();
        File ownJar = getOwnJarFile();
        List<String> appliedPlugins = new ArrayList<>();

        for (Map.Entry<String, PendingUpdate> entry : pendingPlugins.entrySet()) {
            PendingUpdate p = entry.getValue();
            // Absolute safety guard: NEVER replace or delete our own JAR in onDisable!
            if (p.pluginName().equalsIgnoreCase(plugin.getName())) continue;

            File staged = new File(plugin.getDataFolder(), p.stagedJarRel());
            if (!staged.exists()) {
                plugin.getLogger().warning("Staged JAR missing for " + p.pluginName() + ": " + staged);
                continue;
            }
            boolean freshInstall = p.oldJarName() == null || p.oldJarName().isBlank();
            File newJar = new File(pluginsDir, p.newJarName());
            File oldJar = freshInstall ? null : new File(pluginsDir, p.oldJarName());

            if (ownJar != null && (newJar.equals(ownJar) || (oldJar != null && oldJar.equals(ownJar)))) {
                plugin.getLogger().warning("[Apply] Safety guard blocked touching running updater JAR!");
                continue;
            }

            try {
                validateJar(staged, p.pluginName());
                if (freshInstall) {
                    Files.move(staged.toPath(), newJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    appliedPlugins.add(entry.getKey());
                    plugin.getLogger().info("[Apply] Installed NEW plugin " + newJar.getName()
                            + " (v" + p.targetVersion() + ") into plugins/.");
                } else if ("paper-update-folder".equals(strategy)) {
                    copyToPaperUpdateFolder(oldJar, staged);
                    appliedPlugins.add(entry.getKey());
                    plugin.getLogger().info("[Apply] Queued " + p.pluginName() + " v" + p.targetVersion()
                            + " in plugins/update/" + oldJar.getName() + " (Paper atomic swap).");
                } else {
                    boolean oldRemoved = !oldJar.exists() || oldJar.equals(newJar) || oldJar.delete();
                    if (oldRemoved) {
                        Files.move(staged.toPath(), newJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        appliedPlugins.add(entry.getKey());
                        plugin.getLogger().info("[Apply] Replaced " + oldJar.getName() + " -> " + newJar.getName()
                                + " (v" + p.targetVersion() + "). Configs & data untouched!");
                    } else {
                        copyToPaperUpdateFolder(oldJar, staged);
                        appliedPlugins.add(entry.getKey());
                        plugin.getLogger().info("[Apply] Old JAR locked — fell back to plugins/update/" + oldJar.getName()
                                + " for v" + p.targetVersion() + ".");
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[Apply] Failed for " + p.pluginName() + ": " + e.getMessage());
            }
        }
        for (String k : appliedPlugins) {
            pendingPlugins.remove(k);
        }

        List<PendingExtra> remainingExtras = new ArrayList<>();
        for (PendingExtra ex : pendingExtras) {
            File staged = new File(plugin.getDataFolder(), ex.stagedRel());
            if (!staged.exists()) continue;
            File dest = resolveRelativeToPlugins(ex.destPath());
            try {
                if ("mcpack".equals(ex.type())) {
                    validateMcpack(staged);
                }
                if (dest.getParentFile() != null && !dest.getParentFile().exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dest.getParentFile().mkdirs();
                }
                Files.copy(staged.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(staged.toPath());
                plugin.getLogger().info("[Apply] Updated companion asset -> " + dest.getPath());
            } catch (Exception e) {
                plugin.getLogger().warning("[Apply] Companion asset failed (" + ex.destPath() + "): " + e.getMessage());
                remainingExtras.add(ex);
            }
        }
        pendingExtras.clear();
        pendingExtras.addAll(remainingExtras);
        savePending();
    }

    private void copyToPaperUpdateFolder(File oldJar, File stagedJar) throws IOException {
        File updateDir = new File(pluginsDir, "update");
        if (!updateDir.exists() && !updateDir.mkdirs()) {
            throw new IOException("Cannot create plugins/update/");
        }
        Path target = new File(updateDir, oldJar.getName()).toPath();
        Files.copy(stagedJar.toPath(), target, StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(stagedJar.toPath());
    }

    private File resolveRelativeToPlugins(String relOrAbs) {
        File f = new File(relOrAbs);
        if (f.isAbsolute()) return f;
        return new File(pluginsDir, relOrAbs);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readPluginYml(File jarFile) {
        try (ZipFile zip = new ZipFile(jarFile)) {
            ZipEntry entry = zip.getEntry("plugin.yml");
            if (entry == null) return null;
            try (InputStream in = zip.getInputStream(entry)) {
                Object parsed = new Yaml().load(in);
                if (parsed instanceof Map<?, ?> m) {
                    return (Map<String, Object>) m;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private synchronized void loadPending() {
        pendingPlugins.clear();
        pendingExtras.clear();
        selfPendingVersion = "";
        selfPendingFileName = "";
        if (!pendingFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(pendingFile);
        selfPendingVersion = y.getString("self-update.version", "").trim();
        selfPendingFileName = y.getString("self-update.file", "").trim();
        ConfigurationSection pSec = y.getConfigurationSection("plugins");
        if (pSec != null) {
            for (String k : pSec.getKeys(false)) {
                ConfigurationSection s = pSec.getConfigurationSection(k);
                if (s == null) continue;
                pendingPlugins.put(k.toLowerCase(Locale.ROOT), new PendingUpdate(
                        s.getString("name", k),
                        s.getString("version", ""),
                        s.getString("old-jar", ""),
                        s.getString("staged", ""),
                        s.getString("new-jar", "")
                ));
            }
        }
        for (Map<?, ?> em : y.getMapList("extras")) {
            pendingExtras.add(new PendingExtra(
                    str(em.get("plugin")),
                    str(em.get("staged")),
                    str(em.get("dest")),
                    str(em.get("type"))
            ));
        }
    }

    private synchronized void savePending() {
        YamlConfiguration y = new YamlConfiguration();
        if (!selfPendingVersion.isEmpty()) {
            y.set("self-update.version", selfPendingVersion);
            y.set("self-update.file", selfPendingFileName);
        }
        for (Map.Entry<String, PendingUpdate> e : pendingPlugins.entrySet()) {
            PendingUpdate p = e.getValue();
            String base = "plugins." + e.getKey() + ".";
            y.set(base + "name", p.pluginName());
            y.set(base + "version", p.targetVersion());
            y.set(base + "old-jar", p.oldJarName());
            y.set(base + "staged", p.stagedJarRel());
            y.set(base + "new-jar", p.newJarName());
        }
        List<Map<String, String>> exList = new ArrayList<>();
        for (PendingExtra ex : pendingExtras) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("plugin", ex.pluginName());
            m.put("staged", ex.stagedRel());
            m.put("dest", ex.destPath());
            m.put("type", ex.type());
            exList.add(m);
        }
        y.set("extras", exList);
        try {
            if (!plugin.getDataFolder().exists()) {
                //noinspection ResultOfMethodCallIgnored
                plugin.getDataFolder().mkdirs();
            }
            y.save(pendingFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save pending.yml: " + e.getMessage());
        }
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }
}
