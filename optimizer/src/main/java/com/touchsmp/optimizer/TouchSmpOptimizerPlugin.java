package com.touchsmp.optimizer;

import com.touchsmp.optimizer.command.OptimizerCommand;
import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.PingTracker;
import com.touchsmp.optimizer.telemetry.PlatformDetector;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import com.touchsmp.optimizer.tuning.DynamicDistanceManager;
import com.touchsmp.optimizer.tuning.ElytraChunkThrottle;
import com.touchsmp.optimizer.tuning.EntityOptimizer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * TouchSmpOptimizer — Ultra-lightweight real-time performance optimizer, spike detector,
 * and crossplay telemetry toolkit for Paper 1.21.4 (Java 21).
 */
public class TouchSmpOptimizerPlugin extends JavaPlugin {
    private OptimizerConfig config;
    private SpikeDetector spikeDetector;
    private PingTracker pingTracker;
    private DynamicDistanceManager distanceManager;
    private ElytraChunkThrottle elytraThrottle;
    private EntityOptimizer entityOptimizer;

    private BukkitTask distanceTask;
    private BukkitTask pingTask;
    private BukkitTask mobAiTask;
    private BukkitTask elytraCleanupTask;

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

        distanceManager.initFromWorlds();
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(spikeDetector, this);
        pm.registerEvents(pingTracker, this);
        pm.registerEvents(distanceManager, this);
        pm.registerEvents(elytraThrottle, this);
        pm.registerEvents(entityOptimizer, this);

        PluginCommand cmd = getCommand("tsopt");
        if (cmd != null) {
            OptimizerCommand exec = new OptimizerCommand(
                    this, config, spikeDetector, pingTracker, distanceManager, elytraThrottle, entityOptimizer);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }

        scheduleTasks();
        getLogger().info("TouchSmpOptimizer v" + getPluginMeta().getVersion()
                + " enabled! (floodgate=" + PlatformDetector.hasFloodgate()
                + ", view=" + config.getViewDistanceMin() + "-" + config.getViewDistanceMax()
                + ", bedrock-view=" + config.getBedrockMaxViewDistance()
                + ", spike=" + (int) config.getSpikeThresholdMs() + "ms)");
    }

    @Override
    public void onDisable() {
        cancelTasks();
        if (entityOptimizer != null) {
            entityOptimizer.restoreAllMobs();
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
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());
        if (!config.isMobAiThrottleEnabled()) {
            entityOptimizer.restoreAllMobs();
        }
        scheduleTasks();
    }

    private void scheduleTasks() {
        cancelTasks();
        long distTicks = config.getDistanceCheckIntervalSeconds() * 20L;
        distanceTask = Bukkit.getScheduler().runTaskTimer(this,
                () -> distanceManager.tick(elytraThrottle.getThrottledIds()), distTicks, distTicks);

        long pingTicks = config.getPingSampleSeconds() * 20L;
        pingTask = Bukkit.getScheduler().runTaskTimer(this, pingTracker::sampleAll, 40L, pingTicks);

        long aiTicks = config.getMobAiCheckIntervalTicks();
        mobAiTask = Bukkit.getScheduler().runTaskTimer(this, entityOptimizer::tickMobAiThrottle, aiTicks, aiTicks);

        elytraCleanupTask = Bukkit.getScheduler().runTaskTimer(this, elytraThrottle::cleanupExpired, 40L, 40L);
    }

    private void cancelTasks() {
        if (distanceTask != null) { distanceTask.cancel(); distanceTask = null; }
        if (pingTask != null) { pingTask.cancel(); pingTask = null; }
        if (mobAiTask != null) { mobAiTask.cancel(); mobAiTask = null; }
        if (elytraCleanupTask != null) { elytraCleanupTask.cancel(); elytraCleanupTask = null; }
    }
}
