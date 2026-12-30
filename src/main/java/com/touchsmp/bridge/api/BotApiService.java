package com.touchsmp.bridge.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Multi-Backend asynchronous HTTP client for Backend Bot API v2/v2.1 (b-tver).
 * Supports running multiple bots in parallel across separate hosts/RAM:
 *   - type "render": sends /api/mod/ping wake-up, longer cold-start timeouts (~55s) and retries.
 *   - type "standard": always-on host (VPS/Railway/Koyeb/Termux), fast timeouts (~12s), skips slow ping.
 * Each node keeps its own ApiState, latency, poll lock, URL, API key, and bot name.
 */
public class BotApiService {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;

    private volatile HttpClient httpClient;
    private final Map<String, ApiState> nodeStates = new ConcurrentHashMap<>();
    private final Map<String, Integer> nodeLatencies = new ConcurrentHashMap<>();
    private final Map<String, AtomicBoolean> nodePollLocks = new ConcurrentHashMap<>();
    private final Map<String, BotStateSnapshot> stateCache = new ConcurrentHashMap<>();
    private final Map<String, List<String>> backendCommandsCache = new ConcurrentHashMap<>();

    public BotApiService(JavaPlugin plugin, PluginConfig config, LangManager lang, AccessGuard guard) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        rebuildHttpClient();
    }

    public void rebuildHttpClient() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(config.getConnectTimeoutSec()))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    private String nodeKey(BotNode node) {
        return (node == null ? "default" : node.getId().toLowerCase(Locale.ROOT));
    }

    public ApiState getNodeState(BotNode node) {
        return nodeStates.getOrDefault(nodeKey(node), ApiState.UNKNOWN);
    }

    private void setNodeState(BotNode node, ApiState state) {
        nodeStates.put(nodeKey(node), state);
    }

    public int getNodeLatencyMs(BotNode node) {
        return nodeLatencies.getOrDefault(nodeKey(node), -1);
    }

    private void setNodeLatencyMs(BotNode node, int ms) {
        nodeLatencies.put(nodeKey(node), ms);
    }

    public ApiState getApiState() {
        return getNodeState(config.getActiveNode());
    }

    public int getLastLatencyMs() {
        return getNodeLatencyMs(config.getActiveNode());
    }

    public BotStateSnapshot getCachedState() {
        return getStateFor(config.getActiveBotConfigName());
    }

    public BotStateSnapshot getStateFor(String botName) {
        String key = (botName == null || botName.trim().isEmpty())
                ? "default"
                : botName.trim().toLowerCase(Locale.ROOT);
        return stateCache.computeIfAbsent(key, k -> new BotStateSnapshot(config.getPvpSkills()));
    }

    private int cmdTimeoutSec(BotNode node) {
        return (node != null && node.isStandard()) ? config.getStandardTimeoutSec() : config.getTimeoutSec();
    }

    private int stateTimeoutSec(BotNode node) {
        return (node != null && node.isStandard()) ? config.getStandardStateTimeoutSec() : config.getStateTimeoutSec();
    }

    private int wakeupTimeoutSec(BotNode node) {
        return (node != null && node.isStandard()) ? config.getStandardTimeoutSec() : config.getWakeupTimeoutSec();
    }

    private URI resolveEndpoint(BotNode node, String key, String fallbackPath, String botQueryName) {
        String path = config.getEndpoint(key, fallbackPath);
        String raw = (node != null && node.hasValidUrl()) ? node.getUrl() : config.getApiUrl();
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) return null;
        try {
            int idx = raw.indexOf("/api/");
            String base = (idx > 8) ? raw.substring(0, idx) : raw;
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            if (!path.startsWith("/")) path = "/" + path;
            String full = base + path;
            if (config.isMultiBotParamEnabled() && botQueryName != null && !botQueryName.trim().isEmpty()) {
                String sep = full.contains("?") ? "&" : "?";
                full += sep + "bot=" + URLEncoder.encode(botQueryName.trim(), StandardCharsets.UTF_8);
            }
            return URI.create(full);
        } catch (Exception e) {
            return null;
        }
    }

    private void applyInstanceHeader(HttpRequest.Builder b, BotNode node) {
        if (node != null && node.hasInstance()) {
            b.header("X-Bot-Instance", node.getInstance());
        }
    }

    private void applyAuth(HttpRequest.Builder b, BotNode node) {
        String key = config.getNodeApiKey(node);
        b.header("Accept", "application/json");
        applyInstanceHeader(b, node);
        if (!key.isEmpty()) {
            b.header("Authorization", "Bearer " + key);
            b.header("X-Mod-Key", key);
        }
    }

    private String sanitizeMineflayerName(Player p) {
        if (p == null) return "";
        String n = p.getName();
        if (n.startsWith(".")) n = n.substring(1);
        return n.matches("^[A-Za-z0-9_]{3,16}$") ? n : "";
    }

    private boolean isInstanceMismatch(String body) {
        if (body == null || body.isBlank()) return false;
        String lower = body.toLowerCase(Locale.ROOT);
        return lower.contains("instance")
                || lower.contains("luồng")
                || lower.contains("luong")
                || lower.contains("wrong stream")
                || lower.contains("mismatch")
                || lower.contains("x-bot-instance")
                || lower.contains("not match")
                || lower.contains("không khớp");
    }

    private String formatErrorReason(String body) {
        String e = field(body, "error");
        if (e != null && !e.isEmpty()) return e;
        String m = field(body, "message");
        if (m != null && !m.isEmpty()) return m;
        if (body == null || body.isBlank()) return "HTTP 409 conflict";
        String clip = body.trim().replaceAll("\\s+", " ");
        return clip.length() > 140 ? clip.substring(0, 140) + "..." : clip;
    }

    private void logInstanceMismatch(BotNode node, String context, String body) {
        String inst = (node != null && node.hasInstance()) ? node.getInstance() : "(none)";
        String id = node != null ? node.getId() : "default";
        String badge = node != null ? node.getTypeBadge() : "";
        plugin.getLogger().warning("[" + context + "][" + id + " " + badge + "] HTTP 409 sai luồng (instance="
                + inst + "): " + formatErrorReason(body) + " -> Dừng retry! Kiểm tra nodes." + id + ".instance và secrets.yml.");
    }

    private void addExcludeUnique(JsonArray arr, java.util.Set<String> seen, String raw) {
        if (raw == null) return;
        String n = raw.trim();
        if (n.isEmpty()) return;
        String clean = n.startsWith(".") ? n.substring(1) : n;
        if (clean.matches("^[A-Za-z0-9_]{3,16}$") && seen.add(clean.toLowerCase(Locale.ROOT))) {
            arr.add(clean);
        }
    }

    /**
     * Collects online Paper player names and active/configured usernames of OTHER bot nodes
     * so backends with random_username: true never collide with an existing player or bot.
     */
    private JsonArray buildExcludeUsernames(BotNode currentNode) {
        JsonArray arr = new JsonArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            addExcludeUnique(arr, seen, p.getName());
        }
        String currentId = currentNode != null ? currentNode.getId() : "";
        for (BotNode other : config.getEnabledNodes()) {
            if (!other.getId().equalsIgnoreCase(currentId)) {
                addExcludeUnique(arr, seen, other.getBotName());
                BotStateSnapshot otherSnap = stateCache.get(other.getBotName().trim().toLowerCase(Locale.ROOT));
                if (otherSnap != null && otherSnap.username != null && !otherSnap.username.isBlank()) {
                    addExcludeUnique(arr, seen, otherSnap.username);
                }
            }
        }
        for (BotStateSnapshot snap : stateCache.values()) {
            if (snap == null) continue;
            boolean active = snap.alive
                    || "running".equalsIgnoreCase(snap.runtimeStatus)
                    || "initializing".equalsIgnoreCase(snap.runtimeStatus);
            if (!active) continue;
            if (currentNode != null && snap.username != null
                    && snap.username.equalsIgnoreCase(currentNode.getBotName())
                    && !Boolean.TRUE.equals(currentNode.getRandomUsernameOverride())) {
                continue;
            }
            addExcludeUnique(arr, seen, snap.username);
            for (String b : snap.activeBots) {
                addExcludeUnique(arr, seen, b);
            }
        }
        return arr;
    }

    private void attachSenderFields(JsonObject body, Player p, BotNode node) {
        if (p == null) return;
        String senderVal = sanitizeMineflayerName(p);
        if (!senderVal.isEmpty()) {
            body.addProperty("sender", senderVal);
        }
        if (config.isSendExtendedMetadata()) {
            String rawName = p.getName();
            body.addProperty("sender_raw", rawName);
            body.addProperty("is_bedrock", guard.isBedrockPlayer(p) || rawName.startsWith("."));
        }
        if (config.isMultiBotParamEnabled()) {
            String targetName = node != null ? node.getBotName() : config.getActiveBotConfigName();
            body.addProperty("botName", targetName);
            body.addProperty("bot_name", targetName);
        }
    }

    private JsonObject buildSessionConfig(BotNode node) {
        String botUser = (node != null && !node.getBotName().isBlank())
                ? node.getBotName()
                : config.getSessionString("custom-username", "HuyHoangVN");
        boolean random = (node != null && node.getRandomUsernameOverride() != null)
                ? node.getRandomUsernameOverride()
                : config.getSessionBoolean("random-username", true);
        String ver = (node != null && !node.getVersion().isBlank())
                ? node.getVersion()
                : config.getSessionString("version", "1.20.4");

        JsonObject cfg = new JsonObject();
        cfg.addProperty("host", config.getSessionString("host", "crossplayvn.seedloaf.gg"));
        cfg.addProperty("port", config.getSessionString("port", "59167"));
        cfg.addProperty("version", ver);
        cfg.addProperty("play_minutes", config.getSessionString("play-minutes", "720"));
        cfg.addProperty("random_username", random);
        cfg.addProperty("custom_username", botUser);
        cfg.add("exclude_usernames", buildExcludeUsernames(node));
        cfg.addProperty("enable_attack", config.getSessionBoolean("enable-attack", true));
        cfg.addProperty("min_attack_sec", config.getSessionString("min-attack-sec", "0.2"));
        cfg.addProperty("max_attack_sec", config.getSessionString("max-attack-sec", "60"));
        cfg.addProperty("enable_wander", config.getSessionBoolean("enable-wander", true));
        cfg.addProperty("enable_respawn", config.getSessionBoolean("enable-respawn", true));
        cfg.addProperty("enable_mob_combat", config.getSessionBoolean("enable-mob-combat", true));
        cfg.addProperty("enable_chat_commands", config.getSessionBoolean("enable-chat-commands", true));
        cfg.addProperty("command_owners", config.getSessionString("command-owners", "Muitenvn,Ngocmuiten"));
        cfg.addProperty("enable_spawn_chest", config.getSessionBoolean("enable-spawn-chest", true));
        if (config.isMultiBotParamEnabled()) {
            cfg.addProperty("botName", botUser);
            cfg.addProperty("bot_name", botUser);
        }
        if (node != null && node.hasInstance()) {
            cfg.addProperty("instance", node.getInstance());
        }
        return cfg;
    }

    /** Ultra-light ping (GET /api/mod/ping) to wake Render Free before handshake. */
    public void wakePing(Consumer<Boolean> done) {
        wakePing(config.getActiveNode(), done);
    }

    public void wakePing(BotNode node, Consumer<Boolean> done) {
        URI uri = resolveEndpoint(node, "ping", "/api/mod/ping", null);
        if (uri == null) {
            if (done != null) sync(() -> done.accept(false));
            return;
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(wakeupTimeoutSec(node)))
                .GET();
        applyAuth(req, node);
        setNodeState(node, ApiState.WAKING);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err == null && resp.statusCode() == 409) {
                        setNodeState(node, ApiState.INSTANCE_MISMATCH);
                        logInstanceMismatch(node, "WakePing", resp.body());
                        if (done != null) done.accept(false);
                        return;
                    }
                    boolean ok = err == null && resp.statusCode() >= 200 && resp.statusCode() < 300;
                    if (ok) {
                        parseBody(resp.body(), node.getBotName());
                        setNodeState(node, ApiState.ONLINE);
                    }
                    if (done != null) done.accept(ok);
                }));
    }

    /** Starts every enabled node with auto-start=true independently and in parallel. */
    public void autoStartAllNodes(int globalMaxRetries, int globalRetryIntervalSec) {
        if (!plugin.isEnabled()) return;
        List<BotNode> nodes = config.getEnabledNodes();
        if (nodes.isEmpty()) {
            plugin.getLogger().warning("[AutoStart] No enabled backend nodes configured.");
            return;
        }
        for (BotNode node : nodes) {
            if (!node.isAutoStart()) {
                plugin.getLogger().info("[AutoStart][" + node.getId() + " " + node.getTypeBadge() + "] auto-start disabled, skipping.");
                continue;
            }
            if (!node.hasValidUrl()) {
                plugin.getLogger().warning("[AutoStart][" + node.getId() + " " + node.getTypeBadge() + "] URL is not configured (" + node.getUrl() + "), skipping.");
                setNodeState(node, ApiState.UNREACHABLE);
                continue;
            }
            int retries = node.isRender() ? Math.max(1, globalMaxRetries) : Math.min(2, Math.max(1, globalMaxRetries));
            int interval = node.isRender() ? Math.max(10, globalRetryIntervalSec) : 5;
            if (node.isRender()) {
                wakePing(node, ok -> {
                    if (getNodeState(node) == ApiState.INSTANCE_MISMATCH) return;
                    autoStartNodeSequence(node, 1, retries, interval);
                });
            } else {
                autoStartNodeSequence(node, 1, retries, interval);
            }
        }
    }

    /** Legacy single-node wrapper retained for compatibility. */
    public void autoStartBotSequence(int attempt, int maxRetries, int retryIntervalSec) {
        autoStartNodeSequence(config.getActiveNode(), attempt, maxRetries, retryIntervalSec);
    }

    private void autoStartNodeSequence(BotNode node, int attempt, int maxRetries, int retryIntervalSec) {
        if (!plugin.isEnabled()) return;
        String tag = "[AutoStart][" + node.getId() + " " + node.getTypeBadge() + "]";
        if (!config.hasNodeApiKey(node)) {
            setNodeState(node, ApiState.AUTH_FAILED);
            plugin.getLogger().warning(tag + " API key missing! Configure secrets.yml -> mod-api-key or node-keys." + node.getId());
            return;
        }
        URI handshakeUri = resolveEndpoint(node, "handshake", "/api/mod/handshake", null);
        if (handshakeUri == null) {
            setNodeState(node, ApiState.UNREACHABLE);
            plugin.getLogger().warning(tag + " Invalid URL: " + node.getUrl());
            return;
        }

        setNodeState(node, ApiState.WAKING);
        plugin.getLogger().info(tag + " Attempt " + attempt + "/" + maxRetries + ": Connecting to " + node.getHostOnly() + " (" + node.getBotName() + ")...");

        JsonObject body = new JsonObject();
        body.addProperty("modName", "TouchSMP-Bridge-AutoStart");
        body.addProperty("modVersion", plugin.getDescription().getVersion());
        if (node.hasInstance()) {
            body.addProperty("instance", node.getInstance());
        }

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(handshakeUri)
                .timeout(Duration.ofSeconds(wakeupTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        long t0 = System.currentTimeMillis();
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (!plugin.isEnabled()) return;
                    if (err != null || resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        int code = (resp != null) ? resp.statusCode() : -1;
                        if (code == 401 || code == 403) {
                            setNodeState(node, ApiState.AUTH_FAILED);
                            plugin.getLogger().severe(tag + " Invalid API key (HTTP " + code + ")! Stopping retries.");
                            return;
                        }
                        if (code == 409) {
                            setNodeState(node, ApiState.INSTANCE_MISMATCH);
                            logInstanceMismatch(node, "AutoStart", resp.body());
                            return;
                        }
                        if (attempt < maxRetries) {
                            setNodeState(node, ApiState.WAKING);
                            plugin.getLogger().warning(tag + (node.isRender() ? " Render may be waking up" : " Node unreachable")
                                    + " (HTTP " + code + "). Retrying in " + retryIntervalSec + "s...");
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> autoStartNodeSequence(node, attempt + 1, maxRetries, retryIntervalSec),
                                    retryIntervalSec * 20L);
                        } else {
                            setNodeState(node, ApiState.UNREACHABLE);
                            plugin.getLogger().warning(tag + " Max retries reached.");
                        }
                        return;
                    }
                    setNodeLatencyMs(node, (int) Math.max(1L, System.currentTimeMillis() - t0));
                    setNodeState(node, ApiState.ONLINE);
                    BotStateSnapshot snap = parseBody(resp.body(), node.getBotName());
                    if ("running".equalsIgnoreCase(snap.runtimeStatus)
                            || "initializing".equalsIgnoreCase(snap.runtimeStatus)) {
                        plugin.getLogger().info(tag + " Bot " + node.getBotName() + " is already active (" + snap.runtimeStatus + ").");
                        return;
                    }
                    startNodeBot(node, attempt, maxRetries, retryIntervalSec);
                }));
    }

    private void startNodeBot(BotNode node, int attempt, int maxRetries, int retryIntervalSec) {
        if (!plugin.isEnabled()) return;
        String tag = "[AutoStart][" + node.getId() + " " + node.getTypeBadge() + "]";
        URI uri = resolveEndpoint(node, "start", "/api/mod/bot/start", null);
        if (uri == null) return;

        JsonObject cfg = buildSessionConfig(node);
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(wakeupTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(cfg.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        boolean rand = cfg.get("random_username").getAsBoolean();
        plugin.getLogger().info(tag + " Sending START BOT ("
                + (rand ? "random/fallback=" : "") + cfg.get("custom_username").getAsString()
                + " v" + cfg.get("version").getAsString()
                + ", exclude=" + cfg.getAsJsonArray("exclude_usernames").size() + ")...");
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (!plugin.isEnabled()) return;
                    if (err == null && resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        setNodeState(node, ApiState.ONLINE);
                        BotStateSnapshot snap = parseBody(resp.body(), node.getBotName());
                        snap.runtimeStatus = "initializing";
                        plugin.getLogger().info(tag + " Bot start command sent successfully!");
                    } else {
                        int code = (resp != null) ? resp.statusCode() : -1;
                        String detail = (resp != null) ? errSuffix(resp.body()) : "";
                        if (code == 401 || code == 403) {
                            setNodeState(node, ApiState.AUTH_FAILED);
                            plugin.getLogger().warning(tag + " Start failed (HTTP " + code + detail + "). Stopping retries.");
                            return;
                        }
                        if (code == 409) {
                            if (isInstanceMismatch(resp.body())) {
                                setNodeState(node, ApiState.INSTANCE_MISMATCH);
                                logInstanceMismatch(node, "AutoStart", resp.body());
                            } else {
                                setNodeState(node, ApiState.ONLINE);
                                plugin.getLogger().warning(tag + " Start returned HTTP 409 (" + formatErrorReason(resp.body()) + "). Stopping retries.");
                            }
                            return;
                        }
                        plugin.getLogger().warning(tag + " Start failed (HTTP " + code + detail + ").");
                        if (attempt < maxRetries && code != 400) {
                            setNodeState(node, ApiState.WAKING);
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> autoStartNodeSequence(node, attempt + 1, maxRetries, retryIntervalSec),
                                    retryIntervalSec * 20L);
                        }
                    }
                }));
    }

    /** Stops all enabled nodes with auto-stop=true concurrently within shutdown-timeout-seconds. */
    public void stopBotSyncOnShutdown() {
        stopAllNodesSyncOnShutdown();
    }

    public void stopAllNodesSyncOnShutdown() {
        int sec = Math.max(2, Math.min(15, config.raw().getInt("auto-lifecycle.shutdown-timeout-seconds", 5)));
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (BotNode node : config.getEnabledNodes()) {
            if (!node.isAutoStop() || !node.hasValidUrl() || !config.hasNodeApiKey(node)) continue;
            URI uri = resolveEndpoint(node, "stop", "/api/mod/bot/stop", null);
            if (uri == null) continue;
            JsonObject payload = new JsonObject();
            if (config.isMultiBotParamEnabled()) {
                payload.addProperty("botName", node.getBotName());
                payload.addProperty("bot_name", node.getBotName());
            }
            if (node.hasInstance()) {
                payload.addProperty("instance", node.getInstance());
            }
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(sec))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8));
            applyAuth(req, node);
            plugin.getLogger().info("[AutoStop][" + node.getId() + " " + node.getTypeBadge() + "] Sending STOP (" + node.getBotName() + ")...");
            futures.add(httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .handle((resp, err) -> {
                        if (err != null) {
                            plugin.getLogger().warning("[AutoStop][" + node.getId() + "] Failed: " + err.getMessage());
                        } else if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                            plugin.getLogger().info("[AutoStop][" + node.getId() + "] Stopped cleanly!");
                        } else if (resp.statusCode() == 409) {
                            logInstanceMismatch(node, "AutoStop", resp.body());
                        } else {
                            plugin.getLogger().warning("[AutoStop][" + node.getId() + "] HTTP " + resp.statusCode());
                        }
                        return null;
                    }));
        }
        if (futures.isEmpty()) return;
        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(sec + 2L, TimeUnit.SECONDS);
        } catch (Exception e) {
            plugin.getLogger().warning("[AutoStop] Timed out waiting for nodes to stop: " + e.getMessage());
        }
    }

    public void handshake(Player player, Consumer<Boolean> done) {
        if (!guard.isAuthorized(player, true, "api.handshake")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) {
            if (done != null) sync(() -> done.accept(false));
            return;
        }
        URI uri = resolveEndpoint(node, "handshake", "/api/mod/handshake", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            if (done != null) sync(() -> done.accept(false));
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("modName", "TouchSMP-Bridge");
        body.addProperty("modVersion", plugin.getDescription().getVersion());
        if (node.hasInstance()) {
            body.addProperty("instance", node.getInstance());
        }
        if (player != null) {
            String s = sanitizeMineflayerName(player);
            if (!s.isEmpty()) body.addProperty("playerName", s);
            if (config.isSendExtendedMetadata()) {
                body.addProperty("playerNameRaw", player.getName());
                body.addProperty("is_bedrock", guard.isBedrockPlayer(player) || player.getName().startsWith("."));
            }
        }

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(wakeupTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        setNodeState(node, ApiState.WAKING);
        long t0 = System.currentTimeMillis();
        msg(player, lang.msg("api-connecting") + " §7" + node.getTypeBadge() + " §f" + node.getHostOnly());
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        setNodeState(node, ApiState.UNREACHABLE);
                        msg(player, lang.msg("api-connect-failed"));
                        if (done != null) done.accept(false);
                        return;
                    }
                    int code = resp.statusCode();
                    if (code >= 200 && code < 300) {
                        setNodeState(node, ApiState.ONLINE);
                        int ms = (int) Math.max(1L, System.currentTimeMillis() - t0);
                        setNodeLatencyMs(node, ms);
                        BotStateSnapshot snap = parseBody(resp.body(), node.getBotName());
                        msg(player, lang.msg("api-handshake-ok", "ms", String.valueOf(ms), "status", snap.runtimeStatus));
                        if (done != null) done.accept(true);
                    } else if (code == 401 || code == 403) {
                        setNodeState(node, ApiState.AUTH_FAILED);
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
                        if (done != null) done.accept(false);
                    } else if (code == 409) {
                        setNodeState(node, ApiState.INSTANCE_MISMATCH);
                        logInstanceMismatch(node, "Handshake", resp.body());
                        msg(player, lang.msg("api-instance-mismatch",
                                "node", node.getId(),
                                "instance", node.hasInstance() ? node.getInstance() : "none",
                                "reason", formatErrorReason(resp.body())));
                        if (done != null) done.accept(false);
                    } else {
                        setNodeState(node, (code >= 500) ? ApiState.WAKING : ApiState.UNREACHABLE);
                        msg(player, lang.msg("api-http-error", "code", String.valueOf(code), "detail", errSuffix(resp.body())));
                        if (done != null) done.accept(false);
                    }
                }));
    }

    public void fetchState(Player player, Runnable done) {
        if (player != null && !guard.isAuthorized(player, false, "api.state")) return;
        fetchStateSilent(done);
    }

    public void fetchStateSilent(Runnable done) {
        fetchNodeStateSilent(config.getActiveNode(), done);
    }

    public void fetchNodeStateSilent(BotNode node, Runnable done) {
        if (!plugin.isEnabled() || node == null || !node.hasValidUrl() || !config.hasNodeApiKey(node)) {
            if (done != null) sync(done);
            return;
        }
        String botName = node.getBotName();
        URI uri = resolveEndpoint(node, "state", "/api/mod/state", botName);
        if (uri == null) {
            if (done != null) sync(done);
            return;
        }
        AtomicBoolean lock = nodePollLocks.computeIfAbsent(nodeKey(node), k -> new AtomicBoolean(false));
        if (!lock.compareAndSet(false, true)) {
            if (done != null) sync(done);
            return;
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(stateTimeoutSec(node)))
                .GET();
        applyAuth(req, node);
        long t0 = System.currentTimeMillis();
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    lock.set(false);
                    sync(() -> {
                        if (err != null) {
                            ApiState cur = getNodeState(node);
                            if (cur != ApiState.AUTH_FAILED && cur != ApiState.INSTANCE_MISMATCH) {
                                setNodeState(node, ApiState.UNREACHABLE);
                            }
                        } else {
                            int code = resp.statusCode();
                            if (code >= 200 && code < 300) {
                                setNodeState(node, ApiState.ONLINE);
                                setNodeLatencyMs(node, (int) Math.max(1L, System.currentTimeMillis() - t0));
                                parseBody(resp.body(), botName);
                            } else if (code == 401 || code == 403) {
                                setNodeState(node, ApiState.AUTH_FAILED);
                            } else if (code == 409) {
                                ApiState prev = getNodeState(node);
                                setNodeState(node, ApiState.INSTANCE_MISMATCH);
                                if (prev != ApiState.INSTANCE_MISMATCH) {
                                    logInstanceMismatch(node, "State", resp.body());
                                }
                            } else if (code == 502 || code == 503 || code == 504) {
                                setNodeState(node, ApiState.WAKING);
                            }
                        }
                        if (done != null) done.run();
                    });
                });
    }

    /**
     * Resolves an explicit target bot name to its exact enabled BotNode (matching node bot-name,
     * node id, OR live cached username for random_username bots). Returns null if no node matches.
     */
    public BotNode resolveNodeForBotQuiet(String explicitBotName) {
        if (explicitBotName == null || explicitBotName.trim().isEmpty()) {
            return config.getActiveNode();
        }
        String target = explicitBotName.trim();
        BotNode exact = config.findNodeForBotExact(target);
        if (exact != null) return exact;
        for (BotNode n : config.getEnabledNodes()) {
            BotStateSnapshot snap = stateCache.get(n.getBotName().trim().toLowerCase(Locale.ROOT));
            if (snap != null && snap.username != null && snap.username.equalsIgnoreCase(target)) {
                return n;
            }
        }
        for (Map.Entry<String, BotStateSnapshot> entry : stateCache.entrySet()) {
            BotStateSnapshot snap = entry.getValue();
            if (snap != null && snap.username != null && snap.username.equalsIgnoreCase(target)) {
                BotNode byKey = config.findNodeForBotExact(entry.getKey());
                if (byKey != null) return byKey;
            }
        }
        return null;
    }

    public void sendCommand(Player player, String rawCmd) {
        sendCommand(player, rawCmd, null);
    }

    public void sendCommand(Player player, String rawCmd, Runnable done) {
        sendCommandToBot(player, null, rawCmd, done);
    }

    public void sendCommandToBot(Player player, String explicitBotName, String rawCmd, Runnable done) {
        if (!guard.isAuthorized(player, true, "api.command")) return;
        BotNode node = resolveNodeForBotQuiet(explicitBotName);
        if (node == null) {
            msg(player, "§c[Bot] Không tìm thấy node phù hợp cho bot đích §e" + explicitBotName + "§c! Kiểm tra /bot nodes.");
            if (done != null) sync(done);
            return;
        }
        if (!checkKeyPresent(player, node)) {
            if (done != null) sync(done);
            return;
        }
        String cmd = normCmd(rawCmd);
        if (cmd.isEmpty()) {
            msg(player, lang.msg("api-empty-cmd"));
            if (done != null) sync(done);
            return;
        }
        URI uri = resolveEndpoint(node, "command", "/api/mod/command", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            if (done != null) sync(done);
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("command", cmd);
        attachSenderFields(body, player, node);
        if (explicitBotName != null && !explicitBotName.trim().isEmpty()) {
            String t = explicitBotName.trim();
            body.addProperty("botName", t);
            body.addProperty("bot_name", t);
        }

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(cmdTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        String targetLabel = (explicitBotName != null && !explicitBotName.trim().isEmpty())
                ? (" §7(" + explicitBotName.trim() + " " + node.getTypeBadge() + ")")
                : "";
        msg(player, lang.msg("api-sending-cmd", "cmd", cmd) + targetLabel);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    handleResult(player, node, resp, err);
                    if (done != null) done.run();
                }));
    }

    public void sendBatch(Player player, List<String> commands) {
        if (!guard.isAuthorized(player, true, "api.batch")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        if (commands == null || commands.isEmpty()) return;
        URI uri = resolveEndpoint(node, "batch", "/api/mod/batch", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        int chunk = config.getBatchChunkSize();
        for (int i = 0; i < commands.size(); i += chunk) {
            JsonObject body = new JsonObject();
            attachSenderFields(body, player, node);
            JsonArray arr = new JsonArray();
            for (int j = i; j < Math.min(i + chunk, commands.size()); j++) {
                String c = normCmd(commands.get(j));
                if (!c.isEmpty()) arr.add(c);
            }
            if (arr.isEmpty()) continue;
            body.add("commands", arr);
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(cmdTimeoutSec(node)))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            applyAuth(req, node);
            httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> sync(() -> handleResult(player, node, resp, err)));
        }
    }

    public void startBot(Player player) {
        if (!guard.isAuthorized(player, true, "api.start")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        URI uri = resolveEndpoint(node, "start", "/api/mod/bot/start", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        JsonObject cfg = buildSessionConfig(node);
        String custom = cfg.get("custom_username").getAsString();
        boolean random = cfg.get("random_username").getAsBoolean();
        if (!random && !custom.matches("^[A-Za-z0-9_]{3,16}$")) {
            msg(player, lang.msg("api-invalid-bot-name"));
            return;
        }

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(wakeupTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(cfg.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        msg(player, lang.msg("api-starting-bot", "bot", (random ? lang.get("messages.random-name") : custom) + " " + node.getTypeBadge()));
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        setNodeState(node, ApiState.UNREACHABLE);
                        msg(player, lang.msg("api-start-failed"));
                        return;
                    }
                    int code = resp.statusCode();
                    if (code >= 200 && code < 300) {
                        setNodeState(node, ApiState.ONLINE);
                        BotStateSnapshot snap = parseBody(resp.body(), custom);
                        snap.runtimeStatus = "initializing";
                        msg(player, lang.msg("api-start-ok"));
                    } else if (code == 401 || code == 403) {
                        setNodeState(node, ApiState.AUTH_FAILED);
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
                    } else if (code == 409) {
                        if (isInstanceMismatch(resp.body())) {
                            setNodeState(node, ApiState.INSTANCE_MISMATCH);
                            logInstanceMismatch(node, "Start", resp.body());
                            msg(player, lang.msg("api-instance-mismatch",
                                    "node", node.getId(),
                                    "instance", node.hasInstance() ? node.getInstance() : "none",
                                    "reason", formatErrorReason(resp.body())));
                        } else {
                            setNodeState(node, ApiState.ONLINE);
                            msg(player, lang.msg("api-http-error", "code", "409", "detail", errSuffix(resp.body())));
                        }
                    } else {
                        msg(player, lang.msg("api-http-error", "code", String.valueOf(code), "detail", errSuffix(resp.body())));
                    }
                }));
    }

    public void stopBot(Player player) {
        stopBot(player, null);
    }

    public void stopBot(Player player, Runnable afterStop) {
        if (!guard.isAuthorized(player, true, "api.stop")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        URI uri = resolveEndpoint(node, "stop", "/api/mod/bot/stop", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        JsonObject payload = new JsonObject();
        if (config.isMultiBotParamEnabled()) {
            payload.addProperty("botName", node.getBotName());
            payload.addProperty("bot_name", node.getBotName());
        }
        if (node.hasInstance()) {
            payload.addProperty("instance", node.getInstance());
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(cmdTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);

        msg(player, lang.msg("api-stopping-bot") + " §7" + node.getTypeBadge());
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err == null && resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        setNodeState(node, ApiState.ONLINE);
                        getStateFor(node.getBotName()).runtimeStatus = "stopped";
                        String m = field(resp.body(), "message");
                        msg(player, lang.msg("api-stop-ok", "msg", (m != null && !m.isEmpty()) ? m : lang.get("messages.api-stop-default")));
                        if (afterStop != null) afterStop.run();
                    } else if (resp != null && (resp.statusCode() == 401 || resp.statusCode() == 403)) {
                        setNodeState(node, ApiState.AUTH_FAILED);
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(resp.statusCode())));
                    } else if (resp != null && resp.statusCode() == 409) {
                        setNodeState(node, ApiState.INSTANCE_MISMATCH);
                        logInstanceMismatch(node, "Stop", resp.body());
                        msg(player, lang.msg("api-instance-mismatch",
                                "node", node.getId(),
                                "instance", node.hasInstance() ? node.getInstance() : "none",
                                "reason", formatErrorReason(resp.body())));
                    } else {
                        msg(player, lang.msg("api-stop-failed"));
                    }
                }));
    }

    public void restartBot(Player player) {
        if (!guard.isAuthorized(player, true, "api.restart")) return;
        msg(player, lang.msg("api-restarting"));
        stopBot(player, () -> Bukkit.getScheduler().runTaskLater(plugin, () -> startBot(player), 60L));
    }

    // ---- Dynamic Command Registry Sync (GET /api/mod/commands) ----

    public List<String> getCachedBackendCommands(BotNode node) {
        return backendCommandsCache.getOrDefault(nodeKey(node), List.of());
    }

    /**
     * Dynamically fetches command definitions from GET /api/mod/commands asynchronously.
     * Falls back cleanly to config.yml commands-map if the endpoint returns 404 or is unreachable.
     */
    public void syncCommandsFromBackend(Player player, BotNode targetNode) {
        if (player != null && !guard.isAuthorized(player, true, "api.commands")) return;
        BotNode node = targetNode != null ? targetNode : config.getActiveNode();
        if (node == null || !node.hasValidUrl()) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        if (!config.hasNodeApiKey(node)) {
            if (player != null) checkKeyPresent(player, node);
            return;
        }
        URI uri = resolveEndpoint(node, "commands", "/api/mod/commands", node.getBotName());
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        int fallbackCount = config.raw().getConfigurationSection("commands-map") != null
                ? config.raw().getConfigurationSection("commands-map").getKeys(false).size()
                : 0;
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(stateTimeoutSec(node)))
                .GET();
        applyAuth(req, node);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        msg(player, "§e[Sync Lệnh] Backend §f" + node.getId() + " §echưa phản hồi — dùng fallback §f" + fallbackCount + " §elệnh từ config.yml.");
                        return;
                    }
                    int code = resp.statusCode();
                    if (code == 404 || code == 501) {
                        msg(player, "§e[Sync Lệnh] Backend chưa hỗ trợ GET /api/mod/commands — dùng fallback §f" + fallbackCount + " §elệnh từ config.yml.");
                        return;
                    }
                    if (code == 401 || code == 403) {
                        setNodeState(node, ApiState.AUTH_FAILED);
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
                        return;
                    }
                    if (code == 409) {
                        setNodeState(node, ApiState.INSTANCE_MISMATCH);
                        logInstanceMismatch(node, "SyncCommands", resp.body());
                        msg(player, lang.msg("api-instance-mismatch",
                                "node", node.getId(),
                                "instance", node.hasInstance() ? node.getInstance() : "none",
                                "reason", formatErrorReason(resp.body())));
                        return;
                    }
                    if (code < 200 || code >= 300) {
                        msg(player, "§e[Sync Lệnh] HTTP " + code + " — giữ fallback §f" + fallbackCount + " §elệnh từ config.yml.");
                        return;
                    }
                    setNodeState(node, ApiState.ONLINE);
                    List<String> synced = parseCommandsList(resp.body());
                    if (!synced.isEmpty()) {
                        backendCommandsCache.put(nodeKey(node), synced);
                        String ok = "§a[Sync Lệnh] Đã đồng bộ §f" + synced.size() + " §alệnh động từ §e" + node.getId() + " " + node.getTypeBadge() + "§a!";
                        if (player != null) msg(player, ok);
                        else plugin.getLogger().info("[SyncCommands][" + node.getId() + "] Synced " + synced.size() + " commands from GET /api/mod/commands.");
                    } else {
                        msg(player, "§e[Sync Lệnh] Phản hồi rỗng — giữ fallback §f" + fallbackCount + " §elệnh từ config.yml.");
                    }
                }));
    }

    private List<String> parseCommandsList(String raw) {
        List<String> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        if (raw == null || raw.isBlank()) return out;
        try {
            JsonElement rootEl = JsonParser.parseString(raw.trim());
            collectCommandNames(rootEl, seen);
            out.addAll(seen);
        } catch (Exception ignored) {
        }
        return out;
    }

    private void collectCommandNames(JsonElement el, java.util.Set<String> seen) {
        if (el == null || el.isJsonNull()) return;
        if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
            String s = el.getAsString().trim();
            if (!s.isEmpty() && s.length() <= 48) {
                seen.add(s.startsWith("!") ? s : ("!" + s));
            }
            return;
        }
        if (el.isJsonArray()) {
            for (JsonElement item : el.getAsJsonArray()) {
                collectCommandNames(item, seen);
            }
            return;
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            String direct = null;
            for (String k : new String[]{"command", "name", "cmd", "trigger"}) {
                if (o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isString()) {
                    direct = o.get(k).getAsString().trim();
                    if (!direct.isEmpty()) break;
                }
            }
            if (direct != null && !direct.isEmpty() && direct.length() <= 48) {
                seen.add(direct.startsWith("!") ? direct : ("!" + direct));
            }
            if (o.has("commands")) collectCommandNames(o.get("commands"), seen);
            if (o.has("groups")) {
                JsonElement grp = o.get("groups");
                if (grp.isJsonArray()) {
                    collectCommandNames(grp, seen);
                } else if (grp.isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : grp.getAsJsonObject().entrySet()) {
                        collectCommandNames(e.getValue(), seen);
                    }
                }
            }
            if (o.has("items")) collectCommandNames(o.get("items"), seen);
            if (o.has("list")) collectCommandNames(o.get("list"), seen);
        }
    }

    // ---- Extended API v2.2 Endpoints (inventory, players, pos, health, chat, action) ----

    public void fetchInventoryApi(Player player) {
        fetchInfoEndpoint(player, "inventory", "/api/mod/inventory", "Túi đồ & Giáp");
    }

    public void fetchPlayersApi(Player player) {
        fetchInfoEndpoint(player, "players", "/api/mod/players", "Người chơi online");
    }

    public void fetchPosApi(Player player) {
        fetchInfoEndpoint(player, "pos", "/api/mod/pos", "Tọa độ & Hướng nhìn");
    }

    public void fetchHealthApi(Player player) {
        fetchInfoEndpoint(player, "health", "/api/mod/health", "Sức khỏe Bot");
    }

    private void fetchInfoEndpoint(Player player, String key, String fallbackPath, String label) {
        if (!guard.isAuthorized(player, true, "api." + key)) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        URI uri = resolveEndpoint(node, key, fallbackPath, node.getBotName());
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(stateTimeoutSec(node)))
                .GET();
        applyAuth(req, node);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        msg(player, "§c[API] Không gọi được " + fallbackPath + " (" + node.getTypeBadge() + ").");
                        return;
                    }
                    int code = resp.statusCode();
                    if (code == 404) {
                        msg(player, "§e[API] Backend chưa bật " + fallbackPath + " (chờ cập nhật b-tver).");
                        return;
                    }
                    if (code == 401 || code == 403) {
                        setNodeState(node, ApiState.AUTH_FAILED);
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
                        return;
                    }
                    if (code == 409) {
                        if (isInstanceMismatch(resp.body())) {
                            setNodeState(node, ApiState.INSTANCE_MISMATCH);
                            logInstanceMismatch(node, fallbackPath, resp.body());
                            msg(player, lang.msg("api-instance-mismatch",
                                    "node", node.getId(),
                                    "instance", node.hasInstance() ? node.getInstance() : "none",
                                    "reason", formatErrorReason(resp.body())));
                        } else {
                            msg(player, lang.msg("api-bot-not-running", "msg", formatErrorReason(resp.body())));
                        }
                        return;
                    }
                    if (code < 200 || code >= 300) {
                        msg(player, lang.msg("api-http-error", "code", String.valueOf(code), "detail", errSuffix(resp.body())));
                        return;
                    }
                    setNodeState(node, ApiState.ONLINE);
                    parseBody(resp.body(), node.getBotName());
                    msg(player, formatInfoPayload(node, label, resp.body()));
                }));
    }

    public void sendQuickChatApi(Player player, String message) {
        if (!guard.isAuthorized(player, true, "api.chat")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        String clean = message == null ? "" : message.trim();
        if (clean.isEmpty()) {
            msg(player, lang.msg("api-empty-cmd"));
            return;
        }
        URI uri = resolveEndpoint(node, "chat", "/api/mod/chat", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("message", clean);
        body.addProperty("text", clean);
        attachSenderFields(body, player, node);
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(cmdTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (resp != null && resp.statusCode() == 404) {
                        // Graceful fallback to !chat command on older backends
                        sendCommand(player, config.getMappedCommand("chat", "!chat") + " " + clean);
                        return;
                    }
                    handleResult(player, node, resp, err);
                }));
    }

    public void sendStructuredActionApi(Player player, String action, JsonObject params) {
        if (!guard.isAuthorized(player, true, "api.action")) return;
        BotNode node = config.getActiveNode();
        if (!checkKeyPresent(player, node)) return;
        URI uri = resolveEndpoint(node, "action", "/api/mod/action", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        if (params != null) body.add("params", params);
        attachSenderFields(body, player, node);
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(cmdTimeoutSec(node)))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req, node);
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> handleResult(player, node, resp, err)));
    }

    private String formatInfoPayload(BotNode node, String label, String rawBody) {
        try {
            JsonObject o = JsonParser.parseString(rawBody).getAsJsonObject();
            String msg = field(rawBody, "message");
            if (msg != null && !msg.isEmpty()) {
                return "§b[" + node.getBotName() + " " + node.getTypeBadge() + " • " + label + "] §f" + msg;
            }
            String summary = field(rawBody, "summary");
            if (summary != null && !summary.isEmpty()) {
                return "§b[" + node.getBotName() + " • " + label + "] §f" + summary;
            }
            if (o.has("players") && o.get("players").isJsonArray()) {
                List<String> names = new ArrayList<>();
                for (JsonElement el : o.getAsJsonArray("players")) {
                    if (el.isJsonPrimitive()) names.add(el.getAsString());
                    else if (el.isJsonObject() && el.getAsJsonObject().has("name")) names.add(el.getAsJsonObject().get("name").getAsString());
                }
                return "§b[" + label + " (" + names.size() + ")] §f" + String.join(", ", names);
            }
            if (o.has("hp") || o.has("health")) {
                String hp = o.has("hp") ? o.get("hp").toString() : o.get("health").toString();
                String food = o.has("food") ? o.get("food").toString() : "--";
                String oxy = o.has("oxygen") ? o.get("oxygen").toString() : "--";
                return "§b[" + node.getBotName() + " • " + label + "] §aHP: " + hp + " §7| §eFood: " + food + " §7| §bO2: " + oxy;
            }
            if (o.has("x") && o.has("y") && o.has("z")) {
                String yaw = o.has("yaw") ? (" yaw=" + o.get("yaw").toString()) : "";
                return "§b[" + node.getBotName() + " • " + label + "] §f" + o.get("x") + ", " + o.get("y") + ", " + o.get("z") + yaw;
            }
        } catch (Exception ignored) {}
        String clip = rawBody == null ? "" : rawBody.trim();
        if (clip.length() > 180) clip = clip.substring(0, 180) + "...";
        return "§b[" + node.getBotName() + " • " + label + "] §7" + clip;
    }

    public String buildNodesReport(boolean colorized) {
        StringBuilder sb = new StringBuilder();
        List<BotNode> nodes = config.getNodes();
        String activeBot = config.getActiveBotConfigName();
        sb.append(colorized ? "§b§l=== DANH SÁCH NODE BOT (" + nodes.size() + ") ===\n"
                : "=== BOT NODES (" + nodes.size() + ") ===\n");
        for (BotNode n : nodes) {
            boolean isActive = n.isEnabled() && n.getBotName().equalsIgnoreCase(activeBot);
            String state = n.isEnabled() ? getNodeState(n).name() : "DISABLED";
            int ms = getNodeLatencyMs(n);
            String keyStat = config.hasNodeApiKey(n) ? config.getNodeKeySource(n) : "MISSING";
            String badge = (n.isRender() ? (colorized ? "§e[Render]" : "[Render]") : (colorized ? "§a[Thường]" : "[Standard]"))
                    + (n.hasInstance() ? (colorized ? "§d[@" + n.getInstance() + "]" : "[@" + n.getInstance() + "]") : "");
            String star = isActive ? (colorized ? "§b★ " : "* ") : (colorized ? "§7- " : "- ");
            sb.append(star)
              .append(colorized ? "§f" : "").append(n.getId())
              .append(" ").append(badge)
              .append(colorized ? " §7| Bot: §e" : " | Bot: ").append(n.getBotName())
              .append(colorized ? " §7| §f" : " | ").append(n.getHostOnly())
              .append(colorized ? " §7| Key: " + (config.hasNodeApiKey(n) ? "§a" : "§c") : " | Key: ").append(keyStat)
              .append(colorized ? " §7| " + (n.isEnabled() ? "§f" : "§8") : " | ").append(state)
              .append(ms >= 0 ? (" (" + ms + "ms)") : "")
              .append("\n");
        }
        return sb.toString().trim();
    }

    private boolean checkKeyPresent(Player player, BotNode node) {
        if (config.hasNodeApiKey(node)) return true;
        msg(player, lang.msg("api-missing-key") + " §7(node=" + node.getId() + ")");
        return false;
    }

    private void handleResult(Player player, BotNode node, HttpResponse<String> resp, Throwable err) {
        if (err != null) {
            setNodeState(node, ApiState.UNREACHABLE);
            msg(player, lang.msg("api-unreachable"));
            return;
        }
        int code = resp.statusCode();
        if (code == 401 || code == 403) {
            setNodeState(node, ApiState.AUTH_FAILED);
            msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
            return;
        }
        if (code == 409) {
            if (isInstanceMismatch(resp.body())) {
                setNodeState(node, ApiState.INSTANCE_MISMATCH);
                logInstanceMismatch(node, "Command", resp.body());
                msg(player, lang.msg("api-instance-mismatch",
                        "node", node.getId(),
                        "instance", node.hasInstance() ? node.getInstance() : "none",
                        "reason", formatErrorReason(resp.body())));
                return;
            }
            setNodeState(node, ApiState.ONLINE);
            String e = field(resp.body(), "error");
            msg(player, lang.msg("api-bot-not-running", "msg", (e != null && !e.isEmpty()) ? e : lang.get("messages.api-bot-not-running-default")));
            return;
        }
        if (code < 200 || code >= 300) {
            if (code == 502 || code == 503 || code == 504) setNodeState(node, ApiState.WAKING);
            msg(player, lang.msg("api-http-error", "code", String.valueOf(code), "detail", errSuffix(resp.body())));
            return;
        }
        setNodeState(node, ApiState.ONLINE);
        parseBody(resp.body(), node.getBotName());
        String m = field(resp.body(), "message");
        if (m != null && !m.isEmpty()) msg(player, lang.get("prefix") + m);
    }

    private BotStateSnapshot parseBody(String body, String fallbackBotName) {
        BotStateSnapshot snap = getStateFor(fallbackBotName);
        if (body == null || body.trim().isEmpty()) return snap;
        try {
            JsonElement el = JsonParser.parseString(body.trim());
            if (!el.isJsonObject()) return snap;
            JsonObject root = el.getAsJsonObject();

            String detectedBot = fallbackBotName;
            if (root.has("bot_name") && root.get("bot_name").isJsonPrimitive()) {
                String u = root.get("bot_name").getAsString().trim();
                if (!u.isEmpty()) detectedBot = u;
            }
            if (root.has("bot_username") && root.get("bot_username").isJsonPrimitive()) {
                String u = root.get("bot_username").getAsString().trim();
                if (!u.isEmpty()) detectedBot = u;
            }
            if (root.has("state") && root.get("state").isJsonObject()) {
                JsonObject stObj = root.getAsJsonObject("state");
                if (stObj.has("username") && stObj.get("username").isJsonPrimitive()) {
                    String u = stObj.get("username").getAsString().trim();
                    if (!u.isEmpty()) detectedBot = u;
                }
            }
            snap = getStateFor(detectedBot);
            if (fallbackBotName != null && !fallbackBotName.trim().isEmpty()
                    && !fallbackBotName.trim().equalsIgnoreCase(detectedBot)) {
                stateCache.put(fallbackBotName.trim().toLowerCase(Locale.ROOT), snap);
            }
            snap.lastUpdatedMs = System.currentTimeMillis();

            if (root.has("status") && root.get("status").isJsonPrimitive()) {
                snap.runtimeStatus = root.get("status").getAsString();
            }
            if (root.has("bot_name") && root.get("bot_name").isJsonPrimitive()) {
                snap.username = root.get("bot_name").getAsString();
            }
            if (root.has("bot_username") && root.get("bot_username").isJsonPrimitive()) {
                snap.username = root.get("bot_username").getAsString();
            }
            if (root.has("bots") && root.get("bots").isJsonArray()) {
                snap.activeBots.clear();
                for (JsonElement be : root.getAsJsonArray("bots")) {
                    if (be.isJsonPrimitive()) {
                        String bn = be.getAsString().trim();
                        if (!bn.isEmpty()) snap.activeBots.add(bn);
                    }
                }
            }
            if (root.has("state") && root.get("state").isJsonObject()) {
                JsonObject st = root.getAsJsonObject("state");
                if (st.has("username") && st.get("username").isJsonPrimitive()) snap.username = st.get("username").getAsString();
                if (st.has("alive") && st.get("alive").isJsonPrimitive()) snap.alive = st.get("alive").getAsBoolean();
                if (st.has("hp") && st.get("hp").isJsonPrimitive()) snap.hp = st.get("hp").getAsFloat();
                if (st.has("maxHp") && st.get("maxHp").isJsonPrimitive()) snap.maxHp = st.get("maxHp").getAsFloat();
                if (st.has("food") && st.get("food").isJsonPrimitive()) snap.food = st.get("food").getAsInt();
                if (st.has("oxygen") && st.get("oxygen").isJsonPrimitive()) snap.oxygen = st.get("oxygen").getAsInt();
                if (st.has("totemCount") && st.get("totemCount").isJsonPrimitive()) snap.totemCount = st.get("totemCount").getAsInt();
                if (st.has("gappleCount") && st.get("gappleCount").isJsonPrimitive()) snap.gappleCount = st.get("gappleCount").getAsInt();
                if (st.has("waterBuckets") && st.get("waterBuckets").isJsonPrimitive()) snap.waterBuckets = st.get("waterBuckets").getAsInt();
                if (st.has("pearls") && st.get("pearls").isJsonPrimitive()) snap.pearls = st.get("pearls").getAsInt();
                if (st.has("crystals") && st.get("crystals").isJsonPrimitive()) snap.crystals = st.get("crystals").getAsInt();
                if (st.has("obsidian") && st.get("obsidian").isJsonPrimitive()) snap.obsidian = st.get("obsidian").getAsInt();
                if (st.has("blocks") && st.get("blocks").isJsonPrimitive()) snap.blocks = st.get("blocks").getAsInt();
                if (st.has("emptySlots") && st.get("emptySlots").isJsonPrimitive()) snap.emptySlots = st.get("emptySlots").getAsInt();
                if (st.has("armorCount") && st.get("armorCount").isJsonPrimitive()) snap.armorCount = st.get("armorCount").getAsInt();
                if (st.has("heldItem") && st.get("heldItem").isJsonPrimitive()) snap.heldItem = st.get("heldItem").getAsString();
                else if (st.has("heldItem") && st.get("heldItem").isJsonNull()) snap.heldItem = "";
                if (st.has("dimension") && st.get("dimension").isJsonPrimitive()) snap.dimension = st.get("dimension").getAsString();
                if (st.has("pingMs") && st.get("pingMs").isJsonPrimitive()) snap.pingMs = st.get("pingMs").getAsInt();
                if (st.has("pvpMode") && st.get("pvpMode").isJsonPrimitive()) snap.pvpMode = st.get("pvpMode").getAsBoolean();
                if (st.has("pvpStyle") && st.get("pvpStyle").isJsonPrimitive()) snap.pvpStyle = st.get("pvpStyle").getAsString().toLowerCase(Locale.ROOT);
                if (st.has("huntTarget") && st.get("huntTarget").isJsonPrimitive()) snap.huntTarget = st.get("huntTarget").getAsString();
                else if (st.has("huntTarget") && st.get("huntTarget").isJsonNull()) snap.huntTarget = "";
                if (st.has("bodyguardTarget") && st.get("bodyguardTarget").isJsonPrimitive()) snap.bodyguardTarget = st.get("bodyguardTarget").getAsString();
                else if (st.has("bodyguardTarget") && st.get("bodyguardTarget").isJsonNull()) snap.bodyguardTarget = "";
                if (st.has("owners") && st.get("owners").isJsonArray()) {
                    snap.owners.clear();
                    for (JsonElement oe : st.getAsJsonArray("owners")) {
                        if (oe.isJsonPrimitive()) {
                            String on = oe.getAsString().trim();
                            if (!on.isEmpty()) snap.owners.add(on);
                        }
                    }
                }
                if (st.has("pvpSkills") && st.get("pvpSkills").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : st.getAsJsonObject("pvpSkills").entrySet()) {
                        if (e.getValue().isJsonPrimitive()) {
                            snap.setSkillEnabled(e.getKey(), e.getValue().getAsBoolean());
                        }
                    }
                }
                if (st.has("activeTask") && st.get("activeTask").isJsonObject()) {
                    JsonObject t = st.getAsJsonObject("activeTask");
                    String sum = t.has("summary") && t.get("summary").isJsonPrimitive() ? t.get("summary").getAsString().trim() : "";
                    String g = t.has("goal") && t.get("goal").isJsonPrimitive() ? t.get("goal").getAsString().trim() : "";
                    String k = t.has("kind") && t.get("kind").isJsonPrimitive() ? t.get("kind").getAsString().trim() : "";
                    snap.activeTask = !sum.isEmpty() ? sum : (!g.isEmpty() ? g : k);
                } else if (st.has("activeTask") && st.get("activeTask").isJsonNull()) {
                    snap.activeTask = "";
                }
                if (st.has("x") && st.get("x").isJsonPrimitive() && st.has("y") && st.get("y").isJsonPrimitive() && st.has("z") && st.get("z").isJsonPrimitive()) {
                    snap.x = st.get("x").getAsDouble();
                    snap.y = st.get("y").getAsDouble();
                    snap.z = st.get("z").getAsDouble();
                    snap.hasPos = true;
                }
            }
        } catch (Exception ignored) {}
        return snap;
    }

    private String normCmd(String raw) {
        if (raw == null) return "";
        String c = raw.trim();
        if (c.isEmpty()) return "";
        if (!c.startsWith("!")) c = "!" + c;
        int max = config.getMaxCommandLength();
        return c.length() > max ? c.substring(0, max) : c;
    }

    private String field(String body, String key) {
        if (body == null || body.trim().isEmpty()) return null;
        try {
            JsonElement el = JsonParser.parseString(body.trim());
            if (el.isJsonObject() && el.getAsJsonObject().has(key) && el.getAsJsonObject().get(key).isJsonPrimitive()) {
                return el.getAsJsonObject().get(key).getAsString().trim();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String errSuffix(String body) {
        String e = field(body, "error");
        return (e != null && !e.isEmpty()) ? (" - " + e) : "";
    }

    private void sync(Runnable r) {
        if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, r);
    }

    private void msg(Player p, String m) {
        if (p != null && p.isOnline()) p.sendMessage(m);
    }
}
