package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Hopper;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lag-adaptive Redstone Anti-Clock & Hopper Monitor/Throttler.
 * Zero interference when server MSPT is healthy — only steps in during elevated MSPT or Auto-Emergency!
 */
public class RedstoneHopperOptimizer implements Listener {
    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;

    private final Map<Long, Integer> redstoneUpdatesPerChunk = new ConcurrentHashMap<>();
    private final Map<Long, Integer> hopperCountsCache = new ConcurrentHashMap<>();
    private final Map<Long, Integer> hopperTransferCounters = new ConcurrentHashMap<>();
    private final Map<Long, Long> lastHopperWarnMs = new ConcurrentHashMap<>();

    private volatile boolean emergencyForceRedstone = false;
    private volatile long throttledRedstoneCount = 0L;
    private volatile long throttledHopperCount = 0L;
    private volatile int heavyHopperChunks = 0;

    public RedstoneHopperOptimizer(JavaPlugin plugin, OptimizerConfig config, SpikeDetector spikes) {
        this.plugin = plugin;
        this.config = config;
        this.spikes = spikes;
    }

    public void setEmergencyForceRedstone(boolean active) {
        this.emergencyForceRedstone = active;
    }

    public long getThrottledRedstoneCount() {
        return throttledRedstoneCount;
    }

    public long getThrottledHopperCount() {
        return throttledHopperCount;
    }

    public int getHeavyHopperChunks() {
        return heavyHopperChunks;
    }

    /**
     * Called every 1 second (20 ticks) to reset per-chunk redstone counters.
     */
    public void resetRedstoneCounters() {
        redstoneUpdatesPerChunk.clear();
    }

    /**
     * Periodically scans loaded chunks to cache hopper counts (never runs inside hot events!).
     */
    public void refreshHopperCache() {
        if (!config.isHopperMonitorEnabled()) {
            hopperCountsCache.clear();
            heavyHopperChunks = 0;
            return;
        }
        int warnThreshold = config.getMaxHoppersPerChunkWarn();
        long now = System.currentTimeMillis();
        Map<Long, Integer> next = new HashMap<>();
        int heavy = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) {
                int hoppers = 0;
                for (BlockState bs : c.getTileEntities(false)) {
                    if (bs instanceof Hopper) hoppers++;
                }
                if (hoppers >= warnThreshold) {
                    long key = chunkKey(w.getUID().hashCode(), c.getX(), c.getZ());
                    next.put(key, hoppers);
                    heavy++;
                    long lastWarn = lastHopperWarnMs.getOrDefault(key, 0L);
                    if (now - lastWarn >= 60_000L) {
                        lastHopperWarnMs.put(key, now);
                        plugin.getLogger().warning("[HopperMonitor] Chunk " + w.getName()
                                + " (" + c.getX() + ", " + c.getZ() + ") [block~"
                                + (c.getX() * 16 + 8) + "," + (c.getZ() * 16 + 8)
                                + "] co " + hoppers + " hopper (vuot nguong " + warnThreshold + ")!");
                    }
                }
            }
        }
        hopperCountsCache.clear();
        hopperCountsCache.putAll(next);
        heavyHopperChunks = heavy;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRedstone(BlockRedstoneEvent event) {
        if (!config.isRedstoneAntiClockEnabled() && !emergencyForceRedstone) return;
        double avg = spikes.getMsptStats().avg();
        if (!emergencyForceRedstone && avg <= config.getRedstoneOnlyWhenMsptAbove()) return;

        var block = event.getBlock();
        int cx = block.getX() >> 4;
        int cz = block.getZ() >> 4;
        long key = chunkKey(block.getWorld().getUID().hashCode(), cx, cz);
        int count = redstoneUpdatesPerChunk.merge(key, 1, Integer::sum);
        if (count > config.getMaxRedstoneUpdatesPerChunkPerSec()) {
            event.setNewCurrent(event.getOldCurrent());
            throttledRedstoneCount++;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (!config.isHopperMonitorEnabled()) return;
        if (hopperCountsCache.isEmpty()) return;
        double trigger = config.getHopperThrottleWhenMsptAbove();
        if (trigger <= 0.0) return;
        if (!emergencyForceRedstone && spikes.getMsptStats().avg() <= trigger) return;

        if (event.getInitiator().getType() != InventoryType.HOPPER) return;
        InventoryHolder holder = event.getInitiator().getHolder();
        if (!(holder instanceof Hopper h)) return;

        int cx = h.getX() >> 4;
        int cz = h.getZ() >> 4;
        long key = chunkKey(h.getWorld().getUID().hashCode(), cx, cz);
        if (!hopperCountsCache.containsKey(key)) return;

        int rate = config.getHopperThrottleSkipRate();
        int seq = hopperTransferCounters.merge(key, 1, Integer::sum);
        if (seq % rate == 0) {
            event.setCancelled(true);
            throttledHopperCount++;
        }
    }

    private static long chunkKey(int worldHash, int cx, int cz) {
        long base = (((long) cx) << 32) ^ (cz & 0xffffffffL);
        return base ^ (((long) worldHash) * 0x9E3779B97F4A7C15L);
    }
}
