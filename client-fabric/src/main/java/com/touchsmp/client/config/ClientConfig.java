package com.touchsmp.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits shareable settings (config/touchsmp-bridge.json) from the secret API key
 * (config/touchsmp-secrets.json) so keys are never accidentally shared or committed.
 */
public final class ClientConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("TouchSmpBotBridge");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final int TRANSPORT_API = 0;
    public static final int TRANSPORT_MSG = 1;
    public static final int TRANSPORT_CHAT = 2;

    public static final int KIT_MODE_BRIDGE = 0;
    public static final int KIT_MODE_OP_GIVE = 1;
    public static final int KIT_MODE_SURVIVAL = 2;

    public static final int HUD_FULL = 0;
    public static final int HUD_COMPACT = 1;
    public static final int HUD_HIDDEN = 2;

    public static final int HUD_TOP_LEFT = 0;
    public static final int HUD_TOP_RIGHT = 1;
    public static final int HUD_BOTTOM_LEFT = 2;

    // Connection & Backend API v2
    public String apiBaseUrl = "https://b-tver.onrender.com";
    public transient String apiKey = ""; // stored ONLY in touchsmp-secrets.json
    public String authModName = "TouchSMP";
    public int transportMode = TRANSPORT_API;
    public boolean liveStreamEnabled = true;
    public int pollIntervalAliveSec = 6;
    public int pollIntervalIdleSec = 20;
    public int requestTimeoutSec = 45;

    // Endpoints (customizable without rebuilding)
    public String endpointPing = "/api/mod/ping";
    public String endpointHandshake = "/api/mod/handshake";
    public String endpointBots = "/api/mod/bots";
    public String endpointLogs = "/api/mod/logs";
    public String endpointCommands = "/api/mod/commands";
    public String endpointState = "/api/mod/state";
    public String endpointCommand = "/api/mod/command";
    public String endpointBatch = "/api/mod/batch";
    public String endpointEvents = "/api/mod/events";
    public String endpointStart = "/api/mod/bot/start";
    public String endpointStop = "/api/mod/bot/stop";
    public String endpointRestart = "/api/mod/bot/restart";
    public String endpointInventory = "/api/mod/inventory";
    public String endpointPlayers = "/api/mod/players";
    public String endpointPos = "/api/mod/pos";
    public String endpointHealth = "/api/mod/health";
    public String endpointChat = "/api/mod/chat";
    public String endpointAction = "/api/mod/action";

    // Bots & Squad
    public String primaryBot = "HuyHoangVN";
    public String secondaryBot = "";
    public List<String> botSquad = new ArrayList<>();
    public boolean broadcastToSquad = false;

    // Behavior & Automation
    public boolean autoAuthOnJoin = false;
    public boolean autoDetectBot = true;
    public boolean autoAcceptBotTpa = false;
    public boolean compactBotReplies = true;
    public boolean serverPluginIntegration = true;

    // Kit settings
    public int kitDeliveryMode = KIT_MODE_BRIDGE;
    public boolean kitUse121Syntax = true;
    public boolean kitAutoStop = true;
    public boolean kitAutoEquip = true;
    public boolean kitAutoResume = false;

    // UI & Localization
    public String language = "vi_vn";
    public int themeIndex = 0; // 0 = Obsidian Glass (new default)
    public int hudMode = HUD_FULL;
    public int hudCorner = HUD_TOP_LEFT;
    public boolean showSecondaryHud = true;
    public boolean showQuickOpenButtons = true;

    // Customizable 74-command map synced with b-tver
    public Map<String, String> commandsMap = defaultCommandsMap();

    private static final ClientConfig INSTANCE = new ClientConfig();

    private ClientConfig() {
    }

    public static ClientConfig get() {
        return INSTANCE;
    }

    public static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("touchsmp-bridge.json");
    }

    public static Path secretsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("touchsmp-secrets.json");
    }

    public boolean isVietnamese() {
        return language == null || !language.toLowerCase().startsWith("en");
    }

    public String cmd(String key) {
        if (commandsMap != null && commandsMap.containsKey(key)) {
            String val = commandsMap.get(key);
            if (val != null && !val.isBlank()) {
                return val.trim();
            }
        }
        return defaultCommandsMap().getOrDefault(key, "!" + key);
    }

    public List<String> activeTargets() {
        List<String> list = new ArrayList<>();
        if (broadcastToSquad && !botSquad.isEmpty()) {
            for (String b : botSquad) {
                if (b != null && !b.isBlank() && !containsIgnoreCase(list, b)) {
                    list.add(b.trim());
                }
            }
        }
        if (list.isEmpty() && primaryBot != null && !primaryBot.isBlank()) {
            list.add(primaryBot.trim());
        }
        return list;
    }

    public boolean isInSquad(String name) {
        return containsIgnoreCase(botSquad, name);
    }

    public void toggleSquadMember(String name) {
        if (name == null || name.isBlank()) return;
        String trimmed = name.trim();
        for (int i = 0; i < botSquad.size(); i++) {
            if (botSquad.get(i).equalsIgnoreCase(trimmed)) {
                botSquad.remove(i);
                save();
                return;
            }
        }
        botSquad.add(trimmed);
        save();
    }

    public void ensureBotDefaults() {
        if (primaryBot == null || primaryBot.isBlank()) {
            primaryBot = "HuyHoangVN";
        }
        if (secondaryBot == null) {
            secondaryBot = "";
        }
        if (botSquad == null) {
            botSquad = new ArrayList<>();
        }
        if (commandsMap == null) {
            commandsMap = new LinkedHashMap<>();
        }
        Map<String, String> defaults = defaultCommandsMap();
        for (Map.Entry<String, String> e : defaults.entrySet()) {
            commandsMap.putIfAbsent(e.getKey(), e.getValue());
        }
        if (apiBaseUrl == null || apiBaseUrl.isBlank()) {
            apiBaseUrl = "https://b-tver.onrender.com";
        }
        if (pollIntervalAliveSec < 3) pollIntervalAliveSec = 3;
        if (pollIntervalIdleSec < 8) pollIntervalIdleSec = 8;
        if (requestTimeoutSec < 10) requestTimeoutSec = 10;
    }

    public static void load() {
        INSTANCE.ensureBotDefaults();
        Path cfg = configFile();
        if (Files.exists(cfg)) {
            try {
                String raw = Files.readString(cfg, StandardCharsets.UTF_8);
                JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                INSTANCE.applyJson(obj);
            } catch (Exception e) {
                LOGGER.warn("Failed to read {}: {}", cfg, e.getMessage());
            }
        }
        Path sec = secretsFile();
        if (Files.exists(sec)) {
            try {
                String raw = Files.readString(sec, StandardCharsets.UTF_8);
                JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                if (obj.has("apiKey") && obj.get("apiKey").isJsonPrimitive()) {
                    INSTANCE.apiKey = obj.get("apiKey").getAsString().trim();
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to read {}: {}", sec, e.getMessage());
            }
        }
        INSTANCE.ensureBotDefaults();
        // Ensure files exist on first run for easy editing
        if (!Files.exists(cfg)) {
            save();
        }
        if (!Files.exists(sec)) {
            saveSecrets();
        }
    }

    public static void save() {
        try {
            Path cfg = configFile();
            Files.createDirectories(cfg.getParent());
            String json = GSON.toJson(INSTANCE);
            Files.writeString(cfg, json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Failed to save config: {}", e.getMessage());
        }
    }

    public static void saveSecrets() {
        try {
            Path sec = secretsFile();
            Files.createDirectories(sec.getParent());
            JsonObject obj = new JsonObject();
            obj.addProperty("_note", "Keep this file private. Do NOT share or commit your MOD_API_KEY.");
            obj.addProperty("apiKey", INSTANCE.apiKey == null ? "" : INSTANCE.apiKey.trim());
            Files.writeString(sec, GSON.toJson(obj), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Failed to save secrets: {}", e.getMessage());
        }
    }

    private void applyJson(JsonObject obj) {
        apiBaseUrl = str(obj, "apiBaseUrl", apiBaseUrl);
        authModName = str(obj, "authModName", authModName);
        transportMode = num(obj, "transportMode", transportMode);
        liveStreamEnabled = bool(obj, "liveStreamEnabled", liveStreamEnabled);
        pollIntervalAliveSec = num(obj, "pollIntervalAliveSec", pollIntervalAliveSec);
        pollIntervalIdleSec = num(obj, "pollIntervalIdleSec", pollIntervalIdleSec);
        requestTimeoutSec = num(obj, "requestTimeoutSec", requestTimeoutSec);

        endpointPing = str(obj, "endpointPing", endpointPing);
        endpointHandshake = str(obj, "endpointHandshake", endpointHandshake);
        endpointBots = str(obj, "endpointBots", endpointBots);
        endpointLogs = str(obj, "endpointLogs", endpointLogs);
        endpointCommands = str(obj, "endpointCommands", endpointCommands);
        endpointState = str(obj, "endpointState", endpointState);
        endpointCommand = str(obj, "endpointCommand", endpointCommand);
        endpointBatch = str(obj, "endpointBatch", endpointBatch);
        endpointEvents = str(obj, "endpointEvents", endpointEvents);
        endpointStart = str(obj, "endpointStart", endpointStart);
        endpointStop = str(obj, "endpointStop", endpointStop);
        endpointRestart = str(obj, "endpointRestart", endpointRestart);
        endpointInventory = str(obj, "endpointInventory", endpointInventory);
        endpointPlayers = str(obj, "endpointPlayers", endpointPlayers);
        endpointPos = str(obj, "endpointPos", endpointPos);
        endpointHealth = str(obj, "endpointHealth", endpointHealth);
        endpointChat = str(obj, "endpointChat", endpointChat);
        endpointAction = str(obj, "endpointAction", endpointAction);

        primaryBot = str(obj, "primaryBot", primaryBot);
        secondaryBot = str(obj, "secondaryBot", secondaryBot);
        if (obj.has("botSquad") && obj.get("botSquad").isJsonArray()) {
            List<String> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("botSquad")) {
                if (el.isJsonPrimitive()) {
                    String s = el.getAsString().trim();
                    if (!s.isEmpty() && !containsIgnoreCase(loaded, s)) {
                        loaded.add(s);
                    }
                }
            }
            botSquad = loaded;
        }
        broadcastToSquad = bool(obj, "broadcastToSquad", broadcastToSquad);

        autoAuthOnJoin = bool(obj, "autoAuthOnJoin", autoAuthOnJoin);
        autoDetectBot = bool(obj, "autoDetectBot", autoDetectBot);
        autoAcceptBotTpa = bool(obj, "autoAcceptBotTpa", autoAcceptBotTpa);
        compactBotReplies = bool(obj, "compactBotReplies", compactBotReplies);
        serverPluginIntegration = bool(obj, "serverPluginIntegration", serverPluginIntegration);

        kitDeliveryMode = num(obj, "kitDeliveryMode", kitDeliveryMode);
        kitUse121Syntax = bool(obj, "kitUse121Syntax", kitUse121Syntax);
        kitAutoStop = bool(obj, "kitAutoStop", kitAutoStop);
        kitAutoEquip = bool(obj, "kitAutoEquip", kitAutoEquip);
        kitAutoResume = bool(obj, "kitAutoResume", kitAutoResume);

        language = str(obj, "language", language);
        themeIndex = num(obj, "themeIndex", themeIndex);
        hudMode = num(obj, "hudMode", hudMode);
        hudCorner = num(obj, "hudCorner", hudCorner);
        showSecondaryHud = bool(obj, "showSecondaryHud", showSecondaryHud);
        showQuickOpenButtons = bool(obj, "showQuickOpenButtons", showQuickOpenButtons);

        if (obj.has("commandsMap") && obj.get("commandsMap").isJsonObject()) {
            JsonObject mapObj = obj.getAsJsonObject("commandsMap");
            for (String k : mapObj.keySet()) {
                JsonElement v = mapObj.get(k);
                if (v != null && v.isJsonPrimitive()) {
                    commandsMap.put(k, v.getAsString());
                }
            }
        }
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static int num(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static boolean bool(JsonObject o, String k, boolean def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsBoolean() : def;
    }

    private static boolean containsIgnoreCase(List<String> list, String target) {
        for (String s : list) {
            if (s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    /**
     * All 90 b-tver commands synced with BACKEND_CONTRACT.md & Server Plugin v4.7.0.
     */
    public static Map<String, String> defaultCommandsMap() {
        Map<String, String> m = new LinkedHashMap<>();
        // Movement & Teleport (25)
        m.put("di", "!di");
        m.put("goto", "!goto");
        m.put("den", "!den");
        m.put("follow", "!follow");
        m.put("sethome", "!sethome");
        m.put("home", "!home");
        m.put("patrol", "!patrol");
        m.put("unstuck", "!unstuck");
        m.put("tpa", "!tpa");
        m.put("tpaccept", "!tpaccept");
        m.put("tpdeny", "!tpdeny");
        m.put("tpcancel", "!tpcancel");
        m.put("ngoi", "!ngoi");
        m.put("nhay", "!nhay");
        m.put("pos", "!pos");
        m.put("look", "!look");
        m.put("circle", "!circle");
        m.put("back", "!back");
        m.put("sprint", "!sprint");
        m.put("spawn", "!spawn");
        m.put("warp", "!warp");
        m.put("waypoint", "!waypoint");
        m.put("yaw", "!yaw");
        m.put("swim", "!swim");
        m.put("dodge", "!dodge");
        // Gather, Farm & Survival (22)
        m.put("dao", "!dao");
        m.put("chop", "!chop");
        m.put("farm", "!farm");
        m.put("hunt", "!hunt");
        m.put("fish", "!fish");
        m.put("pickup", "!pickup");
        m.put("smelt", "!smelt");
        m.put("craft", "!craft");
        m.put("sleep", "!sleep");
        m.put("respawn", "!respawn");
        m.put("afk", "!afk");
        m.put("tunnel", "!tunnel");
        m.put("pillar", "!pillar");
        m.put("scan", "!scan");
        m.put("plant", "!plant");
        m.put("use", "!use");
        m.put("attack_mob", "!attack_mob");
        m.put("wander", "!wander");
        m.put("bridge", "!bridge");
        m.put("digdown", "!digdown");
        m.put("torch", "!torch");
        m.put("weather", "!weather");
        // Inventory & Delivery (17)
        m.put("tui", "!tui");
        m.put("ve", "!ve");
        m.put("vutdo", "!vutdo");
        m.put("catdo", "!catdo");
        m.put("an", "!an");
        m.put("macdo", "!macdo");
        m.put("totem", "!totem");
        m.put("cam", "!cam");
        m.put("hotbar", "!hotbar");
        m.put("give", "!give");
        m.put("take", "!take");
        m.put("sort", "!sort");
        m.put("swap", "!swap");
        m.put("armor", "!armor");
        m.put("count", "!count");
        m.put("open", "!open");
        m.put("trash", "!trash");
        // Combat & Support (9)
        m.put("pvp", "!pvp");
        m.put("danh", "!danh");
        m.put("kieupvp", "!kieupvp");
        m.put("hove", "!hove");
        m.put("assist", "!assist");
        m.put("retreat", "!retreat");
        m.put("shield", "!shield");
        m.put("target", "!target");
        m.put("bow", "!bow");
        // Control, Info & System (17)
        m.put("dung", "!dung");
        m.put("tiep", "!tiep");
        m.put("chat", "!chat");
        m.put("trangthai", "!trangthai");
        m.put("ping", "!ping");
        m.put("hud", "!hud");
        m.put("caidat", "!caidat");
        m.put("themchu", "!themchu");
        m.put("xoachu", "!xoachu");
        m.put("thoat", "!thoat");
        m.put("auth", "!auth");
        m.put("players", "!players");
        m.put("msg", "!msg");
        m.put("server", "!server");
        m.put("help", "!help");
        m.put("health", "!health");
        m.put("near", "!near");
        return m;
    }
}
