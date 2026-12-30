package com.touchsmp.updater.config;

import com.touchsmp.updater.model.UpdateTarget;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class UpdaterConfig {
    private final JavaPlugin plugin;
    private FileConfiguration secrets;
    private final List<UpdateTarget> targets = new ArrayList<>();

    public UpdaterConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        migrateDefaults();

        File secretsFile = new File(plugin.getDataFolder(), "secrets.yml");
        if (!secretsFile.exists()) {
            plugin.saveResource("secrets.yml", false);
        }
        secrets = YamlConfiguration.loadConfiguration(secretsFile);

        targets.clear();
        for (Map<?, ?> map : raw().getMapList("targets")) {
            String name = str(map, "name", "").trim();
            if (name.isEmpty()) continue;
            // Ignore manual self-entries in targets: — self-update is controlled strictly by self-update: true
            if (name.equalsIgnoreCase(plugin.getName())) {
                plugin.getLogger().warning("Ignoring manual target '" + name + "' — use 'self-update: true' for safe plugins/update/ self-update.");
                continue;
            }
            boolean enabled = bool(map, "enabled", true);
            String repo = str(map, "repo", "muitenvn/TouchSmpBotBridge").trim();
            String tagPrefix = str(map, "tag-prefix", "").trim();
            String assetPrefix = str(map, "asset-prefix", "").trim();
            String assetSuffix = str(map, "asset-suffix", ".jar").trim();

            List<UpdateTarget.ExtraAsset> extras = new ArrayList<>();
            Object rawExtras = map.get("extra-assets");
            if (rawExtras instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> em) {
                        String eName = str(em, "name", "").trim();
                        String eDest = str(em, "dest", "").trim();
                        String eType = str(em, "type", "file").trim().toLowerCase(Locale.ROOT);
                        if (!eName.isEmpty() && !eDest.isEmpty()) {
                            extras.add(new UpdateTarget.ExtraAsset(eName, eDest, eType));
                        }
                    }
                }
            }
            targets.add(new UpdateTarget(name, enabled, repo, tagPrefix, assetPrefix, assetSuffix, extras));
        }
    }

    /**
     * Non-destructively merges newly introduced default keys (like self-update, auto-install-missing)
     * and missing default targets (like TouchSmpOptimizer) into existing config.yml without overwriting user edits.
     */
    private void migrateDefaults() {
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) return;
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            FileConfiguration cur = raw();
            List<String> added = new ArrayList<>();

            // 1. Add missing scalar/section keys without overwriting existing user values
            for (String key : def.getKeys(true)) {
                if (key.equals("targets") || def.isConfigurationSection(key)) continue;
                if (!cur.contains(key)) {
                    cur.set(key, def.get(key));
                    added.add(key + "=" + def.get(key));
                }
            }

            // 2. Append any missing default targets (case-insensitive by name)
            List<Map<?, ?>> existingRaw = cur.getMapList("targets");
            List<Map<String, Object>> mergedTargets = new ArrayList<>();
            Set<String> seenNames = new HashSet<>();
            for (Map<?, ?> em : existingRaw) {
                Map<String, Object> copy = copyMap(em);
                String n = str(copy, "name", "").trim().toLowerCase(Locale.ROOT);
                if (!n.isEmpty()) seenNames.add(n);
                mergedTargets.add(copy);
            }
            boolean targetAdded = false;
            for (Map<?, ?> dm : def.getMapList("targets")) {
                String n = str(dm, "name", "").trim();
                if (n.isEmpty()) continue;
                String lower = n.toLowerCase(Locale.ROOT);
                if (!seenNames.contains(lower)) {
                    mergedTargets.add(copyMap(dm));
                    seenNames.add(lower);
                    added.add("target:" + n);
                    targetAdded = true;
                }
            }
            if (targetAdded) {
                cur.set("targets", mergedTargets);
            }

            if (!added.isEmpty()) {
                plugin.saveConfig();
                plugin.getLogger().info("[ConfigMigration] Merged new defaults into config.yml (existing values preserved): "
                        + String.join(", ", added));
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[ConfigMigration] Could not merge config defaults: " + e.getMessage());
        }
    }

    private static Map<String, Object> copyMap(Map<?, ?> src) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : src.entrySet()) {
            if (e.getKey() == null) continue;
            Object v = e.getValue();
            if (v instanceof Map<?, ?> sub) {
                out.put(String.valueOf(e.getKey()), copyMap(sub));
            } else if (v instanceof List<?> list) {
                List<Object> lCopy = new ArrayList<>();
                for (Object item : list) {
                    lCopy.add(item instanceof Map<?, ?> sm ? copyMap(sm) : item);
                }
                out.put(String.valueOf(e.getKey()), lCopy);
            } else {
                out.put(String.valueOf(e.getKey()), v);
            }
        }
        return out;
    }

    public FileConfiguration raw() {
        return plugin.getConfig();
    }

    public String getLanguage() {
        String l = raw().getString("language", "vi");
        return (l == null || l.trim().isEmpty()) ? "vi" : l.trim().toLowerCase(Locale.ROOT);
    }

    public boolean isEnabled() {
        return raw().getBoolean("enabled", true);
    }

    public boolean isCheckOnStartup() {
        return raw().getBoolean("check-on-startup", true);
    }

    public int getStartupDelaySeconds() {
        return clamp(raw().getInt("startup-delay-seconds", 12), 5, 600);
    }

    public int getCheckIntervalMinutes() {
        return clamp(raw().getInt("check-interval-minutes", 360), 15, 10080);
    }

    public boolean isAutoDownload() {
        return raw().getBoolean("auto-download", true);
    }

    public boolean isAutoInstallMissing() {
        return raw().getBoolean("auto-install-missing", true);
    }

    public boolean isSelfUpdateEnabled() {
        return raw().getBoolean("self-update", true);
    }

    public String getReplaceStrategy() {
        String s = raw().getString("replace-strategy", "auto");
        if (s == null) return "auto";
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.equals("paper-update-folder") || s.equals("replace-on-disable")) return s;
        return "auto";
    }

    public boolean isNotifyOpsOnJoin() {
        return raw().getBoolean("notify-ops-on-join", true);
    }

    public int getApiTimeoutSeconds() {
        return clamp(raw().getInt("github.api-timeout-seconds", 20), 5, 120);
    }

    public int getDownloadTimeoutSeconds() {
        return clamp(raw().getInt("github.download-timeout-seconds", 60), 10, 300);
    }

    public String getGithubToken() {
        String env = System.getenv("TSMP_GITHUB_TOKEN");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        String tok = secrets != null ? secrets.getString("github-token", "") : "";
        return tok != null ? tok.trim() : "";
    }

    public List<UpdateTarget> getTargets() {
        return targets;
    }

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    private static boolean bool(Map<?, ?> m, String key, boolean def) {
        Object v = m.get(key);
        if (v instanceof Boolean b) return b;
        if (v == null) return def;
        return Boolean.parseBoolean(String.valueOf(v));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
