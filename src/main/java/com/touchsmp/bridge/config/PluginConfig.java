package com.touchsmp.bridge.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Typed configuration wrapper that keeps secrets (MOD_API_KEY) separated from config.yml
 * and supports safe hot-reloading without server restarts.
 */
public class PluginConfig {
    private static final String DEFAULT_KEY_PLACEHOLDER = "CHANGE_ME_MOD_API_KEY";

    private final JavaPlugin plugin;
    private File secretsFile;
    private FileConfiguration secretsConfig;
    private String apiKeySource = "none";

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        ensureSecretsFile();
        this.secretsConfig = YamlConfiguration.loadConfiguration(secretsFile);
        resolveApiKeySource();
    }

    private void ensureSecretsFile() {
        this.secretsFile = new File(plugin.getDataFolder(), "secrets.yml");
        if (!secretsFile.exists()) {
            plugin.saveResource("secrets.yml", false);
        }
    }

    private void resolveApiKeySource() {
        String env = System.getenv("TSMP_MOD_API_KEY");
        if (env != null && !env.trim().isEmpty()) {
            this.apiKeySource = "env:TSMP_MOD_API_KEY";
            return;
        }
        String secret = secretsConfig != null ? secretsConfig.getString("mod-api-key", "") : "";
        if (isValidKey(secret)) {
            this.apiKeySource = "secrets.yml";
            return;
        }
        String legacy = plugin.getConfig().getString("api.key", "");
        if (isValidKey(legacy)) {
            this.apiKeySource = "config.yml (legacy fallback)";
            return;
        }
        this.apiKeySource = "missing";
    }

    private boolean isValidKey(String raw) {
        if (raw == null) return false;
        String k = raw.trim();
        return !k.isEmpty() && !DEFAULT_KEY_PLACEHOLDER.equalsIgnoreCase(k);
    }

    public String getApiKey() {
        String env = System.getenv("TSMP_MOD_API_KEY");
        if (env != null && !env.trim().isEmpty()) return env.trim();
        String secret = secretsConfig != null ? secretsConfig.getString("mod-api-key", "") : "";
        if (isValidKey(secret)) return secret.trim();
        String legacy = plugin.getConfig().getString("api.key", "");
        if (isValidKey(legacy)) return legacy.trim();
        return "";
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    public String getApiKeySource() {
        return apiKeySource;
    }

    public FileConfiguration raw() {
        return plugin.getConfig();
    }

    public void save() {
        plugin.saveConfig();
    }

    public void saveSecrets() {
        if (secretsConfig == null || secretsFile == null) return;
        try {
            secretsConfig.save(secretsFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save secrets.yml: " + e.getMessage());
        }
    }

    public String getLanguage() {
        String l = raw().getString("language", "vi");
        return (l == null || l.trim().isEmpty()) ? "vi" : l.trim().toLowerCase(Locale.ROOT);
    }

    public String getMappedCommand(String key, String fallback) {
        String val = raw().getString("commands-map." + key, fallback);
        return (val != null && !val.trim().isEmpty()) ? val.trim() : fallback;
    }

    public String getApiUrl() {
        String u = raw().getString("api.url", "https://b-tver.onrender.com");
        return u == null ? "" : u.trim();
    }

    public String getEndpoint(String key, String fallback) {
        String path = raw().getString("api.endpoints." + key, fallback);
        return (path == null || path.trim().isEmpty()) ? fallback : path.trim();
    }

    public int getConnectTimeoutSec() {
        return clamp(raw().getInt("api.connect-timeout-seconds", 10), 3, 30);
    }

    public int getTimeoutSec() {
        return clamp(raw().getInt("api.timeout-seconds", 15), 5, 60);
    }

    public int getWakeupTimeoutSec() {
        return clamp(raw().getInt("api.wakeup-timeout-seconds", 55), 15, 120);
    }

    public int getStateTimeoutSec() {
        return clamp(raw().getInt("api.state-timeout-seconds", 10), 3, 30);
    }

    public int getBatchChunkSize() {
        return clamp(raw().getInt("api.batch-chunk-size", 5), 1, 20);
    }

    public int getMaxCommandLength() {
        return clamp(raw().getInt("api.max-command-length", 160), 32, 512);
    }

    public boolean isStripBedrockDotForSender() {
        return raw().getBoolean("api.strip-bedrock-dot-for-sender", true);
    }

    public boolean isStripBedrockDotForGuard() {
        return raw().getBoolean("api.strip-bedrock-dot-for-guard", true);
    }

    public boolean isStripBedrockDotForAttack() {
        return raw().getBoolean("api.strip-bedrock-dot-for-attack", false);
    }

    public boolean isMultiBotParamEnabled() {
        return raw().getBoolean("api.multi-bot-param", false);
    }

    public Material getRemoteMaterial() {
        String name = raw().getString("remote-item.material", "NETHER_STAR");
        Material m = Material.matchMaterial(name != null ? name.trim() : "NETHER_STAR");
        return m != null ? m : Material.NETHER_STAR;
    }

    public boolean isRemotePreventDrop() {
        return raw().getBoolean("remote-item.prevent-drop", true);
    }

    public boolean isRemotePreventCraft() {
        return raw().getBoolean("remote-item.prevent-craft", true);
    }

    public long getRemoteCooldownMs() {
        return Math.max(100L, Math.min(3000L, raw().getLong("remote-item.cooldown-ms", 450L)));
    }

    public List<String> getPvpStyles() {
        List<String> list = raw().getStringList("pvp.styles");
        return list.isEmpty() ? Arrays.asList("full", "kiem", "crystal", "cung", "thu") : new ArrayList<>(list);
    }

    public List<String> getPvpSkills() {
        List<String> list = raw().getStringList("pvp.skills");
        return list.isEmpty() ? Arrays.asList("crystal", "pearl", "ninja", "cung", "mace", "cobweb") : new ArrayList<>(list);
    }

    public String getBedrockIcon(String key, String fallback) {
        String path = raw().getString("bedrock-icons." + key, fallback);
        return (path == null || path.trim().isEmpty()) ? fallback : path.trim();
    }

    public List<String> getMiningBlocks() {
        List<String> list = raw().getStringList("mining.blocks");
        return list.isEmpty() ? Arrays.asList("oak_log", "stone", "iron_ore", "diamond_ore") : new ArrayList<>(list);
    }

    public List<String> getMiningCounts() {
        List<String> list = raw().getStringList("mining.counts");
        return list.isEmpty() ? Arrays.asList("16", "32", "64", "128", "256") : new ArrayList<>(list);
    }

    public List<String> getPlayTimeOptions() {
        List<String> list = raw().getStringList("session.play-time-options");
        return list.isEmpty() ? Arrays.asList("60", "360", "720", "1440") : new ArrayList<>(list);
    }

    public List<String> getKnownBots() {
        List<String> list = new ArrayList<>();
        for (String b : raw().getStringList("bots.known-names")) {
            if (b != null && !b.trim().isEmpty()) {
                list.add(b.trim());
            }
        }
        String active = getActiveBotConfigName();
        boolean found = list.stream().anyMatch(s -> s.equalsIgnoreCase(active));
        if (!found) list.add(0, active);
        return list;
    }

    public String getActiveBotConfigName() {
        String a = raw().getString("bots.active-name", "");
        if (a != null && !a.trim().isEmpty()) return a.trim();
        String c = raw().getString("session.custom-username", "HuyHoangVN");
        return (c != null && !c.trim().isEmpty()) ? c.trim() : "HuyHoangVN";
    }

    public void setActiveBotConfigName(String newName) {
        String clean = newName.trim();
        raw().set("bots.active-name", clean);
        raw().set("session.custom-username", clean);
        List<String> list = new ArrayList<>(raw().getStringList("bots.known-names"));
        boolean exists = list.stream().anyMatch(s -> s != null && s.trim().equalsIgnoreCase(clean));
        if (!exists) {
            list.add(clean);
            raw().set("bots.known-names", list);
        }
        save();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
