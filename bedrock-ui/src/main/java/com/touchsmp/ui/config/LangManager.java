package com.touchsmp.ui.config;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class LangManager {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private FileConfiguration langConfig;
    private FileConfiguration fallbackConfig;
    private String activeLang = "vi";

    public LangManager(JavaPlugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
        reload();
    }

    public void reload() {
        File langDir = new File(plugin.getDataFolder(), "lang");
        if (!langDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            langDir.mkdirs();
        }
        saveIfMissing("lang/vi.yml");
        saveIfMissing("lang/en.yml");

        String req = config.getLanguage().toLowerCase(Locale.ROOT);
        if (req.isEmpty() || req.contains("/") || req.contains("\\") || req.contains("..")) {
            req = "vi";
        }
        File file = new File(plugin.getDataFolder(), "lang/" + req + ".yml");
        if (!file.exists()) {
            plugin.getLogger().warning("Language file lang/" + req + ".yml not found -> falling back to vi.yml");
            req = "vi";
            file = new File(plugin.getDataFolder(), "lang/vi.yml");
        }
        this.activeLang = req;
        this.langConfig = YamlConfiguration.loadConfiguration(file);

        InputStream defStream = plugin.getResource("lang/" + req + ".yml");
        if (defStream == null) {
            defStream = plugin.getResource("lang/vi.yml");
        }
        if (defStream != null) {
            this.fallbackConfig = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defStream, StandardCharsets.UTF_8)
            );
        } else {
            this.fallbackConfig = this.langConfig;
        }
    }

    private void saveIfMissing(String path) {
        File out = new File(plugin.getDataFolder(), path);
        if (!out.exists() && plugin.getResource(path) != null) {
            plugin.saveResource(path, false);
        }
    }

    public String getActiveLang() {
        return activeLang;
    }

    public String color(String raw) {
        if (raw == null) return "";
        return ChatColor.translateAlternateColorCodes('&', raw.replace("\\n", "\n"));
    }

    public String get(String path, String... replacements) {
        String val = langConfig != null ? langConfig.getString(path) : null;
        if (val == null && fallbackConfig != null) {
            val = fallbackConfig.getString(path);
        }
        String text = val != null ? val : path;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            String k = replacements[i];
            String v = replacements[i + 1] != null ? replacements[i + 1] : "";
            text = text.replace("{" + k + "}", v);
        }
        return color(text);
    }

    public String msg(String key, String... replacements) {
        return get("prefix") + get("messages." + key, replacements);
    }
}
