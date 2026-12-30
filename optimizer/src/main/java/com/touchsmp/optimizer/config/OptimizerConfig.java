package com.touchsmp.optimizer.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Typed live-tunable configuration for TouchSmpOptimizer.
 * Supports non-destructive default migration, instant presets, and /tsopt set <key> <value>.
 */
public class OptimizerConfig {
    public static final List<String> PRESETS = Arrays.asList("balanced", "pvp", "low-lag", "high-view");
    public static final List<String> SET_KEYS = Arrays.asList(
            "view-min", "view-max", "sim-min", "sim-max",
            "bedrock-view", "bedrock-sim", "spike-threshold",
            "dynamic-distance", "elytra-throttle", "elytra-view",
            "item-merge", "xp-merge", "mob-ai-throttle", "mob-ai-radius",
            "mspt-down", "mspt-up"
    );

    private final JavaPlugin plugin;
    private String activePreset = "custom";

    public OptimizerConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        // Keep user edits while adding any newly introduced config keys
        plugin.getConfig().options().copyDefaults(true);
        plugin.saveConfig();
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

    public String getDefaultPreset() {
        return raw().getString("default-preset", "none").trim().toLowerCase(Locale.ROOT);
    }

    // Telemetry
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

    // Dynamic distance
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

    // Elytra chunk throttle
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

    // Entity optimizer
    public boolean isItemMergeEnabled() {
        return raw().getBoolean("entity-optimizer.item-merge.enabled", true);
    }

    public int getItemCrowdedThreshold() {
        return clamp(raw().getInt("entity-optimizer.item-merge.crowded-threshold", 16), 2, 200);
    }

    public double getItemMergeRadius() {
        return clamp(raw().getDouble("entity-optimizer.item-merge.merge-radius", 4.5), 1.0, 16.0);
    }

    public boolean isXpMergeEnabled() {
        return raw().getBoolean("entity-optimizer.xp-merge.enabled", true);
    }

    public int getXpCrowdedThreshold() {
        return clamp(raw().getInt("entity-optimizer.xp-merge.crowded-threshold", 10), 2, 200);
    }

    public double getXpMergeRadius() {
        return clamp(raw().getDouble("entity-optimizer.xp-merge.merge-radius", 5.0), 1.0, 16.0);
    }

    public boolean isMobAiThrottleEnabled() {
        return raw().getBoolean("entity-optimizer.distant-mob-ai-throttle.enabled", true);
    }

    public int getMobAiRadius() {
        return clamp(raw().getInt("entity-optimizer.distant-mob-ai-throttle.radius-blocks", 48), 16, 160);
    }

    public int getMobAiCheckIntervalTicks() {
        return clamp(raw().getInt("entity-optimizer.distant-mob-ai-throttle.check-interval-ticks", 40), 10, 400);
    }

    // Clean protections
    public boolean isProtectNamed() {
        return raw().getBoolean("entity-optimizer.clean.protect-named", true);
    }

    public boolean isProtectValuable() {
        return raw().getBoolean("entity-optimizer.clean.protect-valuable", true);
    }

    public boolean isProtectTamed() {
        return raw().getBoolean("entity-optimizer.clean.protect-tamed", true);
    }

    public boolean isProtectProfessions() {
        return raw().getBoolean("entity-optimizer.clean.protect-professions", true);
    }

    public int getCleanMinItemAgeSeconds() {
        return clamp(raw().getInt("entity-optimizer.clean.min-item-age-seconds", 0), 0, 300);
    }

    /**
     * Applies a named live-tuning preset instantly and persists values to config.yml.
     */
    public boolean applyPreset(String presetName) {
        String p = presetName == null ? "" : presetName.trim().toLowerCase(Locale.ROOT);
        FileConfiguration c = raw();
        switch (p) {
            case "balanced" -> {
                c.set("dynamic-distance.enabled", true);
                c.set("dynamic-distance.view-distance-min", 5);
                c.set("dynamic-distance.view-distance-max", 8);
                c.set("dynamic-distance.simulation-distance-min", 3);
                c.set("dynamic-distance.simulation-distance-max", 4);
                c.set("dynamic-distance.mspt-down-threshold", 38.0);
                c.set("dynamic-distance.mspt-up-threshold", 22.0);
                c.set("dynamic-distance.bedrock-max-view-distance", 6);
                c.set("elytra-chunk-throttle.enabled", true);
                c.set("elytra-chunk-throttle.mspt-trigger", 30.0);
                c.set("elytra-chunk-throttle.throttle-view-distance", 4);
                c.set("entity-optimizer.item-merge.enabled", true);
                c.set("entity-optimizer.xp-merge.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.radius-blocks", 48);
                c.set("telemetry.spike-threshold-ms", 80.0);
            }
            case "pvp" -> {
                c.set("dynamic-distance.enabled", true);
                c.set("dynamic-distance.view-distance-min", 6);
                c.set("dynamic-distance.view-distance-max", 8);
                c.set("dynamic-distance.simulation-distance-min", 4);
                c.set("dynamic-distance.simulation-distance-max", 5);
                c.set("dynamic-distance.mspt-down-threshold", 34.0);
                c.set("dynamic-distance.mspt-up-threshold", 18.0);
                c.set("dynamic-distance.bedrock-max-view-distance", 6);
                c.set("elytra-chunk-throttle.enabled", true);
                c.set("elytra-chunk-throttle.mspt-trigger", 26.0);
                c.set("elytra-chunk-throttle.throttle-view-distance", 5);
                c.set("entity-optimizer.item-merge.enabled", true);
                c.set("entity-optimizer.xp-merge.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.radius-blocks", 56);
                c.set("telemetry.spike-threshold-ms", 60.0);
            }
            case "low-lag" -> {
                c.set("dynamic-distance.enabled", true);
                c.set("dynamic-distance.view-distance-min", 4);
                c.set("dynamic-distance.view-distance-max", 6);
                c.set("dynamic-distance.simulation-distance-min", 2);
                c.set("dynamic-distance.simulation-distance-max", 3);
                c.set("dynamic-distance.mspt-down-threshold", 28.0);
                c.set("dynamic-distance.mspt-up-threshold", 16.0);
                c.set("dynamic-distance.bedrock-max-view-distance", 5);
                c.set("elytra-chunk-throttle.enabled", true);
                c.set("elytra-chunk-throttle.mspt-trigger", 22.0);
                c.set("elytra-chunk-throttle.throttle-view-distance", 3);
                c.set("entity-optimizer.item-merge.enabled", true);
                c.set("entity-optimizer.xp-merge.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.radius-blocks", 36);
                c.set("telemetry.spike-threshold-ms", 65.0);
            }
            case "high-view" -> {
                c.set("dynamic-distance.enabled", true);
                c.set("dynamic-distance.view-distance-min", 6);
                c.set("dynamic-distance.view-distance-max", 12);
                c.set("dynamic-distance.simulation-distance-min", 4);
                c.set("dynamic-distance.simulation-distance-max", 6);
                c.set("dynamic-distance.mspt-down-threshold", 40.0);
                c.set("dynamic-distance.mspt-up-threshold", 24.0);
                c.set("dynamic-distance.bedrock-max-view-distance", 8);
                c.set("elytra-chunk-throttle.enabled", true);
                c.set("elytra-chunk-throttle.mspt-trigger", 34.0);
                c.set("elytra-chunk-throttle.throttle-view-distance", 5);
                c.set("entity-optimizer.item-merge.enabled", true);
                c.set("entity-optimizer.xp-merge.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.enabled", true);
                c.set("entity-optimizer.distant-mob-ai-throttle.radius-blocks", 56);
                c.set("telemetry.spike-threshold-ms", 80.0);
            }
            default -> {
                return false;
            }
        }
        activePreset = p;
        save();
        return true;
    }

    /**
     * Live-edits a single config key from /tsopt set <key> <value>.
     * Returns null on success, or a short Vietnamese error message if invalid.
     */
    public String setValue(String key, String value) {
        if (key == null || value == null) return "Thiếu key hoặc value.";
        String k = key.trim().toLowerCase(Locale.ROOT);
        String v = value.trim();
        FileConfiguration c = raw();
        try {
            switch (k) {
                case "view-min" -> c.set("dynamic-distance.view-distance-min", clamp(Integer.parseInt(v), 2, 32));
                case "view-max" -> c.set("dynamic-distance.view-distance-max", clamp(Integer.parseInt(v), 2, 32));
                case "sim-min" -> c.set("dynamic-distance.simulation-distance-min", clamp(Integer.parseInt(v), 2, 32));
                case "sim-max" -> c.set("dynamic-distance.simulation-distance-max", clamp(Integer.parseInt(v), 2, 32));
                case "bedrock-view" -> {
                    int n = Integer.parseInt(v);
                    c.set("dynamic-distance.bedrock-max-view-distance", n <= 0 ? 0 : clamp(n, 2, 32));
                }
                case "bedrock-sim" -> {
                    int n = Integer.parseInt(v);
                    c.set("dynamic-distance.bedrock-max-sim-distance", n <= 0 ? 0 : clamp(n, 2, 32));
                }
                case "spike-threshold" -> c.set("telemetry.spike-threshold-ms", clamp(Double.parseDouble(v), 15.0, 5000.0));
                case "mspt-down" -> c.set("dynamic-distance.mspt-down-threshold", clamp(Double.parseDouble(v), 15.0, 100.0));
                case "mspt-up" -> c.set("dynamic-distance.mspt-up-threshold", clamp(Double.parseDouble(v), 5.0, 80.0));
                case "dynamic-distance" -> c.set("dynamic-distance.enabled", parseBool(v));
                case "elytra-throttle" -> c.set("elytra-chunk-throttle.enabled", parseBool(v));
                case "elytra-view" -> c.set("elytra-chunk-throttle.throttle-view-distance", clamp(Integer.parseInt(v), 2, 16));
                case "item-merge" -> c.set("entity-optimizer.item-merge.enabled", parseBool(v));
                case "xp-merge" -> c.set("entity-optimizer.xp-merge.enabled", parseBool(v));
                case "mob-ai-throttle" -> c.set("entity-optimizer.distant-mob-ai-throttle.enabled", parseBool(v));
                case "mob-ai-radius" -> c.set("entity-optimizer.distant-mob-ai-throttle.radius-blocks", clamp(Integer.parseInt(v), 16, 160));
                default -> {
                    return "Key không hợp lệ: " + key + " (dùng tab để xem danh sách).";
                }
            }
        } catch (IllegalArgumentException e) {
            return "Giá trị không hợp lệ cho " + key + ": " + value;
        }
        activePreset = "custom";
        save();
        return null;
    }

    private static boolean parseBool(String v) {
        String s = v.toLowerCase(Locale.ROOT);
        if (s.equals("true") || s.equals("on") || s.equals("1") || s.equals("yes") || s.equals("bat")) return true;
        if (s.equals("false") || s.equals("off") || s.equals("0") || s.equals("no") || s.equals("tat")) return false;
        throw new IllegalArgumentException("Expected boolean: " + v);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
