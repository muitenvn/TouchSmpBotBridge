package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

/**
 * Auto-Emergency Watchdog: monitors TPS & rolling MSPT continuously and automatically
 * applies safe lag-mitigation actions during sustained overload, then smoothly restores
 * previous settings once MSPT recovers. Logs concise 1-line notices (never spams regular players).
 */
public class EmergencyWatchdog {
    public enum Mode { AUTO, FORCE_ON, FORCE_OFF }

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;
    private final DynamicDistanceManager distanceManager;
    private final ElytraChunkThrottle elytraThrottle;
    private final EntityOptimizer entityOptimizer;
    private final RedstoneHopperOptimizer redstoneHopper;

    private Mode mode = Mode.AUTO;
    private volatile boolean active = false;
    private int overloadSeconds = 0;
    private int recoverSeconds = 0;
    private int savedView = -1;
    private int savedSim = -1;
    private int activationCount = 0;

    public EmergencyWatchdog(
            JavaPlugin plugin,
            OptimizerConfig config,
            SpikeDetector spikes,
            DynamicDistanceManager distanceManager,
            ElytraChunkThrottle elytraThrottle,
            EntityOptimizer entityOptimizer,
            RedstoneHopperOptimizer redstoneHopper
    ) {
        this.plugin = plugin;
        this.config = config;
        this.spikes = spikes;
        this.distanceManager = distanceManager;
        this.elytraThrottle = elytraThrottle;
        this.entityOptimizer = entityOptimizer;
        this.redstoneHopper = redstoneHopper;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isActive() {
        return active;
    }

    public int getActivationCount() {
        return activationCount;
    }

    public void setMode(Mode newMode) {
        this.mode = newMode;
        overloadSeconds = 0;
        recoverSeconds = 0;
        if (newMode == Mode.FORCE_ON && !active) {
            activate("thu cong (/tsopt emergency on)");
        } else if (newMode == Mode.FORCE_OFF && active) {
            deactivate("thu cong (/tsopt emergency off)");
        }
    }

    /**
     * Called once per second (20 ticks).
     */
    public void tick() {
        if (mode == Mode.FORCE_OFF || !config.isAutoEmergencyEnabled()) {
            if (active && mode != Mode.FORCE_ON) {
                deactivate("auto-emergency bi tat");
            }
            return;
        }
        if (mode == Mode.FORCE_ON) {
            if (!active) activate("thu cong");
            return;
        }

        double tps1m = Bukkit.getTPS()[0];
        double avgMspt = spikes.getMsptStats().avg();

        if (!active) {
            boolean overloaded = tps1m < config.getEmergencyTriggerTpsBelow()
                    || avgMspt > config.getEmergencyTriggerMsptAbove();
            if (overloaded) {
                overloadSeconds++;
                if (overloadSeconds >= config.getEmergencyTriggerDurationSeconds()) {
                    activate(String.format(Locale.ROOT, "TPS=%.1f, MSPT=%.1fms", tps1m, avgMspt));
                }
            } else {
                overloadSeconds = 0;
            }
        } else {
            boolean healthy = avgMspt < config.getEmergencyRecoverMsptBelow() && tps1m >= 18.8;
            if (healthy) {
                recoverSeconds++;
                if (recoverSeconds >= config.getEmergencyRecoverDurationSeconds()) {
                    deactivate(String.format(Locale.ROOT, "MSPT=%.1fms on dinh %ds", avgMspt, recoverSeconds));
                }
            } else {
                recoverSeconds = 0;
            }
        }
    }

    private void activate(String reason) {
        active = true;
        overloadSeconds = 0;
        recoverSeconds = 0;
        activationCount++;

        int removedItems = 0, removedXp = 0, removedProj = 0;
        if (config.isEmergencyCleanItems()) {
            removedItems += entityOptimizer.clean("items", true).items();
        }
        if (config.isEmergencyCleanXp()) {
            removedXp += entityOptimizer.clean("xp", true).xp();
        }
        if (config.isEmergencyCleanProjectiles()) {
            removedProj += entityOptimizer.clean("projectiles", true).projectiles();
        }

        if (config.isEmergencyForceMinDistance()) {
            savedView = distanceManager.getCurrentView();
            savedSim = distanceManager.getCurrentSim();
            distanceManager.forceMinDistance(elytraThrottle.getThrottledIds());
        }
        if (config.isEmergencyTightenMobAi()) {
            entityOptimizer.setEmergencyTightenAi(true);
            entityOptimizer.tickMobAiThrottle();
        }
        if (config.isEmergencyEnableRedstoneThrottle()) {
            redstoneHopper.setEmergencyForceRedstone(true);
        }

        String line = "§c[TSOpt Emergency ON] §f" + reason
                + " §7| don: items=" + removedItems + ", xp=" + removedXp + ", proj=" + removedProj
                + " | min-dist=" + config.isEmergencyForceMinDistance()
                + " | ai-radius=" + config.getMobAiEmergencyRadius();
        plugin.getLogger().warning("[Emergency ON] " + reason
                + " | cleaned items=" + removedItems + ", xp=" + removedXp + ", proj=" + removedProj);
        notifyOps(line);
    }

    private void deactivate(String reason) {
        active = false;
        overloadSeconds = 0;
        recoverSeconds = 0;

        entityOptimizer.setEmergencyTightenAi(false);
        redstoneHopper.setEmergencyForceRedstone(false);
        if (config.isEmergencyForceMinDistance()) {
            distanceManager.releaseEmergencyForce(savedView, savedSim, elytraThrottle.getThrottledIds());
        }
        savedView = -1;
        savedSim = -1;

        String line = "§a[TSOpt Emergency OFF] §fDa khoi phuc cau hinh cu (" + reason + ").";
        plugin.getLogger().info("[Emergency OFF] Restored normal settings (" + reason + ").");
        notifyOps(line);
    }

    private void notifyOps(String legacyMsg) {
        if (!config.isNotifyOpsOnEmergency()) return;
        Component c = LEGACY.deserialize(legacyMsg);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("touchsmp.optimizer")) {
                p.sendMessage(c);
            }
        }
    }
}
