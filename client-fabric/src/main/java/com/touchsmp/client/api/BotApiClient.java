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
    private static final java.util.concurrent.ConcurrentHashMap<String, AtomicBoolean> POLL_LOCKS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean streamConnected = false;
    private static volatile Thread streamThread = null;
    private static volatile InputStream activeStreamBody = null;
    private static volatile long lastPollMs = 0L;
    private static volatile boolean pollStarted = false;

    private static void setConnState(String botName, int state) {
        BotState.BotSnapshot s = BotState.get(botName);
        s.connectionState = state;
        String active = ClientConfig.get().getActiveProfile().name;
        if (active != null && active.equalsIgnoreCase(botName == null ? "" : botName.trim())) {
            BotState.connectionState = state;
        }
    }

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
                ClientConfig.BotProfile active = cfg.getActiveProfile();
                BotState.BotSnapshot primary = BotState.get(active.name);
                List<ClientConfig.BotProfile> allBots = cfg.getBots();
                long baseInterval = (streamConnected ? 18_000L :
                        (primary.alive ? cfg.pollIntervalAliveSec * 1000L : cfg.pollIntervalIdleSec * 1000L));
                // Scale slightly if many bots are configured so we never spam backends
                long intervalMs = allBots.size() > 4 ? Math.max(baseInterval, allBots.size() * 3500L) : baseInterval;
                long now = System.currentTimeMillis();
                if (now - lastPollMs >= intervalMs) {
                    lastPollMs = now;
                    int polled = 0;
                    for (ClientConfig.BotProfile bp : allBots) {
                        if (bp == null || !bp.enabled || bp.name.isBlank()) continue;
                        if (cfg.resolveEffectiveApiKey(bp).isEmpty()) continue;
                        BotState.BotSnapshot snap = BotState.get(bp.name);
                        if (snap.instanceMismatch) continue; // stop polling misrouted bot until fixed
                        fetchState(mc, bp.name, false);
                        polled++;
                        if (polled >= 8) break;
                    }
                    if (polled == 0 && !cfg.resolveEffectiveApiKey(active).isEmpty()) {
                        fetchState(mc, active.name, false);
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

    private static URI resolveUri(ClientConfig.BotProfile profile, String endpointPath) {
        String base = ClientConfig.get().resolveBaseUrl(profile);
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

    private static void applyAuth(HttpRequest.Builder builder, ClientConfig.BotProfile profile, boolean jsonBody) {
        ClientConfig cfg = ClientConfig.get();
        String key = cfg.resolveEffectiveApiKey(profile);
        if (!key.isEmpty()) {
            builder.header("Authorization", "Bearer " + key);
            builder.header("X-Mod-Key", key);
        }
        if (profile != null && profile.hasInstance()) {
            builder.header("X-Bot-Instance", ClientConfig.normalizeInstance(profile.instance));
        }
        builder.header("Accept", "application/json");
        builder.header("User-Agent", "TouchSmpBotBridge-Client/" + TouchSmpClientMod.MOD_VERSION + " (" + McCompat.MC_VERSION + ")");
        if (jsonBody) {
            builder.header("Content-Type", "application/json; charset=utf-8");
        }
    }

    private static void attachBotIdentity(JsonObject body, ClientConfig.BotProfile profile, String targetName) {
        String name = (targetName != null && !targetName.isBlank())
                ? targetName.trim()
                : (profile != null ? profile.name : ClientConfig.get().primaryBot);
        body.addProperty("botName", name);
        body.addProperty("bot_name", name);
        if (profile != null && profile.id != null && !profile.id.isBlank()) {
            body.addProperty("botId", profile.id);
        }
        if (profile != null && profile.hasInstance()) {
            body.addProperty("instance", ClientConfig.normalizeInstance(profile.instance));
        }
    }

    private static String getSender(MinecraftClient mc) {
        if (mc == null || mc.player == null) return "Player";
        String norm = BotState.normalizeApiSender(mc.player.getGameProfile().getName());
        return norm.isEmpty() ? "Player" : norm;
    }

    private static Duration timeout(ClientConfig.BotProfile profile) {
        int sec = Math.max(10, ClientConfig.get().requestTimeoutSec);
        if (profile != null && !profile.isRender()) {
            sec = Math.min(sec, 15);
        }
        return Duration.ofSeconds(sec);
    }

    private static void addExcludeUnique(JsonArray arr, java.util.Set<String> seen, String raw) {
        if (raw == null || raw.isBlank()) return;
        String clean = raw.trim();
        if (clean.startsWith(".")) clean = clean.substring(1);
        if (clean.matches("^[A-Za-z0-9_]{3,16}$") && seen.add(clean.toLowerCase(java.util.Locale.ROOT))) {
            arr.add(clean);
        }
    }

    private static JsonArray buildExcludeUsernames(MinecraftClient mc, ClientConfig.BotProfile currentProfile) {
        JsonArray arr = new JsonArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (mc != null && mc.player != null) {
            addExcludeUnique(arr, seen, mc.player.getGameProfile().getName());
        }
        for (String online : TouchSmpClientMod.getOnlinePlayerNames(mc)) {
            addExcludeUnique(arr, seen, online);
        }
        String curId = currentProfile != null ? currentProfile.id : "";
        for (ClientConfig.BotProfile other : ClientConfig.get().getBots()) {
            if (other != null && !other.id.equalsIgnoreCase(curId)) {
                addExcludeUnique(arr, seen, other.name);
            }
        }
        for (String b : BotState.knownOnlineBots) {
            if (currentProfile != null && b.equalsIgnoreCase(currentProfile.name)) continue;
            addExcludeUnique(arr, seen, b);
        }
        return arr;
    }

    private static boolean isInstanceMismatch(String body) {
        if (body == null || body.isBlank()) return false;
        String lower = body.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("instance")
                || lower.contains("luồng")
                || lower.contains("luong")
                || lower.contains("wrong stream")
                || lower.contains("mismatch")
                || lower.contains("x-bot-instance")
                || lower.contains("not match")
                || lower.contains("không khớp");
    }

    private static String extractErrorReason(String body) {
        String e = extractString(body, "error");
        if (!e.isEmpty()) return e;
        String m = extractString(body, "message");
        if (!m.isEmpty()) return m;
        if (body == null || body.isBlank()) return "HTTP 409 conflict";
        String clip = body.trim().replaceAll("\\s+", " ");
        return clip.length() > 140 ? clip.substring(0, 140) + "..." : clip;
    }

    public static void sendPing(MinecraftClient mc, boolean notify) {
        sendPing(mc, ClientConfig.get().getActiveProfile(), notify);
    }

    public static void sendPing(MinecraftClient mc, ClientConfig.BotProfile profile, boolean notify) {
        ClientConfig.BotProfile bp = profile != null ? profile : ClientConfig.get().getActiveProfile();
        URI uri = resolveUri(bp, ClientConfig.get().endpointPing);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ cho " + bp.displayLabel() + "!");
            return;
        }
        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§e[API] Đang ping §f" + bp.displayLabel() + " §7(" + bp.hostOnly(ClientConfig.get().apiBaseUrl) + ")...");
        if (BotState.get(bp.name).connectionState != BotState.CONN_LIVE) {
            setConnState(bp.name, BotState.CONN_SLEEPING);
        }
        HttpRequest.Builder req = HttpRequest.newBuilder(uri).timeout(timeout(bp)).GET();
        applyAuth(req, bp, false);
        HTTP.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    long ms = System.currentTimeMillis() - start;
                    if (err != null) {
                        setConnState(bp.name, BotState.CONN_SLEEPING);
                        BotState.lastStatusMessage = "Timeout / Render ngủ";
                        if (notify) notify(mc, "§c[API] Không kết nối được " + bp.displayLabel() + " (Render có thể đang ngủ ~40s).");
                        return;
                    }
                    BotState.lastApiLatencyMs = ms;
                    if (resp.statusCode() == 409) {
                        BotState.BotSnapshot s = BotState.get(bp.name);
                        s.instanceMismatch = true;
                        s.instanceMismatchReason = extractErrorReason(resp.body());
                        setConnState(bp.name, BotState.CONN_MISMATCH);
                        if (notify) notify(mc, "§c[API 409] Sai luồng ở §e" + bp.displayLabel() + "§c: §f" + s.instanceMismatchReason);
                        return;
                    }
                    if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                        BotState.get(bp.name).instanceMismatch = false;
                        if (BotState.get(bp.name).connectionState != BotState.CONN_LIVE) {
                            setConnState(bp.name, BotState.CONN_API);
                        }
                        BotState.lastStatusMessage = "Ping " + ms + "ms";
                        if (notify) notify(mc, "§a[API] §f" + bp.displayLabel() + " §ađã phản hồi! §e" + ms + "ms");
                    } else {
                        if (notify) notify(mc, "§e[API] Ping HTTP " + resp.statusCode() + " (" + ms + "ms)");
                    }
                });
    }

    public static void sendHandshake(MinecraftClient mc, boolean notify) {
        sendHandshake(mc, ClientConfig.get().getActiveProfile(), notify);
    }

    public static void sendHandshake(MinecraftClient mc, ClientConfig.BotProfile profile, boolean notify) {
        ClientConfig.BotProfile bp = profile != null ? profile : ClientConfig.get().getActiveProfile();
        URI uri = resolveUri(bp, ClientConfig.get().endpointHandshake);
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
        attachBotIdentity(body, bp, bp.name);

        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§e[API] Đang bắt tay với §f" + bp.displayLabel() + "§e...");
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, bp, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, bp, bp.name, notify, start, true));
    }

    public static void fetchBotsList(MinecraftClient mc, ClientConfig.BotProfile profile, boolean notify) {
        ClientConfig.BotProfile bp = profile != null ? profile : ClientConfig.get().getActiveProfile();
        URI uri = resolveUri(bp, ClientConfig.get().endpointBots);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp)).GET();
        applyAuth(b, bp, false);
        if (notify) notify(mc, "§e[API] Đang tải danh sách bot từ §f" + bp.hostOnly(ClientConfig.get().apiBaseUrl) + " " + bp.instanceBadge() + "§e...");
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    if (err != null) {
                        if (notify) notify(mc, "§c[API] Không lấy được /api/mod/bots.");
                        return;
                    }
                    int code = resp.statusCode();
                    if (code == 409) {
                        String reason = extractErrorReason(resp.body());
                        BotState.BotSnapshot s = BotState.get(bp.name);
                        s.instanceMismatch = true;
                        s.instanceMismatchReason = reason;
                        setConnState(bp.name, BotState.CONN_MISMATCH);
                        if (notify) notify(mc, "§c[API 409] Sai luồng " + bp.displayLabel() + ": " + reason);
                        return;
                    }
                    if (code < 200 || code >= 300) {
                        if (notify) notify(mc, "§c[API] /api/mod/bots HTTP " + code);
                        return;
                    }
                    String body = resp.body() == null ? "" : resp.body();
                    List<String> parsedBots = parseBotsFromResponse(body);
                    parsePayload(mc, body, bp.name, false, -1L, false);
                    int added = ClientConfig.get().discoverBots(parsedBots, bp);
                    if (notify) {
                        notify(mc, "§a[Sync Bots] Tìm thấy §f" + parsedBots.size()
                                + " §abot (thêm mới §e" + added + "§a). Mở lại tab Chọn Bot để xem!");
                    }
                });
    }

    private static List<String> parseBotsFromResponse(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (!el.isJsonObject()) return out;
            JsonObject root = el.getAsJsonObject();
            if (root.has("bots") && root.get("bots").isJsonArray()) {
                for (JsonElement item : root.getAsJsonArray("bots")) {
                    if (item.isJsonPrimitive()) {
                        String n = item.getAsString().trim();
                        if (!n.isEmpty()) out.add(n);
                    } else if (item.isJsonObject()) {
                        String bn = firstString(item.getAsJsonObject(), "botName", "name", "username", "bot_username");
                        if (!bn.isEmpty()) out.add(bn.trim());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void fetchState(MinecraftClient mc, String botName, boolean notify) {
        ClientConfig.BotProfile bp = ClientConfig.get().getProfile(botName);
        String bName = bp.name;
        String lockKey = bName.toLowerCase(java.util.Locale.ROOT);
        AtomicBoolean lock = POLL_LOCKS.computeIfAbsent(lockKey, k -> new AtomicBoolean(false));
        if (!notify && !lock.compareAndSet(false, true)) {
            return; // skip duplicate background poll while previous poll is still in flight
        }
        try {
            String encoded = URLEncoder.encode(bName, StandardCharsets.UTF_8);
            URI uri = resolveUri(bp, ClientConfig.get().endpointState + "?bot=" + encoded);
            if (uri == null) {
                if (!notify) lock.set(false);
                return;
            }
            long start = System.currentTimeMillis();
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp)).GET();
            applyAuth(b, bp, false);
            HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> {
                        if (!notify) lock.set(false);
                        handleResponse(mc, resp, err, bp, bName, notify, start, false);
                    });
        } catch (Exception e) {
            if (!notify) lock.set(false);
            if (notify) notify(mc, "§c[API] Lỗi tạo request cho " + bp.displayLabel() + ": " + e.getMessage());
        }
    }

    public static boolean sendCommand(MinecraftClient mc, String botName, String command, boolean notify) {
        ClientConfig.BotProfile bp = ClientConfig.get().getProfile(botName);
        URI uri = resolveUri(bp, ClientConfig.get().endpointCommand);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ cho " + bp.displayLabel() + "!");
            return false;
        }
        String target = bp.name;
        JsonObject body = new JsonObject();
        attachBotIdentity(body, bp, target);
        body.addProperty("command", command);
        body.addProperty("sender", getSender(mc));
        body.addProperty("modVersion", TouchSmpClientMod.MOD_VERSION);

        BotState.BotSnapshot snap = BotState.get(target);
        snap.lastCmd = command;
        snap.lastInstance = bp.instance;
        long start = System.currentTimeMillis();
        if (notify) notify(mc, "§b[API -> " + bp.displayLabel() + "] §e" + command);
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, bp, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> handleResponse(mc, resp, err, bp, target, notify, start, false));
        return true;
    }

    /**
     * Groups commands by each bot's backend bucket AND bot name (URL + instance + key + bot)
     * so multi-backend squads and legacy single-bot backends both route every command to the exact target bot.
     */
    public static void sendBatch(MinecraftClient mc, List<String[]> botAndCmdPairs, boolean notify) {
        if (botAndCmdPairs == null || botAndCmdPairs.isEmpty()) return;
        ClientConfig cfg = ClientConfig.get();
        String sender = getSender(mc);

        java.util.Map<String, List<String[]>> buckets = new java.util.LinkedHashMap<>();
        java.util.Map<String, ClientConfig.BotProfile> bucketProfile = new java.util.LinkedHashMap<>();
        for (String[] pair : botAndCmdPairs) {
            ClientConfig.BotProfile bp = cfg.getProfile(pair[0]);
            String bKey = cfg.resolveBaseUrl(bp) + "|" + bp.instance + "|" + cfg.resolveEffectiveApiKey(bp)
                    + "|" + bp.name.toLowerCase(java.util.Locale.ROOT);
            buckets.computeIfAbsent(bKey, k -> new ArrayList<>()).add(new String[]{bp.name, pair[1], bp.id});
            bucketProfile.putIfAbsent(bKey, bp);
        }

        if (notify) {
            notify(mc, "§b[API Gộp] §aĐang gửi " + botAndCmdPairs.size() + " lệnh tới " + buckets.size() + " nhóm bot...");
        }

        for (java.util.Map.Entry<String, List<String[]>> entry : buckets.entrySet()) {
            ClientConfig.BotProfile bp = bucketProfile.get(entry.getKey());
            URI uri = resolveUri(bp, cfg.endpointBatch);
            if (uri == null) {
                if (notify) notify(mc, "§c[API] URL không hợp lệ cho " + bp.displayLabel() + "!");
                continue;
            }
            List<String[]> list = entry.getValue();
            for (int i = 0; i < list.size(); i += BATCH_CHUNK_MAX) {
                int end = Math.min(i + BATCH_CHUNK_MAX, list.size());
                JsonArray arr = new JsonArray();
                String firstBot = bp.name;
                for (int j = i; j < end; j++) {
                    String[] pair = list.get(j);
                    if (j == i) firstBot = pair[0];
                    String cmd = pair[1] == null ? "" : pair[1].trim();
                    if (cmd.isEmpty()) continue;
                    // b-tver /api/mod/batch expects an array of plain command strings (sanitizeCommandInput)
                    arr.add(cmd);
                    BotState.BotSnapshot sn = BotState.get(pair[0]);
                    sn.lastCmd = cmd;
                    sn.lastInstance = bp.instance;
                }
                if (arr.size() == 0) continue;
                JsonObject body = new JsonObject();
                body.add("commands", arr);
                body.addProperty("sender", sender);
                attachBotIdentity(body, bp, firstBot);
                long start = System.currentTimeMillis();
                String refBot = firstBot;
                HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
                applyAuth(b, bp, true);
                HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                        .whenComplete((resp, err) -> handleResponse(mc, resp, err, bp, refBot, notify, start, false));
            }
        }
    }

    public static void sendPower(MinecraftClient mc, String botName, boolean startBot) {
        sendPower(mc, botName, startBot, null);
    }

    public static void sendPower(MinecraftClient mc, String botName, boolean startBot, java.util.function.Consumer<Boolean> onDone) {
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile bp = cfg.getProfile(botName);
        String ep = startBot ? cfg.endpointStart : cfg.endpointStop;
        URI uri = resolveUri(bp, ep);
        if (uri == null) {
            notify(mc, "§c[API] URL không hợp lệ cho " + bp.displayLabel() + "!");
            if (onDone != null) onDone.accept(false);
            return;
        }
        String target = bp.name;
        JsonObject body = new JsonObject();
        attachBotIdentity(body, bp, target);
        body.addProperty("sender", getSender(mc));
        if (startBot) {
            boolean rand = bp.randomUsername != null ? bp.randomUsername : cfg.randomUsername;
            body.addProperty("random_username", rand);
            body.addProperty("custom_username", target);
            if (bp.version != null && !bp.version.isBlank()) {
                body.addProperty("version", bp.version.trim());
            }
            body.add("exclude_usernames", buildExcludeUsernames(mc, bp));
        }
        long start = System.currentTimeMillis();
        notify(mc, startBot
                ? "§a[API] Đang bật Bot §f" + bp.displayLabel() + "§a..."
                : "§c[API] Đang tắt Bot §f" + bp.displayLabel() + "§c...");
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, bp, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    boolean ok = err == null && resp != null && resp.statusCode() >= 200 && resp.statusCode() < 300;
                    handleResponse(mc, resp, err, bp, target, true, start, false);
                    if (onDone != null) onDone.accept(ok);
                });
    }

    /**
     * Calls POST /api/mod/bot/restart for the given bot profile.
     * Falls back cleanly to stop -> delayed start ONLY if stop succeeds.
     */
    public static void sendRestart(MinecraftClient mc, String botName) {
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile bp = cfg.getProfile(botName);
        URI uri = resolveUri(bp, cfg.endpointRestart);
        if (uri == null) {
            notify(mc, "§c[API] URL không hợp lệ cho " + bp.displayLabel() + "!");
            return;
        }
        String target = bp.name;
        JsonObject body = new JsonObject();
        attachBotIdentity(body, bp, target);
        body.addProperty("sender", getSender(mc));
        boolean rand = bp.randomUsername != null ? bp.randomUsername : cfg.randomUsername;
        body.addProperty("random_username", rand);
        body.addProperty("custom_username", target);
        if (bp.version != null && !bp.version.isBlank()) {
            body.addProperty("version", bp.version.trim());
        }
        body.add("exclude_usernames", buildExcludeUsernames(mc, bp));
        long start = System.currentTimeMillis();
        notify(mc, "§e[API] Đang khởi động lại Bot §f" + bp.displayLabel() + "§e...");
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        applyAuth(b, bp, true);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    if (resp != null && resp.statusCode() == 404) {
                        notify(mc, "§e[API] Backend chưa bật /bot/restart — đang gửi stop → start...");
                        sendPower(mc, target, false, ok -> {
                            if (ok) {
                                POLLER.schedule(() -> sendPower(mc, target, true), 3, TimeUnit.SECONDS);
                            } else {
                                notify(mc, "§c[Restart] Bước stop thất bại — đã hủy tự bật lại.");
                            }
                        });
                        return;
                    }
                    handleResponse(mc, resp, err, bp, target, true, start, false);
                });
    }

    /**
     * Dynamically fetches command definitions from GET /api/mod/commands.
     * Falls back gracefully to ClientConfig.commandsMap on HTTP 404 or network error.
     */
    public static void syncCommandsFromBackend(MinecraftClient mc, ClientConfig.BotProfile profile, boolean notify) {
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile bp = profile != null ? profile : cfg.getActiveProfile();
        String enc = URLEncoder.encode(bp.name, StandardCharsets.UTF_8);
        URI uri = resolveUri(bp, cfg.endpointCommands + "?bot=" + enc);
        if (uri == null) {
            if (notify) notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp)).GET();
        applyAuth(b, bp, false);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    int fallbackCount = cfg.commandsMap != null ? cfg.commandsMap.size() : ClientConfig.defaultCommandsMap().size();
                    if (err != null) {
                        if (notify) notify(mc, "§e[Sync Lệnh] Backend chưa phản hồi, dùng fallback §f" + fallbackCount + " §elệnh từ config.");
                        return;
                    }
                    int code = resp.statusCode();
                    if (code == 404 || code == 501) {
                        if (notify) notify(mc, "§e[Sync Lệnh] Backend chưa bật " + cfg.endpointCommands + " — dùng fallback §f" + fallbackCount + " §elệnh config.");
                        return;
                    }
                    if (code == 409) {
                        String reason = extractErrorReason(resp.body());
                        BotState.BotSnapshot s = BotState.get(bp.name);
                        s.instanceMismatch = true;
                        s.instanceMismatchReason = reason;
                        setConnState(bp.name, BotState.CONN_MISMATCH);
                        if (notify) notify(mc, "§c[API 409] Sai luồng ở §e" + bp.displayLabel() + "§c: §f" + reason);
                        return;
                    }
                    if (code < 200 || code >= 300) {
                        if (notify) notify(mc, "§e[Sync Lệnh] HTTP " + code + " — dùng fallback §f" + fallbackCount + " §elệnh config.");
                        return;
                    }
                    List<String> synced = parseCommandsList(resp.body());
                    if (!synced.isEmpty()) {
                        BotState.knownBackendCommands = synced;
                        BotState.lastCommandsSyncMs = System.currentTimeMillis();
                        if (notify) {
                            notify(mc, "§a[Sync Lệnh] Đã đồng bộ §f" + synced.size() + " §alệnh động từ §e" + bp.displayLabel() + "§a!");
                        }
                    } else if (notify) {
                        notify(mc, "§e[Sync Lệnh] Phản hồi rỗng — giữ fallback §f" + fallbackCount + " §elệnh config.");
                    }
                });
    }

    private static List<String> parseCommandsList(String raw) {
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

    private static void collectCommandNames(JsonElement el, java.util.Set<String> seen) {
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
            String direct = firstString(o, "command", "name", "cmd", "trigger");
            if (!direct.isEmpty() && direct.length() <= 48) {
                seen.add(direct.startsWith("!") ? direct : ("!" + direct));
            }
            if (o.has("commands")) collectCommandNames(o.get("commands"), seen);
            if (o.has("groups")) {
                JsonElement grp = o.get("groups");
                if (grp.isJsonArray()) {
                    collectCommandNames(grp, seen);
                } else if (grp.isJsonObject()) {
                    for (java.util.Map.Entry<String, JsonElement> e : grp.getAsJsonObject().entrySet()) {
                        collectCommandNames(e.getValue(), seen);
                    }
                }
            }
            if (o.has("items")) collectCommandNames(o.get("items"), seen);
            if (o.has("list")) collectCommandNames(o.get("list"), seen);
        }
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
        ClientConfig.BotProfile bp = ClientConfig.get().getActiveProfile();
        String target = bp.name;
        String enc = URLEncoder.encode(target, StandardCharsets.UTF_8);
        URI uri = resolveUri(bp, endpoint + "?bot=" + enc);
        if (uri == null) {
            notify(mc, "§c[API] URL không hợp lệ!");
            return;
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp)).GET();
        applyAuth(b, bp, false);
        HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .whenComplete((resp, err) -> {
                    if (err != null) {
                        notify(mc, "§c[API] Lỗi kết nối " + endpoint + " (" + bp.displayLabel() + ")");
                        return;
                    }
                    if (resp.statusCode() == 404) {
                        notify(mc, "§e[API] Backend chưa bật " + endpoint + " (chờ deploy b-tver).");
                        return;
                    }
                    if (resp.statusCode() == 409) {
                        String reason = extractErrorReason(resp.body());
                        if (isInstanceMismatch(resp.body())) {
                            BotState.BotSnapshot s = BotState.get(target);
                            s.instanceMismatch = true;
                            s.instanceMismatchReason = reason;
                            setConnState(target, BotState.CONN_MISMATCH);
                            notify(mc, "§c[API 409] Sai luồng ở §e" + bp.displayLabel() + "§c: §f" + reason);
                        } else {
                            notify(mc, "§e[API 409 • " + bp.displayLabel() + "] §f" + reason);
                        }
                        return;
                    }
                    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                        notify(mc, "§c[API] HTTP " + resp.statusCode() + " tại " + endpoint);
                        return;
                    }
                    BotState.get(target).instanceMismatch = false;
                    String body = resp.body() == null ? "" : resp.body();
                    parsePayload(mc, body, target, false, -1L, false);
                    String msg = extractString(body, "message");
                    if (msg.isEmpty()) msg = extractString(body, "summary");
                    if (msg.isEmpty()) msg = body.length() > 160 ? body.substring(0, 160) + "..." : body;
                    notify(mc, "§b[" + bp.displayLabel() + " • " + label + "] §f" + msg);
                });
    }

    public static void sendQuickChat(MinecraftClient mc, String message) {
        if (message == null || message.isBlank()) return;
        ClientConfig cfg = ClientConfig.get();
        String trimmed = message.trim();
        for (String t : cfg.activeTargets()) {
            ClientConfig.BotProfile bp = cfg.getProfile(t);
            URI uri = resolveUri(bp, cfg.endpointChat);
            if (uri == null) continue;
            String target = bp.name;
            JsonObject body = new JsonObject();
            attachBotIdentity(body, bp, target);
            body.addProperty("sender", getSender(mc));
            body.addProperty("message", trimmed);
            body.addProperty("text", trimmed);
            long start = System.currentTimeMillis();
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            applyAuth(b, bp, true);
            HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> {
                        if (resp != null && resp.statusCode() == 404) {
                            sendCommand(mc, target, cfg.cmd("chat") + " " + trimmed, true);
                            return;
                        }
                        handleResponse(mc, resp, err, bp, target, true, start, false);
                    });
        }
    }

    public static void sendAction(MinecraftClient mc, String action, JsonObject params) {
        if (action == null || action.isBlank()) return;
        ClientConfig cfg = ClientConfig.get();
        String trimmed = action.trim();
        for (String t : cfg.activeTargets()) {
            ClientConfig.BotProfile bp = cfg.getProfile(t);
            URI uri = resolveUri(bp, cfg.endpointAction);
            if (uri == null) continue;
            String target = bp.name;
            JsonObject body = new JsonObject();
            attachBotIdentity(body, bp, target);
            body.addProperty("sender", getSender(mc));
            body.addProperty("action", trimmed);
            if (params != null) body.add("params", params);
            long start = System.currentTimeMillis();
            HttpRequest.Builder b = HttpRequest.newBuilder(uri).timeout(timeout(bp))
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
            applyAuth(b, bp, true);
            HTTP.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .whenComplete((resp, err) -> handleResponse(mc, resp, err, bp, target, true, start, false));
        }
    }

    public static synchronized void restartLiveStream(MinecraftClient mc) {
        stopLiveStream();
        if (ClientConfig.get().liveStreamEnabled && ClientConfig.get().transportMode == ClientConfig.TRANSPORT_API) {
            startLiveStream(mc);
        }
    }

    public static synchronized void startLiveStream(MinecraftClient mc) {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.liveStreamEnabled || cfg.transportMode != ClientConfig.TRANSPORT_API) {
            return;
        }
        ClientConfig.BotProfile bp = cfg.getActiveProfile();
        if (cfg.resolveEffectiveApiKey(bp).isEmpty()) {
            return;
        }
        if (STREAM_WANTED.get() && streamThread != null && streamThread.isAlive()) {
            return;
        }
        String enc = URLEncoder.encode(bp.name, StandardCharsets.UTF_8);
        URI uri = resolveUri(bp, cfg.endpointEvents + "?bot=" + enc);
        if (uri == null) {
            notify(mc, "§c[Live] URL API không hợp lệ!");
            return;
        }
        STREAM_WANTED.set(true);
        streamThread = new Thread(() -> runStreamLoop(mc, bp, uri), "TouchSmp-SSE");
        streamThread.setDaemon(true);
        streamThread.start();
    }

    public static synchronized void stopLiveStream() {
        STREAM_WANTED.set(false);
        streamConnected = false;
        String activeName = ClientConfig.get().getActiveProfile().name;
        if (BotState.get(activeName).connectionState == BotState.CONN_LIVE) {
            setConnState(activeName, BotState.CONN_API);
        }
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

    private static void runStreamLoop(MinecraftClient mc, ClientConfig.BotProfile bp, URI uri) {
        int backoffMs = 2000;
        while (STREAM_WANTED.get()) {
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(30))
                        .header("Accept", "text/event-stream")
                        .GET();
                applyAuth(b, bp, false);
                HttpResponse<InputStream> resp = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
                int code = resp.statusCode();
                if (code == 401 || code == 403) {
                    notify(mc, "§c[Live] Sai MOD_API_KEY cho " + bp.displayLabel() + " (HTTP " + code + ") - Đã dừng Live.");
                    STREAM_WANTED.set(false);
                    streamConnected = false;
                    setConnState(bp.name, BotState.CONN_OFF);
                    return;
                }
                if (code == 409) {
                    BotState.BotSnapshot s = BotState.get(bp.name);
                    s.instanceMismatch = true;
                    setConnState(bp.name, BotState.CONN_MISMATCH);
                    notify(mc, "§c[Live 409] Sai luồng ở §e" + bp.displayLabel() + "§c - Đã dừng Live.");
                    STREAM_WANTED.set(false);
                    streamConnected = false;
                    return;
                }
                if (code == 503 || code == 404) {
                    streamConnected = false;
                    setConnState(bp.name, BotState.CONN_API);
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
                BotState.get(bp.name).instanceMismatch = false;
                setConnState(bp.name, BotState.CONN_LIVE);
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
                            parsePayload(mc, payload, bp.name, false, -1L, false);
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
                if (BotState.get(bp.name).connectionState == BotState.CONN_LIVE) {
                    setConnState(bp.name, BotState.CONN_API);
                }
            }
        }
    }

    private static void handleResponse(MinecraftClient mc, HttpResponse<String> resp, Throwable err,
                                       ClientConfig.BotProfile bp, String botLabel, boolean notify, long startMs, boolean isHandshake) {
        long ms = System.currentTimeMillis() - startMs;
        if (err != null) {
            setConnState(botLabel, BotState.CONN_SLEEPING);
            BotState.lastStatusMessage = "Không phản hồi / Render ngủ";
            if (notify) notify(mc, "§c[API] Không kết nối được tới " + bp.displayLabel() + " (Render có thể đang ngủ).");
            return;
        }
        BotState.lastApiLatencyMs = ms;
        int code = resp.statusCode();
        String body = resp.body() == null ? "" : resp.body();
        if (code == 401 || code == 403) {
            setConnState(botLabel, BotState.CONN_OFF);
            BotState.lastStatusMessage = "Sai API Key (HTTP " + code + ")";
            if (notify) notify(mc, "§c[API] Sai MOD_API_KEY cho §e" + bp.displayLabel() + " §c(HTTP " + code + ")!");
            return;
        }
        if (code == 409) {
            String reason = extractErrorReason(body);
            if (isInstanceMismatch(body)) {
                BotState.BotSnapshot s = BotState.get(botLabel);
                s.instanceMismatch = true;
                s.instanceMismatchReason = reason;
                setConnState(botLabel, BotState.CONN_MISMATCH);
                BotState.lastStatusMessage = "HTTP 409 sai luồng";
                if (notify) {
                    notify(mc, "§c[API 409] Sai luồng ở §e" + bp.displayLabel() + "§c: §f" + reason);
                }
            } else if (notify) {
                notify(mc, "§e[API 409 • " + bp.displayLabel() + "] §f" + reason);
            }
            return;
        }
        if (code == 429) {
            if (notify) notify(mc, "§e[API] Gửi quá nhanh (HTTP 429). Chờ một nhịp!");
            return;
        }
        if (code < 200 || code >= 300) {
            String errMsg = extractString(body, "error");
            if (notify) {
                notify(mc, "§c[API] Lỗi HTTP " + code + " (" + bp.displayLabel() + ")" + (errMsg.isEmpty() ? "" : ": " + errMsg));
            }
            return;
        }
        BotState.BotSnapshot s = BotState.get(botLabel);
        s.instanceMismatch = false;
        s.instanceMismatchReason = "";
        s.lastInstance = bp.instance;
        boolean isActiveBot = botLabel != null && botLabel.equalsIgnoreCase(ClientConfig.get().getActiveProfile().name);
        if (!streamConnected || !isActiveBot) {
            setConnState(botLabel, BotState.CONN_API);
        } else {
            setConnState(botLabel, BotState.CONN_LIVE);
        }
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
                boolean okFalse = root.has("ok") && root.get("ok").isJsonPrimitive() && !root.get("ok").getAsBoolean();
                if (okFalse) {
                    String errMsg = firstString(root, "error", "message");
                    notify(mc, "§c[" + fallbackBot + "] §f" + (errMsg.isEmpty() ? "Lệnh thất bại." : errMsg));
                } else {
                    String msg = firstString(root, "message", "reply", "summary", "text");
                    if (!msg.isEmpty()) {
                        notify(mc, "§b[" + fallbackBot + "] §f" + msg);
                    }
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
