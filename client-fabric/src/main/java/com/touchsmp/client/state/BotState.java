package com.touchsmp.client.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rich live telemetry synced from /api/mod/state, SSE /api/mod/events, and chat fallback parsing.
 */
public final class BotState {
    public static final class BotSnapshot {
        public volatile String name = "";
        public volatile boolean alive = false;
        public volatile float hp = -1f;
        public volatile float maxHp = 20f;
        public volatile float prevHp = -1f;
        public volatile int food = -1;
        public volatile int oxygen = -1;
        public volatile int totemCount = -1;
        public volatile int gappleCount = -1;
        public volatile int waterBuckets = -1;
        public volatile int pearls = -1;
        public volatile int crystals = -1;
        public volatile int obsidian = -1;
        public volatile int blocks = -1;
        public volatile int emptySlots = -1;
        public volatile int armorCount = -1;
        public volatile String heldItem = "";
        public volatile String dimension = "";
        public volatile double x = Double.NaN;
        public volatile double y = Double.NaN;
        public volatile double z = Double.NaN;
        public volatile int pingMs = -1;

        public volatile boolean pvpMode = false;
        public volatile String pvpStyle = "full";
        public volatile boolean guardEnabled = false;
        public volatile String bodyguardTarget = "";
        public volatile String huntTarget = "";
        public volatile String activeTaskSummary = "";
        public volatile String lastCmd = "";

        public volatile boolean skillCrystal = true;
        public volatile boolean skillPearl = true;
        public volatile boolean skillNinja = true;
        public volatile boolean skillBow = true;
        public volatile boolean skillMace = true;
        public volatile boolean skillCobweb = true;
        public volatile boolean settingWander = false;
        public volatile boolean settingAttackMob = false;
        public volatile boolean settingSpawnChest = false;
        public volatile boolean sneakEnabled = false;

        public volatile long lastDamagedMs = 0L;
        public volatile long lastUpdateMs = 0L;
        public volatile boolean instanceMismatch = false;
        public volatile String instanceMismatchReason = "";
        public volatile String lastInstance = "";
        public volatile int connectionState = CONN_OFF;

        public boolean hasCoords() {
            return !Double.isNaN(x) && !Double.isNaN(y) && !Double.isNaN(z);
        }

        public String shortDimension() {
            if (dimension == null || dimension.isEmpty()) return "?";
            String d = dimension.toLowerCase(Locale.ROOT);
            if (d.contains("nether")) return "Nether";
            if (d.contains("end")) return "End";
            if (d.contains("overworld") || d.contains("world")) return "OW";
            return dimension;
        }
    }

    public static final int CONN_OFF = 0;
    public static final int CONN_SLEEPING = 1;
    public static final int CONN_API = 2;
    public static final int CONN_LIVE = 3;
    public static final int CONN_MISMATCH = 4;

    private static final Map<String, BotSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();
    public static volatile int connectionState = CONN_OFF;
    public static volatile long lastApiLatencyMs = -1L;
    public static volatile String lastStatusMessage = "";
    public static volatile List<String> knownOnlineBots = new ArrayList<>();
    public static volatile List<String> knownOwners = new ArrayList<>();
    public static volatile List<String> knownBackendCommands = new ArrayList<>();
    public static volatile long lastCommandsSyncMs = 0L;

    public static volatile String pendingTpaSender = "";
    public static volatile long pendingTpaExpireMs = 0L;

    public static volatile String queueProgressLabel = "";
    public static volatile int queueDone = 0;
    public static volatile int queueTotal = 0;

    private BotState() {
    }

    public static BotSnapshot get(String botName) {
        String key = (botName == null || botName.isBlank()) ? "_default" : botName.trim().toLowerCase(Locale.ROOT);
        return SNAPSHOTS.computeIfAbsent(key, k -> {
            BotSnapshot s = new BotSnapshot();
            s.name = (botName == null || botName.isBlank()) ? "Bot" : botName.trim();
            return s;
        });
    }

    public static boolean hasPendingTpa() {
        return !pendingTpaSender.isEmpty() && System.currentTimeMillis() < pendingTpaExpireMs;
    }

    public static boolean isRecentlyDamaged(BotSnapshot s) {
        return s != null && System.currentTimeMillis() - s.lastDamagedMs < 1400L;
    }

    public static boolean isInDanger(BotSnapshot s) {
        return s != null && s.alive && s.hp >= 0f && (s.hp <= 8f || (s.totemCount == 0 && s.hp <= 14f));
    }

    public static void clearQueueStatus() {
        queueProgressLabel = "";
        queueDone = 0;
        queueTotal = 0;
    }

    /**
     * Normalizes Bedrock dot-prefixed names for mineflayer API compatibility.
     */
    public static String normalizeApiSender(String rawName) {
        if (rawName == null) return "";
        String s = rawName.trim();
        if (s.startsWith(".")) {
            s = s.substring(1);
        }
        s = s.replaceAll("[^A-Za-z0-9_]", "");
        if (s.length() > 16) {
            s = s.substring(0, 16);
        }
        return s.length() >= 3 ? s : "";
    }

    /**
     * Maps Vietnamese "cung" and backend "bow" bidirectionally.
     */
    public static String mapSkillKey(String key) {
        if (key == null) return "";
        String k = key.trim().toLowerCase(Locale.ROOT);
        if (k.equals("cung")) return "bow";
        return k;
    }
}
