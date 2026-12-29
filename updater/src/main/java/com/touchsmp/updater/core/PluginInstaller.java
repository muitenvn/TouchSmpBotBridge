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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Handles locating installed plugin JARs, validating staged JARs & .mcpack files,
 * recording pending replacements in pending.yml, and safely swapping old -> new
 * on server shutdown (onDisable) with automatic fallback to plugins/update/<oldName>.
 * NEVER deletes configs/data/secrets and NEVER touches TouchSmpAutoUpdater itself.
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

    public PluginInstaller(JavaPlugin plugin, UpdaterConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.pluginsDir = plugin.getDataFolder().getParentFile();
        this.stagedDir = new File(plugin.getDataFolder(), "staged");
        this.pendingFile = new File(plugin.getDataFolder(), "pending.yml");
        loadPending();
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
            throw new IOException("Refusing to stage self-update for " + plugin.getName());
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

    public synchronized void recordPendingPlugin(String pluginName, String version, File oldJar, File stagedJar, String newJarName) {
        String rel = plugin.getDataFolder().toPath().relativize(stagedJar.toPath()).toString().replace('\\', '/');
        pendingPlugins.put(pluginName.toLowerCase(Locale.ROOT),
                new PendingUpdate(pluginName, version, oldJar.getName(), rel, newJarName));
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

    public synchronized int getPendingCount() {
        return pendingPlugins.size() + pendingExtras.size();
    }

    /**
     * Called during onDisable() so old plugin classes are already loaded and JVM is shutting down.
     * Deletes old versioned JAR & moves new JAR cleanly into plugins/ (no duplicates!).
     * Falls back automatically to plugins/update/<oldName> if the OS refuses to delete the old JAR.
     */
    public synchronized void applyPendingOnShutdown() {
        if (pendingPlugins.isEmpty() && pendingExtras.isEmpty()) return;

        String strategy = config.getReplaceStrategy();
        List<String> appliedPlugins = new ArrayList<>();

        for (Map.Entry<String, PendingUpdate> entry : pendingPlugins.entrySet()) {
            PendingUpdate p = entry.getValue();
            if (p.pluginName().equalsIgnoreCase(plugin.getName())) continue;

            File staged = new File(plugin.getDataFolder(), p.stagedJarRel());
            if (!staged.exists()) {
                plugin.getLogger().warning("Staged JAR missing for " + p.pluginName() + ": " + staged);
                continue;
            }
            File oldJar = new File(pluginsDir, p.oldJarName());
            File newJar = new File(pluginsDir, p.newJarName());

            try {
                validateJar(staged, p.pluginName());
                if ("paper-update-folder".equals(strategy)) {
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
        if (!pendingFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(pendingFile);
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
