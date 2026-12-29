package com.touchsmp.client.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.touchsmp.client.TouchSmpClientMod;
import com.touchsmp.client.compat.McCompat;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Full API v2 HTTP client matching BACKEND_CONTRACT.md:
 *   GET  /api/mod/ping         (no key, wakes Render Free)
 *   POST /api/mod/handshake    (version + platform handshake)
 *   GET  /api/mod/state?bot=.. (rich telemetry polling)
 *   POST /api/mod/command      (single command, botName camelCase)
 *   POST /api/mod/batch        (chunked max 10 commands/request)
 *   POST /api/mod/bot/start    (start bot remotely)
 *   POST /api/mod/bot/stop     (stop bot remotely)
 *   GET  /api/mod/events       (SSE live stream, falls back to /state polling)
 */
public final class BotApiClient {
    private static final int BATCH_CHUNK_MAX = 10;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(12))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final ScheduledExecutorService POLLER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "TouchSmp-StatePoller");
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean STREAM_WANTED = new AtomicBoolean(false);
    private static volatile boolean streamConnected = false;
    private static volatile Thread streamThread = null;
    private static volatile InputStream activeStreamBody = null;
    private static volatile long lastPollMs = 0L;
    private static volatile boolean pollStarted = false;

    private BotApiClient() {
    }

    public static boolean isStreamConnected() {
        return streamConnected;
    }

    public static boolean isStreamWanted() {
        return STREAM_WANTED.get();
    }

    public static void ensurePollerRunning() {
        if (pollStarted) return;
        pollStarted = true;
        POLLER.scheduleWithFixedDelay(() -> {
            try {
                ClientConfig cfg = ClientConfig.get();
                if (cfg.transportMode != ClientConfig.TRANSPORT_API) return;
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc == null || mc.player == null) return;
                if (cfg.apiKey == null || cfg.apiKey.isBlank()) return;
                BotState.BotSnapshot primary = BotState.get(cfg.primaryBot);
                long intervalMs = (streamConnected ? 18_000L :
                        (primary.alive ? cfg.pollIntervalAliveSec * 1000L : cfg.pollIntervalIdleSec * 1000L));
                long now = System.currentTimeMillis();
                if (now - lastPollMs >= intervalMs) {
                    lastPollMs = now;
                    fetchState(mc, cfg.primaryBot, false);
                    if (cfg.secondaryBot != null && !cfg.secondaryBot.isBlank()) {
                        fetchState(mc, cfg.secondaryBot, false);
                    }
                }
            } catch (Exception ignored) {
            }
        }, 3, 3, TimeUnit.SECONDS);
    }

    public static void shutdown() {
        stopLiveStream();
        POLLER.shutdownNow();
    }

    private static URI resolveUri(String endpointPath) {
        String base = ClientConfig.get().apiBaseUrl;
        if (base == null) return null;
        base = base.trim();
        if (!base.startsWith("http://") && !base.startsWith("https://")) return null;
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String ep = endpointPath.startsWith("/") ? endpointPath : "/" + endpointPath;
        try {
            return URI.create(base + ep);
        } catch (Exception e) {
            return null;
        }
    }

    private static void applyAuth(HttpRequest.Builder builder, boolean jsonBody) {
        String key = ClientConfig.get().apiKey == null ? "" : ClientConfig.get().apiKey.trim();
        if (!key.isEmpty()) {
            builder.header("Authorization", "Bearer " + key);
            builder.header("X-Mod-Key", key);
        }
        builder.header("User-Agent", "TouchSmpBotBridge-Client/" + TouchSmpClientMod.MOD_VERSION + " (" + McCompat.MC_VERSION + ")");
        if (jsonBody) {
            builder.header("Content-Type", "application/json; charset=utf-8");
        }
    }

    private static String getSender(MinecraftClient mc) {
        if (mc == null || mc.player == null) return "Player";
        String norm = BotState.normalizeApiSender(mc.player.getGameProfile().getName());
        return norm.isEmpty() ? "Player" : norm;
    }

    private static Duration timeout() {
        return Duration.ofSeconds(Math.max(10, ClientConfig.get().requestTimeoutSec));
    }

    public static void sendPing(MinecraftClient mc, boolean notify) {
        URI uri = resolveUri(ClientConfig.get().endpointPing);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§e[API] Đang đánh thức & ping Render...");
        BotState.connectionState = BotState.CONN_SLEEPING;
        HttpRequest req = HttpRequest.newBuilder(uri).timeout(timeout()).GET().build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    long ms = System.currentTimeMillis() - start;
                    if (err != null) {
                        BotState.connectionState = BotState.CONN_SLEEPING;
                        BotState.lastStatusMessage = "Timeout / Render ngủ";
                        if (notify) notify(mc, "§c[API] Không kết nối được (Render có thể đang ngủ ~40s).");
                        return;
                    }
                    BotState.lastApiLatencyMs = ms;
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        if (!streamConnected) BotState.connectionState = BotState.CONN_API;
                        BotState.lastStatusMessage = "Ping " + ms + "ms";
                        if (notify) notify(mc, "§a[API] Render đã thức! §e" + ms + "ms");
                    } else {
                        if (notify) notify(mc, "§e[API] Ping HTTP " + resp.statusCode() + " (" + ms + "ms)");
                    }
                });
    }

    public static void sendHandshake(MinecraftClient mc, boolean notify) {
        URI uri = resolveUri(ClientConfig.get().endpointHandshake);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("modName", ClientConfig.get().authModName);
        body.addProperty("modVersion", TouchSmpClientMod.MOD_VERSION);
        body.addProperty("clientPlatform", "fabric");
        body.addProperty("minecraftVersion", McCompat.MC_VERSION);
        body.addProperty("sender", getSender(mc));
        body.addProperty("botName", ClientConfig.get().primaryBot);

        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§e[API] Đang bắt tay API v2...");
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, ClientConfig.get().primaryBot, notify, start, true));
    }

    public static void fetchState(MinecraftClient mc, String botName, boolean notify) {
        String bName = (botName == null || botName.isBlank()) ? ClientConfig.get().primaryBot : botName.trim();
        String encoded = URLEncoder.encode(bName, StandardCharsets.UTF_8);
        URI uri = resolveUri(ClientConfig.get().endpointState + "?bot=" + encoded);
        if (uri == null) return;
        long start = System.currentTimeMillis();
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout()).GET();
        applyAuth(b, false);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, bName, notify, start, false));
    }

    public static boolean sendCommand(MinecraftClient mc, String botName, String command, boolean notify) {
        URI uri = resolveUri(ClientConfig.get().endpointCommand);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return false;
        }
        String target = (botName == null || botName.isBlank()) ? ClientConfig.get().primaryBot : botName.trim();
        JsonObject body = new JsonObject();
        body.addProperty("botName", target);
        body.addProperty("command", command);
        body.addProperty("sender", getSender(mc));
        body.addProperty("modVersion", TouchSmpClientMod.MOD_VERSION);

        BotState.get(target).lastCmd = command;
        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§b[API -> " + target + "] §e" + command);
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, target, notify, start, false));
        return true;
    }

    /**
     * Splits commands into chunks of max 10 items per BACKEND_CONTRACT.md.
     */
    public static void sendBatch(MinecraftClient mc, List<String[]> botAndCmdPairs, boolean notify) {
        if (botAndCmdPairs == null || botAndCmdPairs.isEmpty()) return;
        URI uri = resolveUri(ClientConfig.get().endpointBatch);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        String sender = getSender(mc);
        for (int i = 0; i < botAndCmdPairs.size(); i += BATCH_CHUNK_MAX) {
            int end = Math.min(i + BATCH_CHUNK_MAX, botAndCmdPairs.size());
            JsonArray arr = new JsonArray();
            String firstBot = ClientConfig.get().primaryBot;
            for (int j = i; j < end; j++) {
                String[] pair = botAndCmdPairs.get(j);
                String target = (pair[0] == null || pair[0].isBlank()) ? ClientConfig.get().primaryBot : pair[0].trim();
                if (j == i) firstBot = target;
                JsonObject item = new JsonObject();
                item.addProperty("botName", target);
                item.addProperty("command", pair[1]);
                item.addProperty("sender", sender);
                arr.add(item);
                BotState.get(target).lastCmd = pair[1];
            }
            JsonObject body = new JsonObject();
            body.add("commands", arr);
            body.addProperty("sender", sender);
            body.addProperty("botName", firstBot);
            long start = System.currentTimeMillis();
            if (notify && i == 0) {
                notify(mc, "§b[API Gộp] §aĐang gửi " + botAndCmdPairs.size() + " lệnh (tối đa 10/lần)...");
            }
            String refBot = firstBot;
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            applyAuth(b, true);
            HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> handleResponse(mc, resp, err, refBot, notify, start, false));
        }
    }

    public static void sendPower(MinecraftClient mc, String botName, boolean startBot) {
        String ep = startBot ? ClientConfig.get().endpointStart : ClientConfig.get().endpointStop;
        URI uri = resolveUri(ep);
        if (uri == null) {
            notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        String target = (botName == null || botName.isBlank()) ? ClientConfig.get().primaryBot : botName.trim();
        JsonObject body = new JsonObject();
        body.addProperty("botName", target);
        body.addProperty("sender", getSender(mc));
        long start = System.currentTimeMillis();
        notify(mc, startBot ? "§a[API] Đang bật Bot §f" + target + "§a..." : "§c[API] Đang tắt Bot §f" + target + "§c...");
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, target, true, start, false));
    }

    // ---- Extended API v2.2 Endpoints (inventory, players, pos, health, chat, action) ----

    public static void fetchInventory(MinecraftClient mc) {
        fetchInfo(mc, ClientConfig.get().endpointInventory, "Túi đồ & Giáp");
    }

    public static void fetchPlayers(MinecraftClient mc) {
        fetchInfo(mc, ClientConfig.get().endpointPlayers, "Người chơi");
    }

    public static void fetchPos(MinecraftClient mc) {
        fetchInfo(mc, ClientConfig.get().endpointPos, "Tọa độ & Hướng");
    }

    public static void fetchHealth(MinecraftClient mc) {
        fetchInfo(mc, ClientConfig.get().endpointHealth, "Sức khỏe Bot");
    }

    private static void fetchInfo(MinecraftClient mc, String endpoint, String label) {
        String target = ClientConfig.get().primaryBot;
        String enc = URLEncoder.encode(target, StandardCharsets.UTF_8);
        URI uri = resolveUri(endpoint + "?bot=" + enc);
        if (uri == null) {
            notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout()).GET();
        applyAuth(b, false);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    if (err != null) {
                        notify(mc, "§c[API] Lỗi kết nối " + endpoint);
                        return;
                    }
                    if (resp.statusCode() == 404) {
                        notify(mc, "§e[API] Backend chưa bật " + endpoint + " (chờ deploy b-tver).");
                        return;
                    }
                    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        notify(mc, "§c[API] HTTP " + resp.statusCode() + " tại " + endpoint);
                        return;
                    }
                    String body = resp.body() == null ? "" : resp.body();
                    parsePayload(mc, body, target, false, -1L, false);
                    String msg = extractString(body, "message");
                    if (msg.isEmpty()) msg = extractString(body, "summary");
                    if (msg.isEmpty()) msg = body.length() > 160 ? body.substring(0, 160) + "..." : body;
                    notify(mc, "§b[" + label + "] §f" + msg);
                });
    }

    public static void sendQuickChat(MinecraftClient mc, String message) {
        URI uri = resolveUri(ClientConfig.get().endpointChat);
        if (uri == null || message == null || message.isBlank()) return;
        String target = ClientConfig.get().primaryBot;
        JsonObject body = new JsonObject();
        body.addProperty("botName", target);
        body.addProperty("sender", getSender(mc));
        body.addProperty("message", message.trim());
        body.addProperty("text", message.trim());
        long start = System.currentTimeMillis();
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    if (resp != null && resp.statusCode() == 404) {
                        sendCommand(mc, target, ClientConfig.get().cmd("chat") + " " + message.trim(), true);
                        return;
                    }
                    handleResponse(mc, resp, err, target, true, start, false);
                });
    }

    public static void sendAction(MinecraftClient mc, String action, JsonObject params) {
        URI uri = resolveUri(ClientConfig.get().endpointAction);
        if (uri == null || action == null || action.isBlank()) return;
        String target = ClientConfig.get().primaryBot;
        JsonObject body = new JsonObject();
        body.addProperty("botName", target);
        body.addProperty("sender", getSender(mc));
        body.addProperty("action", action.trim());
        if (params != null) body.add("params", params);
        long start = System.currentTimeMillis();
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, target, true, start, false));
    }

    public static synchronized void startLiveStream(MinecraftClient mc) {
        if (!ClientConfig.get().liveStreamEnabled || ClientConfig.get().transportMode != ClientConfig.TRANSPORT_API) {
            return;
        }
        if (ClientConfig.get().apiKey == null || ClientConfig.get().apiKey.isBlank()) {
            return;
        }
        if (STREAM_WANTED.get() && streamThread != null && streamThread.isAlive()) {
            return;
        }
        URI uri = resolveUri(ClientConfig.get().endpointEvents);
        if (uri == null) {
            notify(mc, "§c[Live] URL API không hợp lệ!");
            return;
        }
        STREAM_WANTED.set(true);
        streamThread = new Thread(() -> runStreamLoop(mc, uri), "TouchSmp-SSE");
        streamThread.setDaemon(true);
        streamThread.start();
    }

    public static synchronized void stopLiveStream() {
        STREAM_WANTED.set(false);
        streamConnected = false;
        if (BotState.connectionState == BotState.CONN_LIVE) {
            BotState.connectionState = BotState.CONN_API;
        }
        InputStream in = activeStreamBody;
        activeStreamBody = null;
        if (in != null) {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
        Thread t = streamThread;
        streamThread = null;
        if (t != null) t.interrupt();
    }

    private static void runStreamLoop(MinecraftClient mc, URI uri) {
        int backoffMs = 2000;
        while (STREAM_WANTED.get()) {
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(30))
                        .header("Accept", "text/event-stream")
                        .GET();
                applyAuth(b, false);
                HttpResponse<InputStream> resp = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
                int code = resp.statusCode();
                if (code == 401 || code == 403) {
                    notify(mc, "§c[Live] Sai MOD_API_KEY (HTTP " + code + ") - Đã dừng Live.");
                    STREAM_WANTED.set(false);
                    streamConnected = false;
                    BotState.connectionState = BotState.CONN_OFF;
                    return;
                }
                if (code == 503 || code == 404) {
                    streamConnected = false;
                    BotState.connectionState = BotState.CONN_API;
                    BotState.lastStatusMessage = "SSE HTTP " + code + " -> Polling";
                    Thread.sleep(25_000L);
                    continue;
                }
                if (code < 200 || code >= 300) {
                    streamConnected = false;
                    Thread.sleep(backoffMs);
                    backoffMs = Math.min(backoffMs * 2, 20_000);
                    continue;
                }
                streamConnected = true;
                BotState.connectionState = BotState.CONN_LIVE;
                backoffMs = 2000;
                activeStreamBody = resp.body();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
                    String line;
                    StringBuilder dataBuf = new StringBuilder();
                    while (STREAM_WANTED.get() && (line = reader.readLine()) != null) {
                        if (line.startsWith("data:")) {
                            if (dataBuf.length() > 0) dataBuf.append('\n');
                            dataBuf.append(line.substring(5).trim());
                        } else if (line.isEmpty() && dataBuf.length() > 0) {
                            String payload = dataBuf.toString();
                            dataBuf.setLength(0);
                            parsePayload(mc, payload, ClientConfig.get().primaryBot, false, -1L, false);
                        }
                    }
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                streamConnected = false;
                if (STREAM_WANTED.get()) {
                    try {
                        Thread.sleep(backoffMs);
                    } catch (InterruptedException ie) {
                        return;
                    }
                    backoffMs = Math.min(backoffMs * 2, 20_000);
                }
            } finally {
                activeStreamBody = null;
                streamConnected = false;
            }
        }
    }

    private static void handleResponse(MinecraftClient mc, HttpResponse<String> resp, Throwable err,
                                       String botLabel, boolean notify, long startMs, boolean isHandshake) {
        long ms = System.currentTimeMillis() - startMs;
        if (err != null) {
            BotState.connectionState = BotState.CONN_SLEEPING;
            BotState.lastStatusMessage = "Không phản hồi / Render ngủ";
            if (notify) notify(mc, "§c[API] Không kết nối được tới server Bot (Render có thể đang ngủ).");
            return;
        }
        BotState.lastApiLatencyMs = ms;
        int code = resp.statusCode();
        String body = resp.body() == null ? "" : resp.body();
        if (code == 401 || code == 403) {
            BotState.connectionState = BotState.CONN_OFF;
            BotState.lastStatusMessage = "Sai API Key (HTTP " + code + ")";
            if (notify) notify(mc, "§c[API] Sai MOD_API_KEY (HTTP " + code + ")!");
            return;
        }
        if (code == 429) {
            if (notify) notify(mc, "§e[API] Gửi quá nhanh (HTTP 429). Chờ một nhịp!");
            return;
        }
        if (code < 200 || code >= 300) {
            String errMsg = extractString(body, "error");
            if (notify) {
                notify(mc, "§c[API] Lỗi HTTP " + code + (errMsg.isEmpty() ? "" : ": " + errMsg));
            }
            return;
        }
        if (!streamConnected) BotState.connectionState = BotState.CONN_API;
        parsePayload(mc, body, botLabel, notify, ms, isHandshake);
    }

    private static void parsePayload(MinecraftClient mc, String raw, String fallbackBot,
                                     boolean notify, long latencyMs, boolean isHandshake) {
        if (raw == null || raw.isBlank()) return;
        try {
            JsonElement rootEl = JsonParser.parseString(raw);
            if (!rootEl.isJsonObject()) return;
            JsonObject root = rootEl.getAsJsonObject();

            if (root.has("bots") && root.get("bots").isJsonArray()) {
                List<String> bots = new ArrayList<>();
                for (JsonElement el : root.getAsJsonArray("bots")) {
                    if (el.isJsonPrimitive()) {
                        bots.add(el.getAsString());
                    } else if (el.isJsonObject()) {
                        JsonObject bo = el.getAsJsonObject();
                        String bn = firstString(bo, "botName", "name", "username", "bot_username");
                        if (!bn.isEmpty()) {
                            bots.add(bn);
                            applyBotObject(bo, bn);
                        }
                    }
                }
                if (!bots.isEmpty()) BotState.knownOnlineBots = bots;
            }
            if (root.has("owners") && root.get("owners").isJsonArray()) {
                List<String> owners = new ArrayList<>();
                for (JsonElement el : root.getAsJsonArray("owners")) {
                    if (el.isJsonPrimitive()) owners.add(el.getAsString());
                }
                BotState.knownOwners = owners;
            }

            if (root.has("state") && root.get("state").isJsonObject()) {
                JsonObject st = root.getAsJsonObject("state");
                String b = firstString(st, "botName", "bot", "username", "bot_username");
                applyBotObject(st, b.isEmpty() ? fallbackBot : b);
            } else if (root.has("bot") && root.get("bot").isJsonObject()) {
                JsonObject bo = root.getAsJsonObject("bot");
                String b = firstString(bo, "botName", "name", "username", "bot_username");
                applyBotObject(bo, b.isEmpty() ? fallbackBot : b);
            } else {
                String b = firstString(root, "botName", "username", "bot_username");
                applyBotObject(root, b.isEmpty() ? fallbackBot : b);
            }

            if (isHandshake && notify) {
                BotState.BotSnapshot s = BotState.get(fallbackBot);
                String stText = s.alive ? "§aOnline" : "§eOffline";
                notify(mc, "§a[API v2] Bắt tay OK! §e" + latencyMs + "ms §7| Bot: §f" + fallbackBot + " " + stText);
            } else if (notify) {
                String msg = firstString(root, "message", "reply", "summary", "text");
                if (!msg.isEmpty()) {
                    notify(mc, "§b[" + fallbackBot + "] §f" + msg);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void applyBotObject(JsonObject o, String botName) {
        BotState.BotSnapshot s = BotState.get(botName);
        s.name = botName;
        boolean updated = false;

        if (hasPrim(o, "alive")) { s.alive = o.get("alive").getAsBoolean(); updated = true; }
        else if (hasPrim(o, "online")) { s.alive = o.get("online").getAsBoolean(); updated = true; }
        else if (hasPrim(o, "running")) { s.alive = o.get("running").getAsBoolean(); updated = true; }

        if (hasNum(o, "hp") || hasNum(o, "health")) {
            float newHp = hasNum(o, "hp") ? o.get("hp").getAsFloat() : o.get("health").getAsFloat();
            if (s.hp >= 0f && newHp < s.hp - 0.5f) s.lastDamagedMs = System.currentTimeMillis();
            s.prevHp = s.hp;
            s.hp = newHp;
            s.alive = newHp > 0f || s.alive;
            updated = true;
        }
        if (hasNum(o, "maxHp")) s.maxHp = o.get("maxHp").getAsFloat();
        else if (hasNum(o, "max_hp")) s.maxHp = o.get("max_hp").getAsFloat();

        if (hasNum(o, "food")) s.food = o.get("food").getAsInt();
        if (hasNum(o, "oxygen")) s.oxygen = o.get("oxygen").getAsInt();
        if (hasNum(o, "totemCount")) s.totemCount = o.get("totemCount").getAsInt();
        else if (hasNum(o, "totems")) s.totemCount = o.get("totems").getAsInt();
        else if (hasNum(o, "totem_count")) s.totemCount = o.get("totem_count").getAsInt();
        else if (hasNum(o, "totem")) s.totemCount = o.get("totem").getAsInt();

        if (hasNum(o, "gappleCount")) s.gappleCount = o.get("gappleCount").getAsInt();
        if (hasNum(o, "waterBuckets")) s.waterBuckets = o.get("waterBuckets").getAsInt();
        if (hasNum(o, "pearls")) s.pearls = o.get("pearls").getAsInt();
        if (hasNum(o, "crystals")) s.crystals = o.get("crystals").getAsInt();
        if (hasNum(o, "obsidian")) s.obsidian = o.get("obsidian").getAsInt();
        if (hasNum(o, "blocks")) s.blocks = o.get("blocks").getAsInt();
        if (hasNum(o, "emptySlots")) s.emptySlots = o.get("emptySlots").getAsInt();
        if (hasNum(o, "armorCount")) s.armorCount = o.get("armorCount").getAsInt();
        if (hasNum(o, "pingMs")) s.pingMs = o.get("pingMs").getAsInt();
        else if (hasNum(o, "ping")) s.pingMs = o.get("ping").getAsInt();

        String held = firstString(o, "heldItem", "held");
        if (!held.isEmpty()) s.heldItem = held;
        String dim = firstString(o, "dimension", "dim");
        if (!dim.isEmpty()) s.dimension = dim;

        if (hasNum(o, "x")) s.x = o.get("x").getAsDouble();
        if (hasNum(o, "y")) s.y = o.get("y").getAsDouble();
        if (hasNum(o, "z")) s.z = o.get("z").getAsDouble();

        if (hasPrim(o, "pvpMode")) s.pvpMode = o.get("pvpMode").getAsBoolean();
        else if (hasPrim(o, "pvpEnabled")) s.pvpMode = o.get("pvpEnabled").getAsBoolean();
        else if (hasPrim(o, "pvp_enabled")) s.pvpMode = o.get("pvp_enabled").getAsBoolean();
        else if (hasPrim(o, "pvp")) s.pvpMode = o.get("pvp").getAsBoolean();

        String style = firstString(o, "pvpStyle", "pvp_style");
        if (!style.isEmpty()) s.pvpStyle = style;

        String hunt = firstString(o, "huntTarget");
        if (o.has("huntTarget")) s.huntTarget = hunt;
        String guard = firstString(o, "bodyguardTarget");
        if (o.has("bodyguardTarget")) {
            s.bodyguardTarget = guard;
            s.guardEnabled = !guard.isEmpty();
        }

        if (o.has("activeTask") && o.get("activeTask").isJsonObject()) {
            String sum = firstString(o.getAsJsonObject("activeTask"), "summary", "name", "type");
            s.activeTaskSummary = sum;
        }

        if (o.has("pvpSkills") && o.get("pvpSkills").isJsonObject()) {
            JsonObject sk = o.getAsJsonObject("pvpSkills");
            if (hasPrim(sk, "crystal")) s.skillCrystal = sk.get("crystal").getAsBoolean();
            if (hasPrim(sk, "pearl")) s.skillPearl = sk.get("pearl").getAsBoolean();
            if (hasPrim(sk, "ninja")) s.skillNinja = sk.get("ninja").getAsBoolean();
            if (hasPrim(sk, "bow")) s.skillBow = sk.get("bow").getAsBoolean();
            else if (hasPrim(sk, "cung")) s.skillBow = sk.get("cung").getAsBoolean();
            if (hasPrim(sk, "mace")) s.skillMace = sk.get("mace").getAsBoolean();
            if (hasPrim(sk, "cobweb")) s.skillCobweb = sk.get("cobweb").getAsBoolean();
        }

        if (hasPrim(o, "langthang")) s.settingWander = o.get("langthang").getAsBoolean();
        if (hasPrim(o, "danhquai")) s.settingAttackMob = o.get("danhquai").getAsBoolean();
        if (hasPrim(o, "ruongspawn")) s.settingSpawnChest = o.get("ruongspawn").getAsBoolean();

        if (updated) {
            s.lastUpdateMs = System.currentTimeMillis();
        }
    }

    private static boolean hasPrim(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive();
    }

    private static boolean hasNum(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isNumber();
    }

    private static String firstString(JsonObject o, String... keys) {
        for (String k : keys) {
            if (o.has(k) && o.get(k).isJsonPrimitive()) {
                return o.get(k).getAsString();
            }
        }
        return "";
    }

    private static String extractString(String raw, String key) {
        try {
            JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
            return firstString(o, key);
        } catch (Exception e) {
            return "";
        }
    }

    private static void notify(MinecraftClient mc, String msg) {
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal(msg), false);
            }
        });
    }
}
