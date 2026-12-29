package com.touchsmp.updater.config;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class LangManager {
    private final JavaPlugin plugin;
    private final UpdaterConfig config;
    private YamlConfiguration lang;
    private YamlConfiguration fallback;
    private String activeLang = "vi";

    public LangManager(JavaPlugin plugin, UpdaterConfig config) {
        this.plugin = plugin;
        this.config = config;
        reload();
    }

    public void reload() {
        File dir = new File(plugin.getDataFolder(), "lang");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        saveIfMissing("lang/vi.yml");
        saveIfMissing("lang/en.yml");

        activeLang = config.getLanguage();
        File target = new File(dir, activeLang + ".yml");
        if (!target.exists()) {
            activeLang = "vi";
            target = new File(dir, "vi.yml");
        }
        lang = YamlConfiguration.loadConfiguration(target);
        try (InputStream in = plugin.getResource("lang/" + activeLang + ".yml")) {
            if (in != null) {
                fallback = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            } else {
                fallback = new YamlConfiguration();
            }
        } catch (Exception e) {
            fallback = new YamlConfiguration();
        }
    }

    private void saveIfMissing(String resource) {
        File out = new File(plugin.getDataFolder(), resource);
        if (!out.exists()) {
            plugin.saveResource(resource, false);
        }
    }

    public String getActiveLang() {
        return activeLang;
    }

    public String get(String path, String... pairs) {
        String s = lang.getString(path);
        if (s == null) s = fallback.getString(path, path);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.replace("{" + pairs[i] + "}", pairs[i + 1] == null ? "" : pairs[i + 1]);
        }
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    public String msg(String key, String... pairs) {
        return get("prefix") + get("messages." + key, pairs);
    }
}
