package com.touchsmp.ui.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

/**
 * Persists per-player UI mode preferences (grid | chest | classic) in plugins/TouchSmpBedrockUI/data.yml.
 */
public class PlayerPrefsStore {
    public static final String MODE_GRID = "grid";
    public static final String MODE_CHEST = "chest";
    public static final String MODE_CLASSIC = "classic";

    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration yaml;

    public PlayerPrefsStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        reload();
    }

    public void reload() {
        if (!plugin.getDataFolder().exists()) {
            //noinspection ResultOfMethodCallIgnored
            plugin.getDataFolder().mkdirs();
        }
        if (!file.exists()) {
            yaml = new YamlConfiguration();
            save();
            return;
        }
        yaml = YamlConfiguration.loadConfiguration(file);
    }

    public String getMode(UUID uuid, boolean isBedrock) {
        String fallback = isBedrock ? MODE_GRID : MODE_CHEST;
        if (uuid == null || yaml == null) return fallback;
        String raw = yaml.getString("players." + uuid + ".mode", "");
        String normalized = normalizeMode(raw);
        return normalized != null ? normalized : fallback;
    }

    public void setMode(UUID uuid, String mode) {
        if (uuid == null) return;
        String normalized = normalizeMode(mode);
        if (normalized == null) return;
        yaml.set("players." + uuid + ".mode", normalized);
        save();
    }

    public static String normalizeMode(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "grid", "luoi", "lưới" -> MODE_GRID;
            case "chest", "ruong", "rương", "java" -> MODE_CHEST;
            case "classic", "doc", "dọc", "vanilla" -> MODE_CLASSIC;
            default -> null;
        };
    }

    private void save() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }
}
