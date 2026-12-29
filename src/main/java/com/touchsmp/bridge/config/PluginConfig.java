package com.touchsmp.bridge.config;

import com.touchsmp.bridge.api.BotNode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Typed configuration wrapper that separates:
 * - config.yml: human-edited settings & comments (NEVER overwritten by plugin saves; auto-migrated with backup)
 * - secrets.yml: MOD_API_KEY + per-node node-keys (or env vars TSMP_MOD_API_KEY / TSMP_NODE_KEY_<ID>)
 * - data.yml: dynamic runtime state (UUID bindings, in-game allow/block edits, active bot, form overrides)
 */
public class PluginConfig {
    private static final String DEFAULT_KEY_PLACEHOLDER = "CHANGE_ME_MOD_API_KEY";
    private static final Set<String> CONFIG_SKIP_DEEP_MERGE = Set.of("quick-farms", "presets", "nodes");

    private final JavaPlugin plugin;
    private File secretsFile;
    private FileConfiguration secretsConfig;
    private File dataFile;
    private FileConfiguration dataConfig;
    private String apiKeySource = "none";

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        YamlMigrationHelper.ensureAndMigrate(plugin, "config.yml", configFile, CONFIG_SKIP_DEEP_MERGE);
        plugin.reloadConfig();
        ensureSecretsFile();
        ensureDataFile();
        this.secretsConfig = YamlConfiguration.loadConfiguration(secretsFile);
        this.dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        migrateLegacyApiKeyIfNeeded();
        resolveApiKeySource();
    }

    private void ensureSecretsFile() {
        this.secretsFile = new File(plugin.getDataFolder(), "secrets.yml");
        YamlMigrationHelper.ensureAndMigrate(plugin, "secrets.yml", secretsFile, Set.of());
    }

    private void migrateLegacyApiKeyIfNeeded() {
        if (secretsConfig == null) return;
        String env = System.getenv("TSMP_MOD_API_KEY");
        if (env != null && !env.trim().isEmpty()) return;
        String secret = secretsConfig.getString("mod-api-key", "");
        if (isValidKey(secret)) return;
        String legacy = plugin.getConfig().getString("api.key", "");
        if (isValidKey(legacy)) {
            secretsConfig.set("mod-api-key", legacy.trim());
            try {
                secretsConfig.save(secretsFile);
                plugin.getLogger().info("[Migration] Migrated legacy api.key from config.yml into secrets.yml (config.yml left intact).");
            } catch (IOException e) {
                plugin.getLogger().warning("[Migration] Could not save migrated key to secrets.yml: " + e.getMessage());
            }
        }
    }

    private void ensureDataFile() {
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        if (!dataFile.exists()) {
            try {
                File parent = dataFile.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                //noinspection ResultOfMethodCallIgnored
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("Failed to create data.yml: " + e.getMessage());
            }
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

    /** Read-only view of config.yml (comments remain preserved on disk). */
    public FileConfiguration raw() {
        return plugin.getConfig();
    }

    /** Mutable runtime state stored inside data.yml. */
    public FileConfiguration data() {
        return dataConfig;
    }

    public void saveData() {
        if (dataConfig == null || dataFile == null) return;
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save data.yml: " + e.getMessage());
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

    /**
     * Replaces {cmd.<key>} tokens using commands-map from config.yml so quick-farms and presets
     * never need to hardcode bot command syntax.
     */
    public String expandCommandPlaceholders(String rawCmd) {
        if (rawCmd == null || !rawCmd.contains("{cmd.")) return rawCmd == null ? "" : rawCmd;
        String result = rawCmd;
        ConfigurationSection sec = raw().getConfigurationSection("commands-map");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                String val = sec.getString(key, "");
                if (val != null && !val.trim().isEmpty()) {
                    result = result.replace("{cmd." + key + "}", val.trim());
                }
            }
        }
        return result;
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

    public int getStandardTimeoutSec() {
        return clamp(raw().getInt("api.standard-timeout-seconds", 12), 4, 45);
    }

    public int getStandardStateTimeoutSec() {
        return clamp(raw().getInt("api.standard-state-timeout-seconds", 6), 3, 20);
    }

    public int getBatchChunkSize() {
        return clamp(raw().getInt("api.batch-chunk-size", 10), 1, 10);
    }

    public int getMaxCommandLength() {
        return clamp(raw().getInt("api.max-command-length", 160), 32, 512);
    }

    /** Optional extra JSON fields (sender_raw, is_bedrock); off by default for strict v2 backends. */
    public boolean isSendExtendedMetadata() {
        return raw().getBoolean("api.send-extended-metadata", false);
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

    // ---- Multi-Backend Nodes (Render + Standard/Always-On hosts in parallel) ----

    public List<BotNode> getNodes() {
        List<BotNode> list = new ArrayList<>();
        ConfigurationSection sec = raw().getConfigurationSection("nodes");
        if (sec != null) {
            boolean first = true;
            for (String id : sec.getKeys(false)) {
                ConfigurationSection ns = sec.getConfigurationSection(id);
                if (ns == null) continue;
                boolean enabled = ns.getBoolean("enabled", true);
                String type = ns.getString("type", BotNode.TYPE_RENDER);
                String instance = ns.getString("instance", "");
                String label = ns.getString("label", "");
                String url = ns.getString("url", "");
                String botName = ns.getString("bot-name", first ? getActiveBotConfigName() : id);
                Boolean randomUsername = ns.contains("random-username") ? ns.getBoolean("random-username") : null;
                String version = ns.getString("version", "");
                boolean autoStart = ns.getBoolean("auto-start", true);
                boolean autoStop = ns.getBoolean("auto-stop", true);
                list.add(new BotNode(id, enabled, type, instance, label, url, botName, randomUsername, version, autoStart, autoStop, first));
                first = false;
            }
        }
        if (list.isEmpty()) {
            list.add(new BotNode(
                    "default", true, BotNode.TYPE_RENDER, "", "Render",
                    getApiUrl(), getActiveBotConfigName(), null,
                    getSessionString("version", "1.20.4"),
                    getLifecycleBoolean("auto-start", true),
                    getLifecycleBoolean("auto-stop-on-shutdown", true),
                    true
            ));
        }
        return list;
    }

    public List<BotNode> getEnabledNodes() {
        List<BotNode> out = new ArrayList<>();
        for (BotNode n : getNodes()) {
            if (n.isEnabled()) out.add(n);
        }
        return out;
    }

    public BotNode findNodeForBotExact(String botNameOrId) {
        if (botNameOrId == null || botNameOrId.trim().isEmpty()) return null;
        String target = botNameOrId.trim();
        for (BotNode n : getEnabledNodes()) {
            if (n.getBotName().equalsIgnoreCase(target) || n.getId().equalsIgnoreCase(target)) {
                return n;
            }
        }
        return null;
    }

    public BotNode getNodeForBot(String botName) {
        BotNode exact = findNodeForBotExact(botName);
        if (exact != null) return exact;
        List<BotNode> enabled = getEnabledNodes();
        if (!enabled.isEmpty()) return enabled.get(0);
        return getNodes().get(0);
    }

    public BotNode getActiveNode() {
        return getNodeForBot(getActiveBotConfigName());
    }

    private boolean isNodeKeyValid(String raw) {
        if (raw == null) return false;
        String k = raw.trim();
        return !k.isEmpty()
                && !DEFAULT_KEY_PLACEHOLDER.equalsIgnoreCase(k)
                && !k.toUpperCase(Locale.ROOT).startsWith("CHANGE_ME");
    }

    /**
     * Appends "@<instance>" to a shared MOD_API_KEY so one key can route across
     * multiple backends (e.g. @render, @aistudio). Skips appending if already containing '@'.
     */
    public static String appendInstanceSuffix(String key, String instance) {
        if (key == null) return "";
        String k = key.trim();
        if (k.isEmpty()) return "";
        if (instance == null || instance.isBlank()) return k;
        if (k.contains("@")) return k;
        return k + "@" + instance.trim().toLowerCase(Locale.ROOT);
    }

    public String getNodeApiKey(BotNode node) {
        if (node == null) return getApiKey();
        String envId = node.getId().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
        String nodeEnv = System.getenv("TSMP_NODE_KEY_" + envId);
        if (isNodeKeyValid(nodeEnv)) return nodeEnv.trim();

        if (secretsConfig != null) {
            String sk = secretsConfig.getString("node-keys." + node.getId(), "");
            if (isNodeKeyValid(sk)) return sk.trim();
        }
        // Fallback to shared root mod-api-key when node has an explicit instance tag or is the primary node.
        // Auto-appends "@<instance>" (avoiding duplicates if the key already contains '@').
        if (node.hasInstance() || node.isPrimaryFallback()) {
            return appendInstanceSuffix(getApiKey(), node.getInstance());
        }
        return "";
    }

    public String getNodeKeySource(BotNode node) {
        if (node == null) return getApiKeySource();
        String envId = node.getId().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "_");
        String nodeEnv = System.getenv("TSMP_NODE_KEY_" + envId);
        if (isNodeKeyValid(nodeEnv)) return "env:TSMP_NODE_KEY_" + envId;
        if (secretsConfig != null && isNodeKeyValid(secretsConfig.getString("node-keys." + node.getId(), ""))) {
            return "secrets.yml:node-keys." + node.getId();
        }
        String shared = getApiKey();
        if ((node.hasInstance() || node.isPrimaryFallback()) && !shared.isEmpty()) {
            if (node.hasInstance()) {
                return getApiKeySource() + (shared.contains("@") ? " (key already has @)" : " (+@" + node.getInstance() + ")");
            }
            return getApiKeySource();
        }
        return "missing";
    }

    public boolean hasNodeApiKey(BotNode node) {
        return !getNodeApiKey(node).isEmpty();
    }

    public boolean hasAnyNodeApiKey() {
        for (BotNode n : getEnabledNodes()) {
            if (hasNodeApiKey(n)) return true;
        }
        return hasApiKey();
    }

    // ---- Lifecycle & Session getters (data.yml override -> config.yml default) ----

    public boolean getLifecycleBoolean(String key, boolean fallback) {
        String overridePath = "lifecycle-overrides." + key;
        if (dataConfig != null && dataConfig.contains(overridePath)) {
            return dataConfig.getBoolean(overridePath, fallback);
        }
        return raw().getBoolean("auto-lifecycle." + key, fallback);
    }

    public void setLifecycleOverride(String key, boolean value) {
        dataConfig.set("lifecycle-overrides." + key, value);
        saveData();
    }

    public boolean getSessionBoolean(String key, boolean fallback) {
        String overridePath = "session-overrides." + key;
        if (dataConfig != null && dataConfig.contains(overridePath)) {
            return dataConfig.getBoolean(overridePath, fallback);
        }
        return raw().getBoolean("session." + key, fallback);
    }

    public String getSessionString(String key, String fallback) {
        String overridePath = "session-overrides." + key;
        if (dataConfig != null && dataConfig.contains(overridePath)) {
            String val = dataConfig.getString(overridePath);
            if (val != null) return val.trim();
        }
        String val = raw().getString("session." + key, fallback);
        return val != null ? val.trim() : fallback;
    }

    public void setSessionOverride(String key, Object value) {
        dataConfig.set("session-overrides." + key, value);
        saveData();
    }

    // ---- Remote item ----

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

    // ---- Lists & Catalogs ----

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
        for (BotNode n : getEnabledNodes()) {
            addUniqueIgnoreCase(list, n.getBotName());
        }
        for (String b : raw().getStringList("bots.known-names")) {
            addUniqueIgnoreCase(list, b);
        }
        if (dataConfig != null) {
            for (String b : dataConfig.getStringList("bots.extra-names")) {
                addUniqueIgnoreCase(list, b);
            }
        }
        addUniqueIgnoreCase(list, getActiveBotConfigName());
        return list;
    }

    public String getActiveBotConfigName() {
        if (dataConfig != null && dataConfig.contains("bots.active-name")) {
            String d = dataConfig.getString("bots.active-name", "");
            if (d != null && !d.trim().isEmpty()) return d.trim();
        }
        String a = raw().getString("bots.active-name", "");
        if (a != null && !a.trim().isEmpty()) return a.trim();
        String c = getSessionString("custom-username", "MinhKhoiVN");
        return c.isEmpty() ? "MinhKhoiVN" : c;
    }

    public void setActiveBotConfigName(String newName) {
        String clean = newName.trim();
        dataConfig.set("bots.active-name", clean);
        dataConfig.set("session-overrides.custom-username", clean);
        List<String> extra = new ArrayList<>(dataConfig.getStringList("bots.extra-names"));
        boolean inConfig = raw().getStringList("bots.known-names").stream()
                .anyMatch(s -> s != null && s.trim().equalsIgnoreCase(clean));
        if (!inConfig) {
            addUniqueIgnoreCase(extra, clean);
            dataConfig.set("bots.extra-names", extra);
        }
        saveData();
    }

    private void addUniqueIgnoreCase(List<String> list, String value) {
        if (value == null || value.trim().isEmpty()) return;
        String clean = value.trim();
        boolean exists = list.stream().anyMatch(s -> s.equalsIgnoreCase(clean));
        if (!exists) list.add(clean);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
