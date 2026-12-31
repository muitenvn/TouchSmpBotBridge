package com.touchsmp.optimizer.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Full 11-section live-tunable configuration for TouchSmpOptimizer v1.1.0 (config-version: 2).
 * Features automatic backup & migration from v1.0.0, config-driven presets, generic typed
 * /tsopt config get|set|list|reset, per-player overrides, and persistent per-world settings.
 */
public class OptimizerConfig {
    public static final int CURRENT_CONFIG_VERSION = 2;
    public static final List<String> PRESETS = Arrays.asList("balanced", "pvp", "low-lag", "high-view");
    public static final List<String> SHORT_SET_KEYS = Arrays.asList(
            "view-min", "view-max", "sim-min", "sim-max",
            "bedrock-view", "bedrock-sim", "spike-threshold",
            "dynamic-distance", "elytra-throttle", "elytra-view",
            "item-merge", "xp-merge", "mob-ai-throttle", "mob-ai-radius",
            "max-per-chunk", "max-items-per-chunk",
            "redstone-anti-clock", "hopper-monitor", "unload-empty",
            "auto-emergency", "mspt-down", "mspt-up"
    );

    private static final DateTimeFormatter BACKUP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final JavaPlugin plugin;
    private YamlConfiguration bundledDefaults;
    private String activePreset = "custom";

    public OptimizerConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        loadBundledDefaults();
        reload();
    }

    private void loadBundledDefaults() {
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in != null) {
                bundledDefaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            } else {
                bundledDefaults = new YamlConfiguration();
            }
        } catch (Exception e) {
            bundledDefaults = new YamlConfiguration();
        }
    }

    public void reload() {
        File dataDir = plugin.getDataFolder();
        if (!dataDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dataDir.mkdirs();
        }
        File cfgFile = new File(dataDir, "config.yml");
        if (!cfgFile.exists()) {
            plugin.saveDefaultConfig();
        } else {
            migrateIfNeeded(cfgFile);
        }
        plugin.reloadConfig();
        mergeMissingDefaults();
    }

    private void migrateIfNeeded(File cfgFile) {
        YamlConfiguration oldCfg = YamlConfiguration.loadConfiguration(cfgFile);
        int ver = oldCfg.getInt("config-version", 1);
        if (ver >= CURRENT_CONFIG_VERSION) return;

        // 1. Backup v1 config safely
        try {
            File backupDir = new File(plugin.getDataFolder(), "backups");
            if (!backupDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                backupDir.mkdirs();
            }
            File backupFile = new File(backupDir, "config-v" + ver + "-" + LocalDateTime.now().format(BACKUP_FMT) + ".yml");
            Files.copy(cfgFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("[Migration] Backed up old config.yml (v" + ver + ") -> backups/" + backupFile.getName());
        } catch (IOException e) {
            plugin.getLogger().warning("[Migration] Could not back up old config.yml: " + e.getMessage());
        }

        // 2. Write fresh v2 commented config template
        plugin.saveResource("config.yml", true);
        plugin.reloadConfig();
        FileConfiguration cur = plugin.getConfig();

        // 3. Migrate overlapping v1 values cleanly
        int migrated = 0;
        migrated += copyIfPresent(oldCfg, "default-preset", cur, "general.default-preset");
        migrated += copyIfPresent(oldCfg, "telemetry.spike-threshold-ms", cur, "telemetry.spike-threshold-ms");
        migrated += copyIfPresent(oldCfg, "telemetry.spike-history-size", cur, "telemetry.spike-history-size");
        migrated += copyIfPresent(oldCfg, "telemetry.spike-log-to-console", cur, "telemetry.spike-log-to-console");
        migrated += copyIfPresent(oldCfg, "telemetry.ping-sample-seconds", cur, "telemetry.ping-sample-seconds");

        for (String k : Arrays.asList("enabled", "check-interval-seconds", "view-distance-min", "view-distance-max",
                "simulation-distance-min", "simulation-distance-max", "mspt-down-threshold", "mspt-up-threshold",
                "stable-seconds-before-increase", "bedrock-max-view-distance", "bedrock-max-sim-distance")) {
            migrated += copyIfPresent(oldCfg, "dynamic-distance." + k, cur, "dynamic-distance." + k);
        }
        for (String k : Arrays.asList("enabled", "mspt-trigger", "max-speed-blocks-per-tick",
                "throttle-view-distance", "restore-delay-seconds")) {
            migrated += copyIfPresent(oldCfg, "elytra-chunk-throttle." + k, cur, "elytra-chunk-throttle." + k);
        }
        migrated += copyIfPresent(oldCfg, "entity-optimizer.item-merge.enabled", cur, "entities.auto-merge-items");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.item-merge.merge-radius", cur, "entities.item-merge-radius");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.xp-merge.merge-radius", cur, "entities.xp-merge-radius");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.clean.protect-named", cur, "entities.protect-named-mobs");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.clean.protect-tamed", cur, "entities.protect-tamed-mobs");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.clean.protect-valuable", cur, "entities.protect-valuable-items");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.distant-mob-ai-throttle.enabled", cur, "distant-mob-ai-throttle.enabled");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.distant-mob-ai-throttle.radius-blocks", cur, "distant-mob-ai-throttle.radius-blocks");
        migrated += copyIfPresent(oldCfg, "entity-optimizer.distant-mob-ai-throttle.check-interval-ticks", cur, "distant-mob-ai-throttle.check-interval-ticks");

        cur.set("config-version", CURRENT_CONFIG_VERSION);
        plugin.saveConfig();
        plugin.getLogger().info("[Migration] Upgraded config.yml to v" + CURRENT_CONFIG_VERSION
                + " (migrated " + migrated + " existing setting(s)).");
    }

    private int copyIfPresent(YamlConfiguration src, String srcKey, FileConfiguration dst, String dstKey) {
        if (!src.contains(srcKey)) return 0;
        Object val = src.get(srcKey);
        if (val != null) {
            dst.set(dstKey, val);
            return 1;
        }
        return 0;
    }

    private void mergeMissingDefaults() {
        if (bundledDefaults == null) return;
        FileConfiguration cur = raw();
        boolean changed = false;
        for (String key : bundledDefaults.getKeys(true)) {
            if (bundledDefaults.isConfigurationSection(key)) continue;
            // Don't force-populate dynamic per-player overrides or custom world overrides
            if (key.startsWith("dynamic-distance.per-player-overrides.")) continue;
            if (!cur.contains(key)) {
                cur.set(key, bundledDefaults.get(key));
                changed = true;
            }
        }
        if (cur.getInt("config-version", 0) < CURRENT_CONFIG_VERSION) {
            cur.set("config-version", CURRENT_CONFIG_VERSION);
            changed = true;
        }
        if (changed) {
            save();
        }
    }

    public void save() {
        plugin.saveConfig();
    }

    public FileConfiguration raw() {
        return plugin.getConfig();
    }

    public String getActivePreset() {
        return activePreset;
    }

    // ---- 1. general ----
    public String getLanguage() {
        return raw().getString("general.language", "vi").trim().toLowerCase(Locale.ROOT);
    }

    public String getDefaultPreset() {
        return raw().getString("general.default-preset", "none").trim().toLowerCase(Locale.ROOT);
    }

    public boolean isDebugLog() {
        return raw().getBoolean("general.debug-log", false);
    }

    public boolean isNotifyOpsOnEmergency() {
        return raw().getBoolean("general.notify-ops-on-emergency", true);
    }

    // ---- 2. telemetry ----
    public double getSpikeThresholdMs() {
        return clamp(raw().getDouble("telemetry.spike-threshold-ms", 80.0), 15.0, 5000.0);
    }

    public int getSpikeHistorySize() {
        return clamp(raw().getInt("telemetry.spike-history-size", 20), 5, 100);
    }

    public boolean isSpikeLogToConsole() {
        return raw().getBoolean("telemetry.spike-log-to-console", true);
    }

    public int getPingSampleSeconds() {
        return clamp(raw().getInt("telemetry.ping-sample-seconds", 2), 1, 30);
    }

    public boolean isGcMonitorEnabled() {
        return raw().getBoolean("telemetry.gc-monitor-enabled", true);
    }

    public int getTopChunksLimit() {
        return clamp(raw().getInt("telemetry.top-chunks-limit", 10), 3, 50);
    }

    // ---- 3. dynamic-distance ----
    public boolean isDynamicDistanceEnabled() {
        return raw().getBoolean("dynamic-distance.enabled", true);
    }

    public int getDistanceCheckIntervalSeconds() {
        return clamp(raw().getInt("dynamic-distance.check-interval-seconds", 5), 2, 60);
    }

    public int getViewDistanceMin() {
        return clamp(raw().getInt("dynamic-distance.view-distance-min", 5), 2, 32);
    }

    public int getViewDistanceMax() {
        return Math.max(getViewDistanceMin(), clamp(raw().getInt("dynamic-distance.view-distance-max", 8), 2, 32));
    }

    public int getSimDistanceMin() {
        return clamp(raw().getInt("dynamic-distance.simulation-distance-min", 3), 2, 32);
    }

    public int getSimDistanceMax() {
        return Math.max(getSimDistanceMin(), clamp(raw().getInt("dynamic-distance.simulation-distance-max", 4), 2, 32));
    }

    public int getSendViewDistanceOffset() {
        return clamp(raw().getInt("dynamic-distance.send-view-distance-offset", 0), -2, 4);
    }

    public double getMsptDownThreshold() {
        return clamp(raw().getDouble("dynamic-distance.mspt-down-threshold", 38.0), 15.0, 100.0);
    }

    public double getMsptUpThreshold() {
        return Math.min(getMsptDownThreshold() - 2.0, clamp(raw().getDouble("dynamic-distance.mspt-up-threshold", 22.0), 5.0, 80.0));
    }

    public int getStableSecondsBeforeIncrease() {
        return clamp(raw().getInt("dynamic-distance.stable-seconds-before-increase", 30), 5, 300);
    }

    public int getBedrockMaxViewDistance() {
        int v = raw().getInt("dynamic-distance.bedrock-max-view-distance", 6);
        return v <= 0 ? 0 : clamp(v, 2, 32);
    }

    public int getBedrockMaxSimDistance() {
        int v = raw().getInt("dynamic-distance.bedrock-max-sim-distance", 0);
        return v <= 0 ? 0 : clamp(v, 2, 32);
    }

    public int getPlayerViewOverride(String playerName) {
        if (playerName == null) return 0;
        int v = raw().getInt("dynamic-distance.per-player-overrides." + playerName.toLowerCase(Locale.ROOT) + ".view", 0);
        return v <= 0 ? 0 : clamp(v, 2, 16);
    }

    public int getPlayerSimOverride(String playerName) {
        if (playerName == null) return 0;
        int v = raw().getInt("dynamic-distance.per-player-overrides." + playerName.toLowerCase(Locale.ROOT) + ".sim", 0);
        return v <= 0 ? 0 : clamp(v, 2, 12);
    }

    public void setPlayerOverride(String playerName, String field, int value) {
        String base = "dynamic-distance.per-player-overrides." + playerName.toLowerCase(Locale.ROOT) + "." + field;
        raw().set(base, value);
        save();
    }

    public void clearPlayerOverride(String playerName) {
        raw().set("dynamic-distance.per-player-overrides." + playerName.toLowerCase(Locale.ROOT), null);
        save();
    }

    // ---- 4. elytra-chunk-throttle ----
    public boolean isElytraThrottleEnabled() {
        return raw().getBoolean("elytra-chunk-throttle.enabled", true);
    }

    public double getElytraMsptTrigger() {
        return clamp(raw().getDouble("elytra-chunk-throttle.mspt-trigger", 30.0), 10.0, 100.0);
    }

    public double getElytraMaxSpeed() {
        return clamp(raw().getDouble("elytra-chunk-throttle.max-speed-blocks-per-tick", 1.8), 0.5, 10.0);
    }

    public int getElytraThrottleViewDistance() {
        return clamp(raw().getInt("elytra-chunk-throttle.throttle-view-distance", 4), 2, 16);
    }

    public int getElytraRestoreDelaySeconds() {
        return clamp(raw().getInt("elytra-chunk-throttle.restore-delay-seconds", 5), 1, 60);
    }

    public boolean isElytraNotifyPlayer() {
        return raw().getBoolean("elytra-chunk-throttle.notify-player", false);
    }

    // ---- 5. entities ----
    public int getMaxEntitiesPerChunk() {
        int v = raw().getInt("entities.max-per-chunk", 45);
        return v <= 0 ? 0 : clamp(v, 5, 500);
    }

    public Set<String> getBlockSpawnReasons() {
        return upperSet("entities.block-spawn-reasons");
    }

    public Set<String> getExemptSpawnReasons() {
        return upperSet("entities.exempt-spawn-reasons");
    }

    public int getMaxItemsPerChunk() {
        int v = raw().getInt("entities.max-items-per-chunk", 80);
        return v <= 0 ? 0 : clamp(v, 10, 1000);
    }

    public boolean isAutoMergeItems() {
        return raw().getBoolean("entities.auto-merge-items", true);
    }

    public double getItemMergeRadius() {
        return clamp(raw().getDouble("entities.item-merge-radius", 3.5), 1.0, 16.0);
    }

    public double getXpMergeRadius() {
        return clamp(raw().getDouble("entities.xp-merge-radius", 5.0), 1.0, 16.0);
    }

    public int getCleanProjectilesMaxAgeSeconds() {
        return clamp(raw().getInt("entities.clean-projectiles-max-age-seconds", 30), 0, 600);
    }

    public boolean isProtectNamedMobs() {
        return raw().getBoolean("entities.protect-named-mobs", true);
    }

    public boolean isProtectTamedMobs() {
        return raw().getBoolean("entities.protect-tamed-mobs", true);
    }

    public boolean isProtectValuableItems() {
        return raw().getBoolean("entities.protect-valuable-items", true);
    }

    public List<String> getValuableItemKeywords() {
        List<String> out = new ArrayList<>();
        for (String s : raw().getStringList("entities.valuable-item-keywords")) {
            if (s != null && !s.isBlank()) out.add(s.trim().toUpperCase(Locale.ROOT));
        }
        return out;
    }

    public Set<String> getEntityExemptTypes() {
        return upperSet("entities.exempt-types");
    }

    // ---- 6. distant-mob-ai-throttle ----
    public boolean isMobAiThrottleEnabled() {
        return raw().getBoolean("distant-mob-ai-throttle.enabled", true);
    }

    public int getMobAiRadius() {
        return clamp(raw().getInt("distant-mob-ai-throttle.radius-blocks", 48), 16, 160);
    }

    public int getMobAiCheckIntervalTicks() {
        return clamp(raw().getInt("distant-mob-ai-throttle.check-interval-ticks", 40), 10, 400);
    }

    public int getMobAiEmergencyRadius() {
        return clamp(raw().getInt("distant-mob-ai-throttle.emergency-radius-blocks", 32), 16, 96);
    }

    public Set<String> getMobAiExemptTypes() {
        return upperSet("distant-mob-ai-throttle.exempt-types");
    }

    // ---- 7. auto-emergency ----
    public boolean isAutoEmergencyEnabled() {
        return raw().getBoolean("auto-emergency.enabled", true);
    }

    public double getEmergencyTriggerTpsBelow() {
        return clamp(raw().getDouble("auto-emergency.trigger-tps-below", 18.0), 5.0, 19.9);
    }

    public double getEmergencyTriggerMsptAbove() {
        return clamp(raw().getDouble("auto-emergency.trigger-mspt-above", 45.0), 20.0, 200.0);
    }

    public int getEmergencyTriggerDurationSeconds() {
        return clamp(raw().getInt("auto-emergency.trigger-duration-seconds", 10), 2, 120);
    }

    public double getEmergencyRecoverMsptBelow() {
        return clamp(raw().getDouble("auto-emergency.recover-mspt-below", 25.0), 5.0, 80.0);
    }

    public int getEmergencyRecoverDurationSeconds() {
        return clamp(raw().getInt("auto-emergency.recover-duration-seconds", 30), 5, 300);
    }

    public boolean isEmergencyCleanItems() {
        return raw().getBoolean("auto-emergency.actions.clean-items", true);
    }

    public boolean isEmergencyCleanXp() {
        return raw().getBoolean("auto-emergency.actions.clean-xp", true);
    }

    public boolean isEmergencyCleanProjectiles() {
        return raw().getBoolean("auto-emergency.actions.clean-projectiles", true);
    }

    public boolean isEmergencyForceMinDistance() {
        return raw().getBoolean("auto-emergency.actions.force-min-distance", true);
    }

    public boolean isEmergencyTightenMobAi() {
        return raw().getBoolean("auto-emergency.actions.tighten-mob-ai", true);
    }

    public boolean isEmergencyEnableRedstoneThrottle() {
        return raw().getBoolean("auto-emergency.actions.enable-redstone-throttle", true);
    }

    // ---- 8. redstone-and-hoppers ----
    public boolean isRedstoneAntiClockEnabled() {
        return raw().getBoolean("redstone-and-hoppers.redstone-anti-clock-enabled", true);
    }

    public double getRedstoneOnlyWhenMsptAbove() {
        return clamp(raw().getDouble("redstone-and-hoppers.redstone-only-when-mspt-above", 40.0), 0.0, 200.0);
    }

    public int getMaxRedstoneUpdatesPerChunkPerSec() {
        return clamp(raw().getInt("redstone-and-hoppers.max-redstone-updates-per-chunk-per-sec", 60), 10, 5000);
    }

    public boolean isHopperMonitorEnabled() {
        return raw().getBoolean("redstone-and-hoppers.hopper-monitor-enabled", true);
    }

    public int getMaxHoppersPerChunkWarn() {
        return clamp(raw().getInt("redstone-and-hoppers.max-hoppers-per-chunk-warn", 16), 2, 500);
    }

    public double getHopperThrottleWhenMsptAbove() {
        double v = raw().getDouble("redstone-and-hoppers.hopper-throttle-when-mspt-above", 38.0);
        return v <= 0.0 ? 0.0 : clamp(v, 5.0, 200.0);
    }

    public int getHopperThrottleSkipRate() {
        return clamp(raw().getInt("redstone-and-hoppers.hopper-throttle-skip-rate", 2), 2, 10);
    }

    // ---- 9. chunks ----
    public boolean isUnloadEmptyEnabled() {
        return raw().getBoolean("chunks.unload-empty-enabled", true);
    }

    public int getUnloadIntervalSeconds() {
        return clamp(raw().getInt("chunks.unload-interval-seconds", 300), 30, 3600);
    }

    public int getUnloadSafeRadiusChunks() {
        return clamp(raw().getInt("chunks.unload-safe-radius-chunks", 8), 2, 32);
    }

    public boolean isKeepSpawnInMemory() {
        return raw().getBoolean("chunks.keep-spawn-in-memory", false);
    }

    public Set<String> getExcludedUnloadWorlds() {
        Set<String> out = new HashSet<>();
        for (String s : raw().getStringList("chunks.excluded-worlds")) {
            if (s != null && !s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT));
        }
        return out;
    }

    // ---- 10. worlds ----
    public boolean isApplyWorldsOnStartup() {
        return raw().getBoolean("worlds.apply-on-startup", true);
    }

    // ---- 11. presets (read directly from config.yml!) ----
    public List<String> getAvailablePresets() {
        ConfigurationSection sec = raw().getConfigurationSection("presets");
        if (sec == null) return PRESETS;
        return new ArrayList<>(sec.getKeys(false));
    }

    public boolean applyPreset(String presetName) {
        String p = presetName == null ? "" : presetName.trim().toLowerCase(Locale.ROOT);
        ConfigurationSection sec = raw().getConfigurationSection("presets." + p);
        if (sec == null) return false;
        FileConfiguration c = raw();
        // Preset keys contain dots (e.g. "dynamic-distance.enabled"), so read keys(false) verbatim
        for (String flatKey : sec.getKeys(true)) {
            if (sec.isConfigurationSection(flatKey)) continue;
            c.set(flatKey, sec.get(flatKey));
        }
        activePreset = p;
        save();
        return true;
    }

    // ---- Generic /tsopt config API ----
    public List<String> listKeys(String prefix) {
        String p = prefix == null ? "" : prefix.trim();
        List<String> out = new ArrayList<>();
        for (String k : raw().getKeys(true)) {
            if (raw().isConfigurationSection(k)) continue;
            if (p.isEmpty() || k.toLowerCase(Locale.ROOT).startsWith(p.toLowerCase(Locale.ROOT))) {
                out.add(k);
            }
        }
        Collections.sort(out);
        return out;
    }

    public Object getByPath(String path) {
        return raw().get(path);
    }

    /**
     * Type-safe setter for ANY key.path in config.yml (boolean, int, double, string, comma-separated list).
     * Returns null on success or a Vietnamese error message on invalid type/path.
     */
    public String setByPath(String path, String rawValue) {
        if (path == null || path.isBlank() || rawValue == null) {
            return "Thieu key.path hoac gia tri.";
        }
        String k = path.trim();
        if (k.equals("config-version")) {
            return "Khong duoc sua truc tiep config-version.";
        }
        Object existing = raw().contains(k) ? raw().get(k)
                : (bundledDefaults != null && bundledDefaults.contains(k) ? bundledDefaults.get(k) : null);
        if (existing == null && !k.startsWith("worlds.") && !k.startsWith("dynamic-distance.per-player-overrides.")) {
            return "Khong tim thay khoa '" + k + "' trong config.yml (dung /tsopt config list).";
        }
        try {
            Object parsed = parseLikeExisting(existing, rawValue.trim());
            raw().set(k, parsed);
            activePreset = "custom";
            save();
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    public String resetByPath(String path) {
        if (bundledDefaults == null) return "Khong doc duoc config mac dinh.";
        if (path == null || path.isBlank() || path.equalsIgnoreCase("all")) {
            plugin.saveResource("config.yml", true);
            plugin.reloadConfig();
            activePreset = "balanced";
            return null;
        }
        String k = path.trim();
        if (!bundledDefaults.contains(k)) {
            return "Khong co gia tri mac dinh cho khoa '" + k + "'.";
        }
        raw().set(k, bundledDefaults.get(k));
        save();
        return null;
    }

    private static Object parseLikeExisting(Object existing, String raw) {
        if (existing instanceof Boolean) {
            return parseBool(raw);
        }
        if (existing instanceof Integer || existing instanceof Long) {
            try {
                return Integer.parseInt(raw);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Can so nguyen (int), nhan duoc: " + raw);
            }
        }
        if (existing instanceof Double || existing instanceof Float) {
            try {
                return Double.parseDouble(raw);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Can so thuc (double), nhan duoc: " + raw);
            }
        }
        if (existing instanceof List<?>) {
            if (raw.equals("[]") || raw.equalsIgnoreCase("empty") || raw.equalsIgnoreCase("clear")) {
                return new ArrayList<String>();
            }
            List<String> list = new ArrayList<>();
            for (String part : raw.split(",")) {
                String t = part.trim();
                if (!t.isEmpty()) list.add(t);
            }
            return list;
        }
        // Fallback smart parse for dynamic world/override keys
        if (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("false")) return Boolean.parseBoolean(raw);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException ignored) {
        }
        return raw;
    }

    /**
     * Legacy short-key setter kept for 100% compatibility with /tsopt set <key> <value>.
     */
    public String setValue(String key, String value) {
        if (key == null || value == null) return "Thieu key hoac value.";
        String k = key.trim().toLowerCase(Locale.ROOT);
        String mapped = switch (k) {
            case "view-min" -> "dynamic-distance.view-distance-min";
            case "view-max" -> "dynamic-distance.view-distance-max";
            case "sim-min" -> "dynamic-distance.simulation-distance-min";
            case "sim-max" -> "dynamic-distance.simulation-distance-max";
            case "bedrock-view" -> "dynamic-distance.bedrock-max-view-distance";
            case "bedrock-sim" -> "dynamic-distance.bedrock-max-sim-distance";
            case "spike-threshold" -> "telemetry.spike-threshold-ms";
            case "mspt-down" -> "dynamic-distance.mspt-down-threshold";
            case "mspt-up" -> "dynamic-distance.mspt-up-threshold";
            case "dynamic-distance" -> "dynamic-distance.enabled";
            case "elytra-throttle" -> "elytra-chunk-throttle.enabled";
            case "elytra-view" -> "elytra-chunk-throttle.throttle-view-distance";
            case "item-merge" -> "entities.auto-merge-items";
            case "xp-merge" -> "entities.xp-merge-radius";
            case "mob-ai-throttle" -> "distant-mob-ai-throttle.enabled";
            case "mob-ai-radius" -> "distant-mob-ai-throttle.radius-blocks";
            case "max-per-chunk" -> "entities.max-per-chunk";
            case "max-items-per-chunk" -> "entities.max-items-per-chunk";
            case "redstone-anti-clock" -> "redstone-and-hoppers.redstone-anti-clock-enabled";
            case "hopper-monitor" -> "redstone-and-hoppers.hopper-monitor-enabled";
            case "unload-empty" -> "chunks.unload-empty-enabled";
            case "auto-emergency" -> "auto-emergency.enabled";
            default -> k.contains(".") ? k : null;
        };
        if (mapped == null) {
            return "Key khong hop le: " + key + " (dung /tsopt config set <key.path> <value>).";
        }
        return setByPath(mapped, value);
    }

    private Set<String> upperSet(String path) {
        Set<String> out = new HashSet<>();
        for (String s : raw().getStringList(path)) {
            if (s != null && !s.isBlank()) out.add(s.trim().toUpperCase(Locale.ROOT));
        }
        return out;
    }

    private static boolean parseBool(String v) {
        String s = v.toLowerCase(Locale.ROOT);
        if (s.equals("true") || s.equals("on") || s.equals("1") || s.equals("yes") || s.equals("bat")) return true;
        if (s.equals("false") || s.equals("off") || s.equals("0") || s.equals("no") || s.equals("tat")) return false;
        throw new IllegalArgumentException("Can boolean (true/false/on/off), nhan duoc: " + v);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
