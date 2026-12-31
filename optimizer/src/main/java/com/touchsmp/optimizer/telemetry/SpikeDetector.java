package com.touchsmp.optimizer.telemetry;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.touchsmp.optimizer.config.OptimizerConfig;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Ultra-lightweight tick & spike detector using Paper's official ServerTickEndEvent.
 * Zero per-tick heap allocations on normal ticks (<0.05ms overhead).
 */
public class SpikeDetector implements Listener {
    private static final int MSPT_WINDOW = 200; // 10 seconds at 20 TPS
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public record MsptStats(double avg, double p95, double max) {}
    public record GcSnapshot(long totalCount, long totalTimeMs, long lastDeltaCount, long lastDeltaMs, String lastGcName) {}
    public record SpikeRecord(String time, double durationMs, String cause) {}

    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private final List<GarbageCollectorMXBean> gcBeans = ManagementFactory.getGarbageCollectorMXBeans();
    private final long[] lastGcCountPerBean;
    private final long[] lastGcTimePerBean;

    private final double[] msptRing = new double[MSPT_WINDOW];
    private int ringHead = 0;
    private int ringCount = 0;

    // Per-tick lightweight primitive counters (reset at end of each tick)
    private int tickChunkLoads = 0;
    private int tickChunkUnloads = 0;
    private String lastChunkWorld = "";
    private String tickSavedWorld = "";

    private volatile long lastTotalGcCount = 0L;
    private volatile long lastTotalGcTimeMs = 0L;
    private volatile long lastGcDeltaCount = 0L;
    private volatile long lastGcDeltaMs = 0L;
    private volatile String lastGcName = "-";

    private final Deque<SpikeRecord> history = new ArrayDeque<>();

    public SpikeDetector(JavaPlugin plugin, OptimizerConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.lastGcCountPerBean = new long[gcBeans.size()];
        this.lastGcTimePerBean = new long[gcBeans.size()];
        for (int i = 0; i < gcBeans.size(); i++) {
            GarbageCollectorMXBean b = gcBeans.get(i);
            lastGcCountPerBean[i] = Math.max(0L, b.getCollectionCount());
            lastGcTimePerBean[i] = Math.max(0L, b.getCollectionTime());
            lastTotalGcCount += lastGcCountPerBean[i];
            lastTotalGcTimeMs += lastGcTimePerBean[i];
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        tickChunkLoads++;
        lastChunkWorld = event.getWorld().getName();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        tickChunkUnloads++;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldSave(WorldSaveEvent event) {
        tickSavedWorld = event.getWorld().getName();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTickEnd(ServerTickEndEvent event) {
        double dur = event.getTickDuration();
        msptRing[ringHead] = dur;
        ringHead = (ringHead + 1) % MSPT_WINDOW;
        if (ringCount < MSPT_WINDOW) ringCount++;

        int loads = tickChunkLoads;
        int unloads = tickChunkUnloads;
        String chunkWorld = lastChunkWorld;
        String savedWorld = tickSavedWorld;
        tickChunkLoads = 0;
        tickChunkUnloads = 0;
        lastChunkWorld = "";
        tickSavedWorld = "";

        // Poll GC MXBeans only if enabled and tick is slow (>=25ms) or every 20 ticks to stay ultra-light
        boolean checkGc = config.isGcMonitorEnabled() && (dur >= 25.0 || (ringHead % 20 == 0));
        long gcDeltaMs = 0L;
        long gcDeltaCount = 0L;
        String gcHitName = "";
        if (checkGc) {
            long totalC = 0L;
            long totalT = 0L;
            for (int i = 0; i < gcBeans.size(); i++) {
                GarbageCollectorMXBean b = gcBeans.get(i);
                long c = Math.max(0L, b.getCollectionCount());
                long t = Math.max(0L, b.getCollectionTime());
                long dc = c - lastGcCountPerBean[i];
                long dt = t - lastGcTimePerBean[i];
                if (dc > 0 || dt > 0) {
                    gcDeltaCount += Math.max(0L, dc);
                    gcDeltaMs += Math.max(0L, dt);
                    gcHitName = b.getName();
                }
                lastGcCountPerBean[i] = c;
                lastGcTimePerBean[i] = t;
                totalC += c;
                totalT += t;
            }
            lastTotalGcCount = totalC;
            lastTotalGcTimeMs = totalT;
            if (gcDeltaCount > 0 || gcDeltaMs > 0) {
                lastGcDeltaCount = gcDeltaCount;
                lastGcDeltaMs = gcDeltaMs;
                lastGcName = gcHitName.isEmpty() ? "GC" : gcHitName;
            }
        }

        double threshold = config.getSpikeThresholdMs();
        if (dur >= threshold) {
            String cause = buildSuspectedCause(gcDeltaMs, gcHitName, loads, unloads, chunkWorld, savedWorld);
            SpikeRecord rec = new SpikeRecord(LocalTime.now().format(TIME_FMT), dur, cause);
            synchronized (history) {
                history.addFirst(rec);
                int max = config.getSpikeHistorySize();
                while (history.size() > max) {
                    history.removeLast();
                }
            }
            if (config.isSpikeLogToConsole()) {
                plugin.getLogger().warning(String.format(Locale.ROOT,
                        "[SPIKE %.1fms] %s", dur, cause));
            }
        }
    }

    private String buildSuspectedCause(long gcDeltaMs, String gcName, int loads, int unloads, String chunkWorld, String savedWorld) {
        StringBuilder sb = new StringBuilder();
        if (gcDeltaMs > 0) {
            sb.append("GC +").append(gcDeltaMs).append("ms (").append(gcName.isEmpty() ? "GC" : gcName).append(")");
        }
        if (!savedWorld.isEmpty()) {
            if (!sb.isEmpty()) sb.append(" | ");
            sb.append("save:").append(savedWorld);
        }
        if (loads >= 4 || unloads >= 8) {
            if (!sb.isEmpty()) sb.append(" | ");
            sb.append("chunk +").append(loads).append("/-").append(unloads);
            if (!chunkWorld.isEmpty()) sb.append(" (").append(chunkWorld).append(")");
        }
        int entities = 0;
        for (World w : Bukkit.getWorlds()) {
            entities += w.getEntityCount();
        }
        int players = Bukkit.getOnlinePlayers().size();
        if (!sb.isEmpty()) sb.append(" | ");
        else sb.append("CPU/Plugin/Tick | ");
        sb.append("E=").append(entities).append(" P=").append(players);
        return sb.toString();
    }

    public MsptStats getMsptStats() {
        int n = ringCount;
        if (n == 0) {
            double fallback = Bukkit.getAverageTickTime();
            return new MsptStats(fallback, fallback, fallback);
        }
        double[] copy = new double[n];
        double sum = 0.0;
        double max = 0.0;
        int start = (ringHead - n + MSPT_WINDOW) % MSPT_WINDOW;
        for (int i = 0; i < n; i++) {
            double v = msptRing[(start + i) % MSPT_WINDOW];
            copy[i] = v;
            sum += v;
            if (v > max) max = v;
        }
        Arrays.sort(copy);
        int p95Idx = Math.min(n - 1, (int) Math.ceil(n * 0.95) - 1);
        return new MsptStats(sum / n, copy[Math.max(0, p95Idx)], max);
    }

    public GcSnapshot getGcSnapshot() {
        return new GcSnapshot(lastTotalGcCount, lastTotalGcTimeMs, lastGcDeltaCount, lastGcDeltaMs, lastGcName);
    }

    public List<SpikeRecord> getHistory() {
        synchronized (history) {
            return new ArrayList<>(history);
        }
    }
}
