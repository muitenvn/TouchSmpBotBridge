package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.PlatformDetector;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;
import java.util.UUID;

/**
 * Smoothly adapts world view/simulation/send-view distance based on rolling MSPT,
 * enforces Bedrock (Geyser/Floodgate) max caps, honors /tsopt player overrides,
 * and cooperates cleanly with Auto-Emergency forced min-distance.
 */
public class DynamicDistanceManager implements Listener {
    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;

    private long lowMsptSinceMs = 0L;
    private int currentView = -1;
    private int currentSim = -1;
    private int lastAdjustDeltaSec = 0;
    private volatile boolean emergencyLocked = false;

    public DynamicDistanceManager(JavaPlugin plugin, OptimizerConfig config, SpikeDetector spikes) {
        this.plugin = plugin;
        this.config = config;
        this.spikes = spikes;
    }

    public void initFromWorlds() {
        if (!Bukkit.getWorlds().isEmpty()) {
            World w = Bukkit.getWorlds().get(0);
            currentView = clamp(w.getViewDistance(), config.getViewDistanceMin(), config.getViewDistanceMax());
            currentSim = clamp(w.getSimulationDistance(), config.getSimDistanceMin(), config.getSimDistanceMax());
        }
    }

    public void forceMinDistance(Set<UUID> elytraThrottled) {
        emergencyLocked = true;
        currentView = config.getViewDistanceMin();
        currentSim = config.getSimDistanceMin();
        applyToWorlds(currentView, currentSim);
        applyPlayerCaps(elytraThrottled);
    }

    public void releaseEmergencyForce(int restoreView, int restoreSim, Set<UUID> elytraThrottled) {
        emergencyLocked = false;
        int vMin = config.getViewDistanceMin();
        int vMax = config.getViewDistanceMax();
        int sMin = config.getSimDistanceMin();
        int sMax = config.getSimDistanceMax();
        currentView = clamp(restoreView > 0 ? restoreView : vMax, vMin, vMax);
        currentSim = clamp(restoreSim > 0 ? restoreSim : sMax, sMin, sMax);
        applyToWorlds(currentView, currentSim);
        applyPlayerCaps(elytraThrottled);
    }

    public void applyImmediateCaps(Set<UUID> elytraThrottled) {
        int vMin = config.getViewDistanceMin();
        int vMax = config.getViewDistanceMax();
        int sMin = config.getSimDistanceMin();
        int sMax = config.getSimDistanceMax();
        if (currentView < 0 || currentSim < 0) initFromWorlds();
        currentView = clamp(currentView, vMin, vMax);
        currentSim = clamp(currentSim, sMin, sMax);
        if (config.isDynamicDistanceEnabled()) {
            applyToWorlds(currentView, currentSim);
        }
        applyPlayerCaps(elytraThrottled);
    }

    public void tick(Set<UUID> elytraThrottled) {
        if (currentView < 0 || currentSim < 0) {
            initFromWorlds();
        }
        if (!emergencyLocked && config.isDynamicDistanceEnabled()) {
            double avg = spikes.getMsptStats().avg();
            double downAt = config.getMsptDownThreshold();
            double upAt = config.getMsptUpThreshold();
            int vMin = config.getViewDistanceMin();
            int vMax = config.getViewDistanceMax();
            int sMin = config.getSimDistanceMin();
            int sMax = config.getSimDistanceMax();

            boolean changed = false;
            if (avg > downAt) {
                lowMsptSinceMs = 0L;
                if (currentSim > sMin) {
                    currentSim--;
                    changed = true;
                } else if (currentView > vMin) {
                    currentView--;
                    changed = true;
                }
                if (changed) {
                    plugin.getLogger().info(String.format(
                            "[DynamicDistance] MSPT=%.1fms > %.1fms -> ha view=%d, sim=%d",
                            avg, downAt, currentView, currentSim));
                }
            } else if (avg < upAt) {
                long now = System.currentTimeMillis();
                if (lowMsptSinceMs == 0L) lowMsptSinceMs = now;
                long stableSec = (now - lowMsptSinceMs) / 1000L;
                lastAdjustDeltaSec = (int) stableSec;
                if (stableSec >= config.getStableSecondsBeforeIncrease()) {
                    if (currentView < vMax) {
                        currentView++;
                        changed = true;
                    } else if (currentSim < sMax) {
                        currentSim++;
                        changed = true;
                    }
                    if (changed) {
                        lowMsptSinceMs = now;
                        plugin.getLogger().info(String.format(
                                "[DynamicDistance] MSPT=%.1fms on dinh %ds -> tang view=%d, sim=%d",
                                avg, stableSec, currentView, currentSim));
                    }
                }
            } else {
                lowMsptSinceMs = 0L;
                lastAdjustDeltaSec = 0;
            }

            currentView = clamp(currentView, vMin, vMax);
            currentSim = clamp(currentSim, sMin, sMax);
            if (changed) {
                applyToWorlds(currentView, currentSim);
            }
        }
        applyPlayerCaps(elytraThrottled);
    }

    private void applyToWorlds(int view, int sim) {
        int sendOffset = config.getSendViewDistanceOffset();
        int sendView = clamp(view + sendOffset, 2, 32);
        for (World w : Bukkit.getWorlds()) {
            try {
                if (w.getViewDistance() != view) w.setViewDistance(view);
                if (w.getSimulationDistance() != sim) w.setSimulationDistance(sim);
                if (sendOffset != 0 && w.getSendViewDistance() != sendView) {
                    w.setSendViewDistance(sendView);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public void applyPlayerCaps(Set<UUID> elytraThrottled) {
        int bedrockViewCap = config.getBedrockMaxViewDistance();
        int bedrockSimCap = config.getBedrockMaxSimDistance();
        int elytraView = config.getElytraThrottleViewDistance();

        for (Player p : Bukkit.getOnlinePlayers()) {
            applySinglePlayer(p, bedrockViewCap, bedrockSimCap, elytraView,
                    elytraThrottled != null && elytraThrottled.contains(p.getUniqueId()));
        }
    }

    public void applySinglePlayer(Player p, int bedrockViewCap, int bedrockSimCap, int elytraView, boolean isElytraThrottled) {
        World w = p.getWorld();
        int viewOverride = config.getPlayerViewOverride(p.getName());
        int simOverride = config.getPlayerSimOverride(p.getName());

        int targetView = viewOverride > 0 ? viewOverride : w.getViewDistance();
        int targetSim = simOverride > 0 ? simOverride : w.getSimulationDistance();

        if (viewOverride <= 0 && PlatformDetector.isBedrock(p) && bedrockViewCap > 0) {
            targetView = Math.min(targetView, bedrockViewCap);
        }
        if (simOverride <= 0 && PlatformDetector.isBedrock(p) && bedrockSimCap > 0) {
            targetSim = Math.min(targetSim, bedrockSimCap);
        }
        if (isElytraThrottled) {
            targetView = Math.min(targetView, elytraView);
        }

        targetView = clamp(targetView, 2, 32);
        targetSim = clamp(targetSim, 2, 32);
        int sendOffset = config.getSendViewDistanceOffset();
        int targetSend = clamp(targetView + sendOffset, 2, 32);
        try {
            if (p.getViewDistance() != targetView) p.setViewDistance(targetView);
            if (p.getSimulationDistance() != targetSim) p.setSimulationDistance(targetSim);
            if (sendOffset != 0 && p.getSendViewDistance() != targetSend) p.setSendViewDistance(targetSend);
        } catch (Throwable ignored) {
        }
    }

    public void restoreAllPlayers() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            try {
                p.setViewDistance(clamp(w.getViewDistance(), 2, 32));
                p.setSimulationDistance(clamp(w.getSimulationDistance(), 2, 32));
                p.setSendViewDistance(clamp(w.getSendViewDistance(), 2, 32));
            } catch (Throwable ignored) {
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                applySinglePlayer(p, config.getBedrockMaxViewDistance(), config.getBedrockMaxSimDistance(),
                        config.getElytraThrottleViewDistance(), false);
            }
        }, 20L);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        applySinglePlayer(p, config.getBedrockMaxViewDistance(), config.getBedrockMaxSimDistance(),
                config.getElytraThrottleViewDistance(), false);
    }

    public int getCurrentView() {
        return currentView > 0 ? currentView : (Bukkit.getWorlds().isEmpty() ? 0 : Bukkit.getWorlds().get(0).getViewDistance());
    }

    public int getCurrentSim() {
        return currentSim > 0 ? currentSim : (Bukkit.getWorlds().isEmpty() ? 0 : Bukkit.getWorlds().get(0).getSimulationDistance());
    }

    public int getStableLowSeconds() {
        return lastAdjustDeltaSec;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
