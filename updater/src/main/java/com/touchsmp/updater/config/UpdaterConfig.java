package com.touchsmp.updater.config;

import com.touchsmp.updater.model.UpdateTarget;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

        File secretsFile = new File(plugin.getDataFolder(), "secrets.yml");
        if (!secretsFile.exists()) {
            plugin.saveResource("secrets.yml", false);
        }
        secrets = YamlConfiguration.loadConfiguration(secretsFile);

        targets.clear();
        for (Map<?, ?> map : raw().getMapList("targets")) {
            String name = str(map, "name", "").trim();
            if (name.isEmpty()) continue;
            // Never allow TouchSmpAutoUpdater to manage/delete itself
            if (name.equalsIgnoreCase(plugin.getName())) {
                plugin.getLogger().warning("Ignoring self-target '" + name + "' — TouchSmpAutoUpdater never updates or deletes itself.");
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
