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
import java.util.Locale;
import java.util.Map;

/**
 * Splits shareable settings (config/touchsmp-bridge.json) from secret API keys
 * (config/touchsmp-secrets.json -> apiKey + optional per-bot botKeys) so keys are never leaked.
 * Supports unlimited Bot profiles, each with its own optional backend URL, instance tag
 * (e.g. "render" / "aistudio"), host type, MC version, and randomUsername override.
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

    public static final class BotProfile {
        public String id = "";
        public String name = "";
        public String instance = "";          // e.g. "render", "aistudio", or ""
        public String type = "render";        // "render" | "standard"
        public String apiBaseUrl = "";        // empty = inherit global ClientConfig.apiBaseUrl
        public transient String apiKey = "";  // stored ONLY in touchsmp-secrets.json -> botKeys.<id>
        public String version = "";           // optional MC version for /bot/start (e.g. "1.20.4", "1.21.4")
        public Boolean randomUsername = null; // null = inherit global ClientConfig.randomUsername
        public boolean enabled = true;

        public BotProfile() {
        }

        public BotProfile(String id, String name, String instance, String type, String apiBaseUrl, String version) {
            this.id = sanitizeId(id, name);
            this.name = name == null ? "" : name.trim();
            this.instance = normalizeInstance(instance);
            this.type = normalizeType(type);
            this.apiBaseUrl = apiBaseUrl == null ? "" : apiBaseUrl.trim();
            this.version = version == null ? "" : version.trim();
            this.enabled = true;
        }

        public boolean hasInstance() {
            return instance != null && !instance.isBlank();
        }

        public boolean isRender() {
            return "render".equals(normalizeType(type));
        }

        public String instanceBadge() {
            return hasInstance() ? ("@" + normalizeInstance(instance)) : "";
        }

        public String displayLabel() {
            String base = (name == null || name.isBlank()) ? id : name;
            return hasInstance() ? (base + " @" + normalizeInstance(instance)) : base;
        }

        public String hostOnly(String fallbackUrl) {
            String u = (apiBaseUrl != null && !apiBaseUrl.isBlank()) ? apiBaseUrl.trim() : (fallbackUrl == null ? "" : fallbackUrl.trim());
            if (u.isEmpty()) return "(empty)";
            int scheme = u.indexOf("://");
            if (scheme >= 0) u = u.substring(scheme + 3);
            int slash = u.indexOf('/');
            if (slash >= 0) u = u.substring(0, slash);
            return u;
        }
    }

    // Connection & Backend API v2
    public String apiBaseUrl = "https://b-tver.onrender.com";
    public transient String apiKey = ""; // stored ONLY in touchsmp-secrets.json
    public String authModName = "TouchSMP";
    public int transportMode = TRANSPORT_API;
    public boolean liveStreamEnabled = true;
    public int pollIntervalAliveSec = 6;
    public int pollIntervalIdleSec = 20;
    public int requestTimeoutSec = 45;
    public boolean randomUsername = true;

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

    // Bots & Squad (unlimited profiles + active target ID)
    public String activeBotId = "render-1";
    public String primaryBot = "HuyHoangVN";
    public String secondaryBot = "MinhKhoiVN";
    public List<BotProfile> bots = new ArrayList<>();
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

    public static final class CustomShortcut {
        public String label = "";
        public String command = ""; // supports macro chaining with ';' e.g. "feed; heal"

        public CustomShortcut() {
        }

        public CustomShortcut(String label, String command) {
            this.label = label == null ? "" : label.trim();
            this.command = command == null ? "" : command.trim();
        }

        public boolean isMacro() {
            return command != null && command.contains(";");
        }
    }

    public static final class Waypoint {
        public String name = "";
        public String dimension = "overworld";
        public double x = 0;
        public double y = 64;
        public double z = 0;
        public long createdAtMs = 0L;

        public Waypoint() {
        }

        public Waypoint(String name, String dimension, double x, double y, double z, long createdAtMs) {
            this.name = name == null ? "Mốc" : name.trim();
            this.dimension = (dimension == null || dimension.isBlank()) ? "overworld" : dimension.trim().toLowerCase(Locale.ROOT);
            this.x = x;
            this.y = y;
            this.z = z;
            this.createdAtMs = createdAtMs;
        }

        public String shortDim() {
            if (dimension.contains("nether")) return "Nether";
            if (dimension.contains("end")) return "End";
            return "OW";
        }
    }

    // UI & Localization
    public String language = "vi_vn";
    public int themeIndex = 0; // 0 = Obsidian Glass (new default)
    public boolean touchLargeMode = false; // Mobile/PojavLauncher bigger touch targets layout
    public int hudMode = HUD_FULL;
    public int hudCorner = HUD_TOP_LEFT;
    public float hudOpacity = 0.90f;
    public boolean showSecondaryHud = true;
    public boolean showQuickOpenButtons = true;

    // Player Mini-HUD (non-bot QoL, ideal for PojavLauncher without F3)
    public boolean showPlayerMiniHud = true;
    public boolean miniHudCoords = true;
    public boolean miniHudPerf = true;
    public boolean miniHudSupplies = true;
    public boolean miniHudDurability = true;

    // Non-bot QoL: Custom Shortcuts / Macros, Waypoints + Death Point, Friends & Recent Commands
    public List<CustomShortcut> customShortcuts = new ArrayList<>();
    public List<Waypoint> waypoints = new ArrayList<>();
    public Waypoint lastDeathPoint = null;
    public List<String> pinnedFriends = new ArrayList<>();
    public List<String> recentServerCmds = new ArrayList<>();

    // Customizable 90-command map synced with b-tver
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

    public static String normalizeInstance(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeType(String raw) {
        if (raw == null) return "render";
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if (t.equals("standard") || t.equals("normal") || t.equals("always-on")
                || t.equals("alwayson") || t.equals("vps") || t.equals("thuong")
                || t.equals("aistudio") || t.equals("ai-studio")) {
            return "standard";
        }
        return "render";
    }

    public static String sanitizeId(String rawId, String fallbackName) {
        String src = (rawId != null && !rawId.isBlank()) ? rawId : (fallbackName == null ? "bot" : fallbackName);
        String slug = src.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-");
        slug = slug.replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "bot" : slug;
    }

    /**
     * Appends "@<instance>" to a shared MOD_API_KEY so one key can route across
     * multiple backends (e.g. @render, @aistudio). Skips appending if already containing '@'.
     */
    public static String appendInstanceSuffix(String key, String instance) {
        if (key == null) return "";
        String k = key.trim();
        if (k.isEmpty()) return "";
        String inst = normalizeInstance(instance);
        if (inst.isEmpty()) return k;
        if (k.contains("@")) return k;
        return k + "@" + inst;
    }

    public boolean isVietnamese() {
        return language == null || !language.toLowerCase(Locale.ROOT).startsWith("en");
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

    public List<BotProfile> getBots() {
        ensureBotDefaults();
        return bots;
    }

    public BotProfile findProfile(String idOrName) {
        if (idOrName == null || idOrName.isBlank()) return null;
        String q = idOrName.trim();
        if (bots != null) {
            for (BotProfile p : bots) {
                if (p != null && p.id != null && p.id.equalsIgnoreCase(q)) return p;
            }
            for (BotProfile p : bots) {
                if (p != null && p.name != null && p.name.equalsIgnoreCase(q)) return p;
            }
        }
        return null;
    }

    public BotProfile getProfile(String idOrName) {
        BotProfile found = findProfile(idOrName);
        if (found != null) return found;
        String fallbackName = (idOrName != null && !idOrName.isBlank()) ? idOrName.trim() : primaryBot;
        if (fallbackName == null || fallbackName.isBlank()) fallbackName = "HuyHoangVN";
        return new BotProfile(fallbackName, fallbackName, "", "render", "", "");
    }

    public BotProfile getActiveProfile() {
        ensureBotDefaults();
        BotProfile p = findProfile(activeBotId);
        if (p != null) return p;
        p = findProfile(primaryBot);
        if (p != null) {
            activeBotId = p.id;
            return p;
        }
        if (!bots.isEmpty()) {
            BotProfile first = bots.get(0);
            activeBotId = first.id;
            primaryBot = first.name;
            return first;
        }
        return getProfile(primaryBot);
    }

    public String getSecondaryBotName() {
        BotProfile active = getActiveProfile();
        if (secondaryBot != null && !secondaryBot.isBlank() && !secondaryBot.equalsIgnoreCase(active.name)) {
            return secondaryBot.trim();
        }
        for (BotProfile p : getBots()) {
            if (p != null && p.enabled && !p.name.equalsIgnoreCase(active.name)) {
                return p.name;
            }
        }
        return "";
    }

    public void setPrimaryDuelBot(String idOrName) {
        if (idOrName == null || idOrName.isBlank()) return;
        BotProfile p = findProfile(idOrName);
        if (p != null) {
            activeBotId = p.id;
            primaryBot = p.name;
            if (secondaryBot != null && secondaryBot.equalsIgnoreCase(p.name)) {
                secondaryBot = "";
            }
            save();
        } else {
            BotProfile created = selectBot(idOrName.trim());
            if (secondaryBot != null && secondaryBot.equalsIgnoreCase(created.name)) {
                secondaryBot = "";
                save();
            }
        }
    }

    public void setSecondaryDuelBot(String name) {
        if (name == null || name.isBlank()) {
            secondaryBot = "";
        } else {
            secondaryBot = name.trim();
        }
        save();
    }

    public String resolveBaseUrl(BotProfile p) {
        if (p != null && p.apiBaseUrl != null && !p.apiBaseUrl.isBlank()) {
            String u = p.apiBaseUrl.trim();
            if (u.startsWith("http://") || u.startsWith("https://")) {
                return u;
            }
        }
        return apiBaseUrl == null ? "" : apiBaseUrl.trim();
    }

    public String resolveEffectiveApiKey(BotProfile p) {
        if (p != null && p.apiKey != null && !p.apiKey.isBlank()) {
            return p.apiKey.trim();
        }
        String shared = apiKey == null ? "" : apiKey.trim();
        if (shared.isEmpty()) return "";
        return appendInstanceSuffix(shared, p != null ? p.instance : "");
    }

    public String resolveKeySourceLabel(BotProfile p) {
        if (p != null && p.apiKey != null && !p.apiKey.isBlank()) {
            return "botKeys." + p.id;
        }
        String shared = apiKey == null ? "" : apiKey.trim();
        if (shared.isEmpty()) return "missing";
        if (p != null && p.hasInstance()) {
            return shared.contains("@") ? "shared (có @)" : ("shared+@" + normalizeInstance(p.instance));
        }
        return "shared";
    }

    public String formatBotBadge(BotProfile p) {
        if (p == null) return primaryBot;
        return p.displayLabel();
    }

    public BotProfile selectBot(String idOrName) {
        ensureBotDefaults();
        BotProfile p = findProfile(idOrName);
        if (p == null && idOrName != null && !idOrName.isBlank()) {
            p = addOrUpdateBot(null, idOrName.trim(), "", "", "render", "", null, null);
        }
        if (p != null) {
            activeBotId = p.id;
            primaryBot = p.name;
            broadcastToSquad = false;
            save();
        }
        return getActiveProfile();
    }

    public BotProfile cycleTargetBot(int delta) {
        ensureBotDefaults();
        if (bots.isEmpty()) return getActiveProfile();
        BotProfile cur = getActiveProfile();
        int idx = 0;
        for (int i = 0; i < bots.size(); i++) {
            if (bots.get(i).id.equalsIgnoreCase(cur.id)) {
                idx = i;
                break;
            }
        }
        int next = ((idx + delta) % bots.size() + bots.size()) % bots.size();
        return selectBot(bots.get(next).id);
    }

    public BotProfile addOrUpdateBot(String existingId, String name, String instance, String url,
                                     String type, String version, Boolean randomUser, String customKey) {
        ensureBotDefaults();
        String cleanName = (name == null ? "" : name.trim());
        if (cleanName.isEmpty()) return null;

        BotProfile target = (existingId != null && !existingId.isBlank()) ? findProfile(existingId) : null;
        if (target == null) {
            target = findProfile(cleanName);
        }
        boolean created = (target == null);
        if (created) {
            String baseId = sanitizeId(existingId, cleanName);
            String uniqueId = baseId;
            int n = 2;
            while (findProfile(uniqueId) != null) {
                uniqueId = baseId + "-" + n++;
            }
            target = new BotProfile(uniqueId, cleanName, instance, type, url, version);
            bots.add(target);
        } else {
            String oldName = target.name;
            target.name = cleanName;
            target.instance = normalizeInstance(instance);
            target.type = normalizeType(type);
            target.apiBaseUrl = url == null ? "" : url.trim();
            target.version = version == null ? "" : version.trim();
            if (oldName != null && !oldName.isBlank() && !oldName.equalsIgnoreCase(cleanName)) {
                for (int i = 0; i < botSquad.size(); i++) {
                    if (botSquad.get(i).equalsIgnoreCase(oldName)) {
                        botSquad.set(i, cleanName);
                    }
                }
                if (secondaryBot != null && secondaryBot.equalsIgnoreCase(oldName)) {
                    secondaryBot = cleanName;
                }
            }
        }
        target.randomUsername = randomUser;
        if (customKey != null) {
            target.apiKey = customKey.trim();
            saveSecrets();
        }
        if (created || target.id.equalsIgnoreCase(activeBotId)) {
            activeBotId = target.id;
            primaryBot = target.name;
        }
        save();
        return target;
    }

    public boolean removeBot(String idOrName) {
        ensureBotDefaults();
        BotProfile target = findProfile(idOrName);
        if (target == null) return false;
        bots.remove(target);
        botSquad.removeIf(s -> s.equalsIgnoreCase(target.name) || s.equalsIgnoreCase(target.id));
        if (secondaryBot != null && (secondaryBot.equalsIgnoreCase(target.name) || secondaryBot.equalsIgnoreCase(target.id))) {
            secondaryBot = "";
        }
        if (target.id.equalsIgnoreCase(activeBotId)) {
            if (!bots.isEmpty()) {
                activeBotId = bots.get(0).id;
                primaryBot = bots.get(0).name;
            } else {
                activeBotId = "";
                primaryBot = "";
            }
        }
        save();
        saveSecrets();
        return true;
    }

    public int discoverBots(List<String> names, BotProfile sourceNode) {
        if (names == null || names.isEmpty()) return 0;
        ensureBotDefaults();
        int added = 0;
        for (String raw : names) {
            if (raw == null || raw.isBlank()) continue;
            String bn = raw.trim();
            if (findProfile(bn) != null) continue;
            BotProfile p = new BotProfile(
                    bn, bn,
                    sourceNode != null ? sourceNode.instance : "",
                    sourceNode != null ? sourceNode.type : "render",
                    sourceNode != null ? sourceNode.apiBaseUrl : "",
                    sourceNode != null ? sourceNode.version : ""
            );
            String uniqueId = p.id;
            int n = 2;
            while (findProfile(uniqueId) != null) {
                uniqueId = p.id + "-" + n++;
            }
            p.id = uniqueId;
            bots.add(p);
            added++;
        }
        if (added > 0) save();
        return added;
    }

    public List<String> allBotNames() {
        ensureBotDefaults();
        List<String> list = new ArrayList<>();
        for (BotProfile p : bots) {
            if (p != null && p.name != null && !p.name.isBlank() && !containsIgnoreCase(list, p.name)) {
                list.add(p.name.trim());
            }
        }
        return list;
    }

    public List<String> activeTargets() {
        List<String> list = new ArrayList<>();
        if (broadcastToSquad) {
            if (!botSquad.isEmpty()) {
                for (String b : botSquad) {
                    if (b != null && !b.isBlank() && !containsIgnoreCase(list, b)) {
                        list.add(b.trim());
                    }
                }
            }
            if (list.isEmpty()) {
                list.addAll(allBotNames());
            }
        }
        if (list.isEmpty()) {
            BotProfile active = getActiveProfile();
            if (active != null && active.name != null && !active.name.isBlank()) {
                list.add(active.name.trim());
            } else if (primaryBot != null && !primaryBot.isBlank()) {
                list.add(primaryBot.trim());
            }
        }
        return list;
    }

    public boolean isMultiTargetActive() {
        return broadcastToSquad && activeTargets().size() > 1;
    }

    public String broadcastScopeLabel(boolean narrow, boolean vi) {
        if (!broadcastToSquad) {
            return narrow ? "1 Bot" : (vi ? "Đa Bot: OFF" : "All Bots: OFF");
        }
        int n = activeTargets().size();
        if (narrow) {
            return "Đa:" + n;
        }
        return vi ? ("Đa Bot: ON (" + n + ")") : ("All Bots: ON (" + n + ")");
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

    public boolean isKnownBotName(String name) {
        if (name == null || name.isBlank()) return false;
        String n = name.trim();
        if (findProfile(n) != null) return true;
        if (primaryBot != null && primaryBot.equalsIgnoreCase(n)) return true;
        if (secondaryBot != null && secondaryBot.equalsIgnoreCase(n)) return true;
        return containsIgnoreCase(botSquad, n);
    }

    public void ensureBotDefaults() {
        if (bots == null) {
            bots = new ArrayList<>();
        }
        if (botSquad == null) {
            botSquad = new ArrayList<>();
        }
        if (bots.isEmpty()) {
            String p1 = (primaryBot == null || primaryBot.isBlank()) ? "HuyHoangVN" : primaryBot.trim();
            bots.add(new BotProfile("render-1", p1, "render", "render", "", "1.20.4"));
            String p2 = (secondaryBot != null && !secondaryBot.isBlank()) ? secondaryBot.trim() : "MinhKhoiVN";
            if (!p2.equalsIgnoreCase(p1)) {
                bots.add(new BotProfile("host-2", p2, "aistudio", "standard", "", "1.21.4"));
            }
            for (String sq : botSquad) {
                if (sq != null && !sq.isBlank() && findProfile(sq) == null) {
                    bots.add(new BotProfile(sq, sq, "", "render", "", ""));
                }
            }
        } else {
            // Ensure every loaded profile has a non-empty unique id and normalized fields
            for (BotProfile p : bots) {
                if (p == null) continue;
                p.id = sanitizeId(p.id, p.name);
                p.name = (p.name == null || p.name.isBlank()) ? p.id : p.name.trim();
                p.instance = normalizeInstance(p.instance);
                p.type = normalizeType(p.type);
                if (p.apiBaseUrl == null) p.apiBaseUrl = "";
                if (p.apiKey == null) p.apiKey = "";
                if (p.version == null) p.version = "";
            }
        }
        if (primaryBot == null || primaryBot.isBlank()) {
            primaryBot = bots.get(0).name;
        }
        if (secondaryBot == null) {
            secondaryBot = "";
        }
        BotProfile active = findProfile(activeBotId);
        if (active == null) active = findProfile(primaryBot);
        if (active == null) active = bots.get(0);
        activeBotId = active.id;
        primaryBot = active.name;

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
        if (hudOpacity < 0.40f || hudOpacity > 1.0f || Float.isNaN(hudOpacity)) hudOpacity = 0.90f;

        if (customShortcuts == null) customShortcuts = new ArrayList<>();
        if (customShortcuts.isEmpty()) {
            for (String[] pair : com.touchsmp.client.data.ServerShortcuts.DEFAULT_CONFIRMED) {
                customShortcuts.add(new CustomShortcut(pair[0], pair[1]));
            }
        }
        if (waypoints == null) waypoints = new ArrayList<>();
        if (pinnedFriends == null) pinnedFriends = new ArrayList<>();
        if (pinnedFriends.isEmpty()) {
            pinnedFriends.add("Muitenvn");
            pinnedFriends.add(".Ngocmuiten");
        }
        if (recentServerCmds == null) recentServerCmds = new ArrayList<>();
    }

    public boolean hasRecentDeathPoint() {
        return lastDeathPoint != null && (System.currentTimeMillis() - lastDeathPoint.createdAtMs) <= 300_000L;
    }

    public void addRecentServerCmd(String cmd) {
        if (cmd == null) return;
        String clean = cmd.trim();
        if (clean.startsWith("/")) clean = clean.substring(1).trim();
        if (clean.isEmpty() || clean.length() > 80) return;
        if (recentServerCmds == null) recentServerCmds = new ArrayList<>();
        String finalClean = clean;
        recentServerCmds.removeIf(s -> s.equalsIgnoreCase(finalClean));
        recentServerCmds.add(0, finalClean);
        while (recentServerCmds.size() > 6) {
            recentServerCmds.remove(recentServerCmds.size() - 1);
        }
    }

    public boolean isPinnedFriend(String name) {
        if (name == null || name.isBlank() || pinnedFriends == null) return false;
        return containsIgnoreCase(pinnedFriends, name.trim());
    }

    public void togglePinnedFriend(String name) {
        if (name == null || name.isBlank()) return;
        if (pinnedFriends == null) pinnedFriends = new ArrayList<>();
        String clean = name.trim();
        for (int i = 0; i < pinnedFriends.size(); i++) {
            if (pinnedFriends.get(i).equalsIgnoreCase(clean)) {
                pinnedFriends.remove(i);
                save();
                return;
            }
        }
        pinnedFriends.add(clean);
        save();
    }

    public void addOrUpdateWaypoint(String name, String dim, double x, double y, double z) {
        if (waypoints == null) waypoints = new ArrayList<>();
        String cleanName = (name == null || name.isBlank()) ? ("Mốc " + (waypoints.size() + 1)) : name.trim();
        long now = System.currentTimeMillis();
        for (Waypoint wp : waypoints) {
            if (wp.name.equalsIgnoreCase(cleanName)) {
                wp.dimension = dim;
                wp.x = x;
                wp.y = y;
                wp.z = z;
                wp.createdAtMs = now;
                save();
                return;
            }
        }
        waypoints.add(0, new Waypoint(cleanName, dim, x, y, z, now));
        save();
    }

    public void removeWaypoint(String name) {
        if (waypoints == null || name == null) return;
        waypoints.removeIf(wp -> wp.name.equalsIgnoreCase(name.trim()));
        save();
    }

    public void addOrUpdateShortcut(String label, String command) {
        if (customShortcuts == null) customShortcuts = new ArrayList<>();
        String cleanCmd = command == null ? "" : command.trim();
        if (cleanCmd.startsWith("/")) cleanCmd = cleanCmd.substring(1).trim();
        if (cleanCmd.isEmpty()) return;
        String cleanLbl = (label == null || label.isBlank()) ? ("/" + cleanCmd) : label.trim();
        for (CustomShortcut sc : customShortcuts) {
            if (sc.label.equalsIgnoreCase(cleanLbl)) {
                sc.command = cleanCmd;
                save();
                return;
            }
        }
        customShortcuts.add(new CustomShortcut(cleanLbl, cleanCmd));
        save();
    }

    public void removeShortcut(String label) {
        if (customShortcuts == null || label == null) return;
        customShortcuts.removeIf(sc -> sc.label.equalsIgnoreCase(label.trim()));
        save();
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
        INSTANCE.ensureBotDefaults();
        Path sec = secretsFile();
        if (Files.exists(sec)) {
            try {
                String raw = Files.readString(sec, StandardCharsets.UTF_8);
                JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                if (obj.has("apiKey") && obj.get("apiKey").isJsonPrimitive()) {
                    INSTANCE.apiKey = obj.get("apiKey").getAsString().trim();
                }
                if (obj.has("botKeys") && obj.get("botKeys").isJsonObject()) {
                    JsonObject bk = obj.getAsJsonObject("botKeys");
                    for (String k : bk.keySet()) {
                        if (bk.get(k).isJsonPrimitive()) {
                            BotProfile bp = INSTANCE.findProfile(k);
                            if (bp != null) {
                                bp.apiKey = bk.get(k).getAsString().trim();
                            }
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to read {}: {}", sec, e.getMessage());
            }
        }
        INSTANCE.ensureBotDefaults();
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
            obj.addProperty("_note", "Keep this file private. Leave botKeys.<id> empty to share apiKey with auto @<instance> suffix.");
            obj.addProperty("apiKey", INSTANCE.apiKey == null ? "" : INSTANCE.apiKey.trim());
            JsonObject bk = new JsonObject();
            for (BotProfile p : INSTANCE.getBots()) {
                bk.addProperty(p.id, p.apiKey == null ? "" : p.apiKey.trim());
            }
            obj.add("botKeys", bk);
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
        randomUsername = bool(obj, "randomUsername", randomUsername);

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

        activeBotId = str(obj, "activeBotId", activeBotId);
        primaryBot = str(obj, "primaryBot", primaryBot);
        secondaryBot = str(obj, "secondaryBot", secondaryBot);

        if (obj.has("bots") && obj.get("bots").isJsonArray()) {
            List<BotProfile> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("bots")) {
                if (!el.isJsonObject()) continue;
                JsonObject bo = el.getAsJsonObject();
                String bName = str(bo, "name", "");
                String bId = str(bo, "id", bName);
                if (bName.isBlank() && bId.isBlank()) continue;
                BotProfile bp = new BotProfile(
                        bId,
                        bName.isBlank() ? bId : bName,
                        str(bo, "instance", ""),
                        str(bo, "type", "render"),
                        str(bo, "apiBaseUrl", ""),
                        str(bo, "version", "")
                );
                if (bo.has("randomUsername") && bo.get("randomUsername").isJsonPrimitive()) {
                    bp.randomUsername = bo.get("randomUsername").getAsBoolean();
                }
                bp.enabled = bool(bo, "enabled", true);
                loaded.add(bp);
            }
            if (!loaded.isEmpty()) {
                bots = loaded;
            }
        }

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
        touchLargeMode = bool(obj, "touchLargeMode", touchLargeMode);
        hudMode = num(obj, "hudMode", hudMode);
        hudCorner = num(obj, "hudCorner", hudCorner);
        if (obj.has("hudOpacity") && obj.get("hudOpacity").isJsonPrimitive()) {
            hudOpacity = obj.get("hudOpacity").getAsFloat();
        }
        showSecondaryHud = bool(obj, "showSecondaryHud", showSecondaryHud);
        showQuickOpenButtons = bool(obj, "showQuickOpenButtons", showQuickOpenButtons);

        showPlayerMiniHud = bool(obj, "showPlayerMiniHud", showPlayerMiniHud);
        miniHudCoords = bool(obj, "miniHudCoords", miniHudCoords);
        miniHudPerf = bool(obj, "miniHudPerf", miniHudPerf);
        miniHudSupplies = bool(obj, "miniHudSupplies", miniHudSupplies);
        miniHudDurability = bool(obj, "miniHudDurability", miniHudDurability);

        if (obj.has("customShortcuts") && obj.get("customShortcuts").isJsonArray()) {
            List<CustomShortcut> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("customShortcuts")) {
                if (!el.isJsonObject()) continue;
                JsonObject so = el.getAsJsonObject();
                String cmd = str(so, "command", "");
                String lbl = str(so, "label", "");
                if (!cmd.isBlank()) loaded.add(new CustomShortcut(lbl, cmd));
            }
            if (!loaded.isEmpty()) customShortcuts = loaded;
        }
        if (obj.has("waypoints") && obj.get("waypoints").isJsonArray()) {
            List<Waypoint> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("waypoints")) {
                if (!el.isJsonObject()) continue;
                JsonObject wo = el.getAsJsonObject();
                loaded.add(new Waypoint(
                        str(wo, "name", "Mốc"),
                        str(wo, "dimension", "overworld"),
                        wo.has("x") && wo.get("x").isJsonPrimitive() ? wo.get("x").getAsDouble() : 0,
                        wo.has("y") && wo.get("y").isJsonPrimitive() ? wo.get("y").getAsDouble() : 64,
                        wo.has("z") && wo.get("z").isJsonPrimitive() ? wo.get("z").getAsDouble() : 0,
                        wo.has("createdAtMs") && wo.get("createdAtMs").isJsonPrimitive() ? wo.get("createdAtMs").getAsLong() : 0L
                ));
            }
            waypoints = loaded;
        }
        if (obj.has("lastDeathPoint") && obj.get("lastDeathPoint").isJsonObject()) {
            JsonObject dpo = obj.getAsJsonObject("lastDeathPoint");
            lastDeathPoint = new Waypoint(
                    str(dpo, "name", "Điểm chết cuối"),
                    str(dpo, "dimension", "overworld"),
                    dpo.has("x") && dpo.get("x").isJsonPrimitive() ? dpo.get("x").getAsDouble() : 0,
                    dpo.has("y") && dpo.get("y").isJsonPrimitive() ? dpo.get("y").getAsDouble() : 64,
                    dpo.has("z") && dpo.get("z").isJsonPrimitive() ? dpo.get("z").getAsDouble() : 0,
                    dpo.has("createdAtMs") && dpo.get("createdAtMs").isJsonPrimitive() ? dpo.get("createdAtMs").getAsLong() : 0L
            );
        }
        if (obj.has("pinnedFriends") && obj.get("pinnedFriends").isJsonArray()) {
            List<String> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("pinnedFriends")) {
                if (el.isJsonPrimitive()) {
                    String s = el.getAsString().trim();
                    if (!s.isEmpty() && !containsIgnoreCase(loaded, s)) loaded.add(s);
                }
            }
            pinnedFriends = loaded;
        }
        if (obj.has("recentServerCmds") && obj.get("recentServerCmds").isJsonArray()) {
            List<String> loaded = new ArrayList<>();
            for (JsonElement el : obj.getAsJsonArray("recentServerCmds")) {
                if (el.isJsonPrimitive()) {
                    String s = el.getAsString().trim();
                    if (!s.isEmpty() && !containsIgnoreCase(loaded, s)) loaded.add(s);
                }
            }
            recentServerCmds = loaded;
        }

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
