package com.touchsmp.bridge.config;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Multi-language loader supporting lang/vi.yml, lang/en.yml, and custom lang files
 * with hot-reload, zero-data-loss auto-migration, and same-language bundled fallback.
 */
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

    private void saveDefaultLanguages() {
        File langFolder = new File(plugin.getDataFolder(), "lang");
        if (!langFolder.exists()) {
            //noinspection ResultOfMethodCallIgnored
            langFolder.mkdirs();
        }
        migrateBundled("lang/vi.yml");
        migrateBundled("lang/en.yml");
    }

    private void migrateBundled(String resourcePath) {
        File outFile = new File(plugin.getDataFolder(), resourcePath);
        YamlMigrationHelper.ensureAndMigrate(plugin, resourcePath, outFile, Set.of());
    }

    public void reload() {
        saveDefaultLanguages();
        String requested = config.getLanguage().toLowerCase(Locale.ROOT);
        if (requested.isEmpty() || requested.contains("/") || requested.contains("\\") || requested.contains("..")) {
            requested = "vi";
        }
        this.activeLang = requested;

        File langFile = new File(plugin.getDataFolder(), "lang/" + activeLang + ".yml");
        if (!langFile.exists()) {
            plugin.getLogger().warning("Language file lang/" + activeLang + ".yml not found -> Falling back to lang/vi.yml");
            this.activeLang = "vi";
            langFile = new File(plugin.getDataFolder(), "lang/vi.yml");
        }
        this.langConfig = YamlConfiguration.loadConfiguration(langFile);

        // Prefer bundled file matching activeLang (fixes en.yml falling back to vi.yml)
        InputStream defStream = plugin.getResource("lang/" + activeLang + ".yml");
        if (defStream == null) {
            defStream = plugin.getResource("lang/vi.yml");
        }
        if (defStream != null) {
            this.fallbackConfig = YamlConfiguration.loadConfiguration(new InputStreamReader(defStream, StandardCharsets.UTF_8));
        } else {
            this.fallbackConfig = this.langConfig;
        }
    }

    public String getActiveLang() {
        return activeLang;
    }

    public String color(String raw) {
        if (raw == null) return "";
        return ChatColor.translateAlternateColorCodes('&', raw.replace("\\n", "\n"));
    }

    public String raw(String path) {
        String val = langConfig != null ? langConfig.getString(path) : null;
        if (val == null && fallbackConfig != null) {
            val = fallbackConfig.getString(path);
        }
        return val != null ? val : path;
    }

    public String get(String path, String... replacements) {
        String text = raw(path);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            String k = replacements[i];
            String v = replacements[i + 1] != null ? replacements[i + 1] : "";
            text = text.replace("{" + k + "}", v);
        }
        return color(text);
    }

    public String getOrDefault(String path, String defaultValue, String... replacements) {
        String val = langConfig != null ? langConfig.getString(path) : null;
        if (val == null && fallbackConfig != null) {
            val = fallbackConfig.getString(path);
        }
        String text = val != null ? val : defaultValue;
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

    public List<String> getList(String path, String... replacements) {
        List<String> src = langConfig != null ? langConfig.getStringList(path) : List.of();
        if (src.isEmpty() && fallbackConfig != null) {
            src = fallbackConfig.getStringList(path);
        }
        List<String> out = new ArrayList<>(src.size());
        for (String line : src) {
            String text = line;
            for (int i = 0; i + 1 < replacements.length; i += 2) {
                String k = replacements[i];
                String v = replacements[i + 1] != null ? replacements[i + 1] : "";
                text = text.replace("{" + k + "}", v);
            }
            out.add(color(text));
        }
        return out;
    }
}
