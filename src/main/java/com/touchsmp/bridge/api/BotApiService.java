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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Resilient asynchronous HTTP client for Backend Bot API v2/v2.1 (b-tver on Render).
 * Handles Render Free cold starts (~40s), auth failure short-circuiting, multi-bot
 * state caching, and Bedrock sender metadata cleanly.
 */
public class BotApiService {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;

    private volatile HttpClient httpClient;
    private volatile ApiState apiState = ApiState.UNKNOWN;
    private volatile int lastLatencyMs = -1;
    private final AtomicBoolean statePollInFlight = new AtomicBoolean(false);
    private final Map<String, BotStateSnapshot> stateCache = new ConcurrentHashMap<>();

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

    public ApiState getApiState() {
        return apiState;
    }

    public int getLastLatencyMs() {
        return lastLatencyMs;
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

    private URI resolveEndpoint(String key, String fallbackPath, String botQueryName) {
        String path = config.getEndpoint(key, fallbackPath);
        String raw = config.getApiUrl();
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

    private void applyAuth(HttpRequest.Builder b) {
        String key = config.getApiKey();
        b.header("Accept", "application/json");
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

    private void attachSenderFields(JsonObject body, Player p) {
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
            body.addProperty("botName", config.getActiveBotConfigName());
        }
    }

    private JsonObject buildSessionConfig() {
        String custom = config.getSessionString("custom-username", "HuyHoangVN");
        boolean random = config.getSessionBoolean("random-username", false);

        JsonObject cfg = new JsonObject();
        cfg.addProperty("host", config.getSessionString("host", "crossplayvn.seedloaf.gg"));
        cfg.addProperty("port", config.getSessionString("port", "25565"));
        cfg.addProperty("version", config.getSessionString("version", "1.21.4"));
        cfg.addProperty("play_minutes", config.getSessionString("play-minutes", "720"));
        cfg.addProperty("random_username", random);
        cfg.addProperty("custom_username", custom.isEmpty() ? "HuyHoangVN" : custom);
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
            cfg.addProperty("botName", custom.isEmpty() ? "HuyHoangVN" : custom);
        }
        return cfg;
    }

    /** Ultra-light unauthenticated ping (GET /api/mod/ping) to wake Render Free before handshake. */
    public void wakePing(Consumer<Boolean> done) {
        URI uri = resolveEndpoint("ping", "/api/mod/ping", null);
        if (uri == null) {
            if (done != null) sync(() -> done.accept(false));
            return;
        }
        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getWakeupTimeoutSec()))
                .header("Accept", "application/json")
                .GET()
                .build();
        apiState = ApiState.WAKING;
        httpClient.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    boolean ok = err == null && resp.statusCode() >= 200 && resp.statusCode() < 300;
                    if (ok) {
                        parseBody(resp.body(), config.getActiveBotConfigName());
                        apiState = ApiState.ONLINE;
                    }
                    if (done != null) done.accept(ok);
                }));
    }

    public void autoStartBotSequence(int attempt, int maxRetries, int retryIntervalSec) {
        if (!plugin.isEnabled()) return;
        if (!config.hasApiKey()) {
            apiState = ApiState.AUTH_FAILED;
            plugin.getLogger().warning("[AutoStart] MOD_API_KEY is not configured! Set it in secrets.yml or TSMP_MOD_API_KEY env var.");
            return;
        }
        URI handshakeUri = resolveEndpoint("handshake", "/api/mod/handshake", null);
        if (handshakeUri == null) {
            apiState = ApiState.UNREACHABLE;
            plugin.getLogger().warning("[AutoStart] Invalid api.url in config.yml!");
            return;
        }

        apiState = ApiState.WAKING;
        plugin.getLogger().info("[AutoStart] Attempt " + attempt + "/" + maxRetries + ": Connecting to Render...");

        JsonObject body = new JsonObject();
        body.addProperty("modName", "TouchSMP-Bridge-AutoStart");
        body.addProperty("modVersion", plugin.getDescription().getVersion());

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(handshakeUri)
                .timeout(Duration.ofSeconds(config.getWakeupTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        long t0 = System.currentTimeMillis();
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (!plugin.isEnabled()) return;
                    if (err != null || resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        int code = (resp != null) ? resp.statusCode() : -1;
                        if (code == 401 || code == 403) {
                            apiState = ApiState.AUTH_FAILED;
                            plugin.getLogger().severe("[AutoStart] Invalid MOD_API_KEY (HTTP " + code + ")! Stopping retries.");
                            return;
                        }
                        if (attempt < maxRetries) {
                            apiState = ApiState.WAKING;
                            plugin.getLogger().warning("[AutoStart] Render may be waking up (HTTP " + code + "). Retrying in " + retryIntervalSec + "s...");
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> autoStartBotSequence(attempt + 1, maxRetries, retryIntervalSec),
                                    retryIntervalSec * 20L);
                        } else {
                            apiState = ApiState.UNREACHABLE;
                            plugin.getLogger().warning("[AutoStart] Max retries reached. Could not reach Render.");
                        }
                        return;
                    }
                    lastLatencyMs = (int) Math.max(1L, System.currentTimeMillis() - t0);
                    apiState = ApiState.ONLINE;
                    BotStateSnapshot snap = parseBody(resp.body(), config.getActiveBotConfigName());
                    if ("running".equalsIgnoreCase(snap.runtimeStatus)
                            || "initializing".equalsIgnoreCase(snap.runtimeStatus)) {
                        plugin.getLogger().info("[AutoStart] Bot is already active (" + snap.runtimeStatus + ").");
                        return;
                    }
                    startBotSystem(attempt, maxRetries, retryIntervalSec);
                }));
    }

    private void startBotSystem(int attempt, int maxRetries, int retryIntervalSec) {
        if (!plugin.isEnabled()) return;
        URI uri = resolveEndpoint("start", "/api/mod/bot/start", null);
        if (uri == null) return;

        JsonObject cfg = buildSessionConfig();
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getWakeupTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(cfg.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        plugin.getLogger().info("[AutoStart] Sending START BOT (" + cfg.get("custom_username").getAsString() + ")...");
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (!plugin.isEnabled()) return;
                    if (err == null && resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        apiState = ApiState.ONLINE;
                        BotStateSnapshot snap = parseBody(resp.body(), config.getActiveBotConfigName());
                        snap.runtimeStatus = "initializing";
                        plugin.getLogger().info("[AutoStart] Bot start command sent successfully!");
                    } else {
                        int code = (resp != null) ? resp.statusCode() : -1;
                        String detail = (resp != null) ? errSuffix(resp.body()) : "";
                        plugin.getLogger().warning("[AutoStart] Start failed (HTTP " + code + detail + ").");
                        if (code == 401 || code == 403) {
                            apiState = ApiState.AUTH_FAILED;
                            return;
                        }
                        if (attempt < maxRetries && code != 400) {
                            apiState = ApiState.WAKING;
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> autoStartBotSequence(attempt + 1, maxRetries, retryIntervalSec),
                                    retryIntervalSec * 20L);
                        }
                    }
                }));
    }

    public void stopBotSyncOnShutdown() {
        if (!config.hasApiKey()) return;
        URI uri = resolveEndpoint("stop", "/api/mod/bot/stop", null);
        if (uri == null) return;
        int sec = Math.max(2, Math.min(15, config.raw().getInt("auto-lifecycle.shutdown-timeout-seconds", 5)));
        try {
            JsonObject payload = new JsonObject();
            if (config.isMultiBotParamEnabled()) {
                payload.addProperty("botName", config.getActiveBotConfigName());
            }
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(sec))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8));
            applyAuth(req);
            plugin.getLogger().info("[AutoStop] Server shutting down -> Sending STOP BOT...");
            HttpResponse<String> resp = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                plugin.getLogger().info("[AutoStop] Bot stopped cleanly!");
            } else {
                plugin.getLogger().warning("[AutoStop] Stop response: HTTP " + resp.statusCode());
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[AutoStop] Failed to stop bot on shutdown: " + e.getMessage());
        }
    }

    public void handshake(Player player, Consumer<Boolean> done) {
        if (!guard.isAuthorized(player, true, "api.handshake")) return;
        if (!checkKeyPresent(player)) {
            if (done != null) sync(() -> done.accept(false));
            return;
        }
        URI uri = resolveEndpoint("handshake", "/api/mod/handshake", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            if (done != null) sync(() -> done.accept(false));
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("modName", "TouchSMP-Bridge");
        body.addProperty("modVersion", plugin.getDescription().getVersion());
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
                .timeout(Duration.ofSeconds(config.getWakeupTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        apiState = ApiState.WAKING;
        long t0 = System.currentTimeMillis();
        msg(player, lang.msg("api-connecting"));
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        apiState = ApiState.UNREACHABLE;
                        msg(player, lang.msg("api-connect-failed"));
                        if (done != null) done.accept(false);
                        return;
                    }
                    int code = resp.statusCode();
                    if (code >= 200 && code < 300) {
                        apiState = ApiState.ONLINE;
                        lastLatencyMs = (int) Math.max(1L, System.currentTimeMillis() - t0);
                        BotStateSnapshot snap = parseBody(resp.body(), config.getActiveBotConfigName());
                        msg(player, lang.msg("api-handshake-ok", "ms", String.valueOf(lastLatencyMs), "status", snap.runtimeStatus));
                        if (done != null) done.accept(true);
                    } else if (code == 401 || code == 403) {
                        apiState = ApiState.AUTH_FAILED;
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
                        if (done != null) done.accept(false);
                    } else {
                        apiState = (code >= 500) ? ApiState.WAKING : ApiState.UNREACHABLE;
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
        if (!plugin.isEnabled() || !config.hasApiKey()) {
            if (done != null) sync(done);
            return;
        }
        String botName = config.getActiveBotConfigName();
        URI uri = resolveEndpoint("state", "/api/mod/state", botName);
        if (uri == null) {
            if (done != null) sync(done);
            return;
        }
        if (!statePollInFlight.compareAndSet(false, true)) {
            if (done != null) sync(done);
            return;
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getStateTimeoutSec()))
                .GET();
        applyAuth(req);
        long t0 = System.currentTimeMillis();
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    statePollInFlight.set(false);
                    sync(() -> {
                        if (err != null) {
                            if (apiState != ApiState.AUTH_FAILED) {
                                apiState = ApiState.UNREACHABLE;
                            }
                        } else {
                            int code = resp.statusCode();
                            if (code >= 200 && code < 300) {
                                apiState = ApiState.ONLINE;
                                lastLatencyMs = (int) Math.max(1L, System.currentTimeMillis() - t0);
                                parseBody(resp.body(), botName);
                            } else if (code == 401 || code == 403) {
                                apiState = ApiState.AUTH_FAILED;
                            } else if (code == 502 || code == 503 || code == 504) {
                                apiState = ApiState.WAKING;
                            }
                        }
                        if (done != null) done.run();
                    });
                });
    }

    public void sendCommand(Player player, String rawCmd) {
        sendCommand(player, rawCmd, null);
    }

    public void sendCommand(Player player, String rawCmd, Runnable done) {
        if (!guard.isAuthorized(player, true, "api.command")) return;
        if (!checkKeyPresent(player)) {
            if (done != null) sync(done);
            return;
        }
        String cmd = normCmd(rawCmd);
        if (cmd.isEmpty()) {
            msg(player, lang.msg("api-empty-cmd"));
            if (done != null) sync(done);
            return;
        }
        URI uri = resolveEndpoint("command", "/api/mod/command", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            if (done != null) sync(done);
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("command", cmd);
        attachSenderFields(body, player);

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        msg(player, lang.msg("api-sending-cmd", "cmd", cmd));
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    handleResult(player, resp, err);
                    if (done != null) done.run();
                }));
    }

    public void sendBatch(Player player, List<String> commands) {
        if (!guard.isAuthorized(player, true, "api.batch")) return;
        if (!checkKeyPresent(player)) return;
        if (commands == null || commands.isEmpty()) return;
        URI uri = resolveEndpoint("batch", "/api/mod/batch", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        int chunk = config.getBatchChunkSize();
        for (int i = 0; i < commands.size(); i += chunk) {
            JsonObject body = new JsonObject();
            attachSenderFields(body, player);
            JsonArray arr = new JsonArray();
            for (int j = i; j < Math.min(i + chunk, commands.size()); j++) {
                String c = normCmd(commands.get(j));
                if (!c.isEmpty()) arr.add(c);
            }
            if (arr.isEmpty()) continue;
            body.add("commands", arr);
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(config.getTimeoutSec()))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            applyAuth(req);
            httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> sync(() -> handleResult(player, resp, err)));
        }
    }

    public void startBot(Player player) {
        if (!guard.isAuthorized(player, true, "api.start")) return;
        if (!checkKeyPresent(player)) return;
        URI uri = resolveEndpoint("start", "/api/mod/bot/start", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        String custom = config.getSessionString("custom-username", "HuyHoangVN");
        boolean random = config.getSessionBoolean("random-username", false);
        if (!random && !custom.matches("^[A-Za-z0-9_]{3,16}$")) {
            msg(player, lang.msg("api-invalid-bot-name"));
            return;
        }
        JsonObject cfg = buildSessionConfig();

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getWakeupTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(cfg.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        msg(player, lang.msg("api-starting-bot", "bot", random ? lang.get("messages.random-name") : custom));
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err != null) {
                        apiState = ApiState.UNREACHABLE;
                        msg(player, lang.msg("api-start-failed"));
                        return;
                    }
                    int code = resp.statusCode();
                    if (code >= 200 && code < 300) {
                        apiState = ApiState.ONLINE;
                        BotStateSnapshot snap = parseBody(resp.body(), custom);
                        snap.runtimeStatus = "initializing";
                        msg(player, lang.msg("api-start-ok"));
                    } else if (code == 401 || code == 403) {
                        apiState = ApiState.AUTH_FAILED;
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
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
        if (!checkKeyPresent(player)) return;
        URI uri = resolveEndpoint("stop", "/api/mod/bot/stop", null);
        if (uri == null) {
            msg(player, lang.msg("api-invalid-url"));
            return;
        }
        JsonObject payload = new JsonObject();
        if (config.isMultiBotParamEnabled()) {
            payload.addProperty("botName", config.getActiveBotConfigName());
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(config.getTimeoutSec()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8));
        applyAuth(req);

        msg(player, lang.msg("api-stopping-bot"));
        httpClient.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> sync(() -> {
                    if (err == null && resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        apiState = ApiState.ONLINE;
                        getCachedState().runtimeStatus = "stopped";
                        String m = field(resp.body(), "message");
                        msg(player, lang.msg("api-stop-ok", "msg", (m != null && !m.isEmpty()) ? m : lang.get("messages.api-stop-default")));
                        if (afterStop != null) afterStop.run();
                    } else if (resp != null && (resp.statusCode() == 401 || resp.statusCode() == 403)) {
                        apiState = ApiState.AUTH_FAILED;
                        msg(player, lang.msg("api-bad-key", "code", String.valueOf(resp.statusCode())));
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

    private boolean checkKeyPresent(Player player) {
        if (config.hasApiKey()) return true;
        msg(player, lang.msg("api-missing-key"));
        return false;
    }

    private void handleResult(Player player, HttpResponse<String> resp, Throwable err) {
        if (err != null) {
            apiState = ApiState.UNREACHABLE;
            msg(player, lang.msg("api-unreachable"));
            return;
        }
        int code = resp.statusCode();
        if (code == 401 || code == 403) {
            apiState = ApiState.AUTH_FAILED;
            msg(player, lang.msg("api-bad-key", "code", String.valueOf(code)));
            return;
        }
        if (code == 409) {
            apiState = ApiState.ONLINE;
            String e = field(resp.body(), "error");
            msg(player, lang.msg("api-bot-not-running", "msg", (e != null && !e.isEmpty()) ? e : lang.get("messages.api-bot-not-running-default")));
            return;
        }
        if (code < 200 || code >= 300) {
            if (code == 502 || code == 503 || code == 504) apiState = ApiState.WAKING;
            msg(player, lang.msg("api-http-error", "code", String.valueOf(code), "detail", errSuffix(resp.body())));
            return;
        }
        apiState = ApiState.ONLINE;
        parseBody(resp.body(), config.getActiveBotConfigName());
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
