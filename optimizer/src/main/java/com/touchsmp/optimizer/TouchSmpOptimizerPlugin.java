package com.touchsmp.optimizer;

import com.touchsmp.optimizer.command.OptimizerCommand;
import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.PingTracker;
import com.touchsmp.optimizer.telemetry.PlatformDetector;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import com.touchsmp.optimizer.tuning.*;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * TouchSmpOptimizer v1.1.0 — Ultra-lightweight real-time performance optimizer,
 * chunk/entity/item limiter, Auto-Emergency watchdog, lag-adaptive Redstone/Hopper guard,
 * smart empty chunk unloader, and live Console tuner for Paper 1.21.4 (Java 21).
 */
public class TouchSmpOptimizerPlugin extends JavaPlugin {
    private OptimizerConfig config;
    private SpikeDetector spikeDetector;
    private PingTracker pingTracker;
    private DynamicDistanceManager distanceManager;
    private ElytraChunkThrottle elytraThrottle;
    private EntityOptimizer entityOptimizer;
    private RedstoneHopperOptimizer redstoneHopper;
    private ChunkUnloader chunkUnloader;
    private EmergencyWatchdog emergencyWatchdog;
    private WorldTuningManager worldTuning;

    private BukkitTask oneSecTask;
    private BukkitTask distanceTask;
    private BukkitTask pingTask;
    private BukkitTask mobAiTask;
    private BukkitTask hopperScanTask;
    private BukkitTask chunkUnloadTask;

    @Override
    public void onEnable() {
        PlatformDetector.refreshHook();
        this.config = new OptimizerConfig(this);
        String defPreset = config.getDefaultPreset();
        if (!defPreset.isEmpty() && !defPreset.equals("none")) {
            config.applyPreset(defPreset);
        }

        this.spikeDetector = new SpikeDetector(this, config);
        this.pingTracker = new PingTracker();
        this.distanceManager = new DynamicDistanceManager(this, config, spikeDetector);
        this.elytraThrottle = new ElytraChunkThrottle(config, spikeDetector, distanceManager);
        this.entityOptimizer = new EntityOptimizer(config);
        this.redstoneHopper = new RedstoneHopperOptimizer(this, config, spikeDetector);
        this.chunkUnloader = new ChunkUnloader(this, config);
        this.emergencyWatchdog = new EmergencyWatchdog(
                this, config, spikeDetector, distanceManager, elytraThrottle, entityOptimizer, redstoneHopper);
        this.worldTuning = new WorldTuningManager(config);

        int worldApplied = worldTuning.applyAllOnStartup();
        distanceManager.initFromWorlds();
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(spikeDetector, this);
        pm.registerEvents(pingTracker, this);
        pm.registerEvents(distanceManager, this);
        pm.registerEvents(elytraThrottle, this);
        pm.registerEvents(entityOptimizer, this);
        pm.registerEvents(redstoneHopper, this);

        PluginCommand cmd = getCommand("tsopt");
        if (cmd != null) {
            OptimizerCommand exec = new OptimizerCommand(
                    this, config, spikeDetector, pingTracker, distanceManager, elytraThrottle,
                    entityOptimizer, redstoneHopper, chunkUnloader, emergencyWatchdog, worldTuning);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        scheduleTasks();
        getLogger().info("TouchSmpOptimizer v" + getPluginMeta().getVersion()
                + " enabled! (config-v" + config.raw().getInt("config-version", 2)
                + ", floodgate=" + PlatformDetector.hasFloodgate()
                + ", maxEnt/Chunk=" + config.getMaxEntitiesPerChunk()
                + ", maxItem/Chunk=" + config.getMaxItemsPerChunk()
                + ", autoEmergency=" + config.isAutoEmergencyEnabled()
                + ", worldSettings=" + worldApplied + ")");
    }

    @Override
    public void onDisable() {
        cancelTasks();
        if (entityOptimizer != null) {
            entityOptimizer.setEmergencyTightenAi(false);
            entityOptimizer.restoreAllMobs();
        }
        if (redstoneHopper != null) {
            redstoneHopper.setEmergencyForceRedstone(false);
        }
        if (elytraThrottle != null) {
            elytraThrottle.clear();
        }
        if (distanceManager != null) {
            distanceManager.restoreAllPlayers();
        }
    }

    public void reloadAll() {
        PlatformDetector.refreshHook();
        config.reload();
        worldTuning.applyAllOnStartup();
        applyLiveSettings();
    }

    public void applyLiveSettings() {
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());
        if (!config.isMobAiThrottleEnabled() && !emergencyWatchdog.isActive()) {
            entityOptimizer.restoreAllMobs();
        }
        scheduleTasks();
    }

    private void scheduleTasks() {
        cancelTasks();

        // 1-second lightweight heartbeat: reset redstone counters + emergency watchdog + elytra restore
        oneSecTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            redstoneHopper.resetRedstoneCounters();
            emergencyWatchdog.tick();
            elytraThrottle.cleanupExpired();
        }, 20L, 20L);

        long distTicks = config.getDistanceCheckIntervalSeconds() * 20L;
        distanceTask = Bukkit.getScheduler().runTaskTimer(this,
                () -> distanceManager.tick(elytraThrottle.getThrottledIds()), distTicks, distTicks);

        long pingTicks = config.getPingSampleSeconds() * 20L;
        pingTask = Bukkit.getScheduler().runTaskTimer(this, pingTracker::sampleAll, 40L, pingTicks);

        long aiTicks = config.getMobAiCheckIntervalTicks();
        mobAiTask = Bukkit.getScheduler().runTaskTimer(this, entityOptimizer::tickMobAiThrottle, aiTicks, aiTicks);

        // Scan chunk hopper counts every 30s (never inside hot InventoryMoveItemEvent!)
        hopperScanTask = Bukkit.getScheduler().runTaskTimer(this, redstoneHopper::refreshHopperCache, 200L, 600L);

        long unloadTicks = config.getUnloadIntervalSeconds() * 20L;
        chunkUnloadTask = Bukkit.getScheduler().runTaskTimer(this, chunkUnloader::unloadEmptyChunks, unloadTicks, unloadTicks);
    }

    private void cancelTasks() {
        if (oneSecTask != null) { oneSecTask.cancel(); oneSecTask = null; }
        if (distanceTask != null) { distanceTask.cancel(); distanceTask = null; }
        if (pingTask != null) { pingTask.cancel(); pingTask = null; }
        if (mobAiTask != null) { mobAiTask.cancel(); mobAiTask = null; }
        if (hopperScanTask != null) { hopperScanTask.cancel(); hopperScanTask = null; }
        if (chunkUnloadTask != null) { chunkUnloadTask.cancel(); chunkUnloadTask = null; }
    }
}
