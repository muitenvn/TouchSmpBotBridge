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
 * Smoothly adapts world view-distance & simulation-distance based on rolling MSPT,
 * and clamps Bedrock (Geyser/Floodgate) players to a lower max view/sim distance
 * to reduce mobile bandwidth and client lag.
 */
public class DynamicDistanceManager implements Listener {
    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;

    private long lowMsptSinceMs = 0L;
    private int currentView = -1;
    private int currentSim = -1;
    private int lastAdjustDeltaSec = 0;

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

    public void applyImmediateCaps(Set<UUID> elytraThrottled) {
        int vMin = config.getViewDistanceMin();
        int vMax = config.getViewDistanceMax();
        int sMin = config.getSimDistanceMin();
        int sMax = config.getSimDistanceMax();
        if (currentView < 0 || currentSim < 0) initFromWorlds();
        currentView = clamp(currentView, vMin, vMax);
        currentSim = clamp(currentSim, sMin, sMax);
        applyToWorlds(currentView, currentSim);
        applyPlayerCaps(elytraThrottled);
    }

    public void tick(Set<UUID> elytraThrottled) {
        if (currentView < 0 || currentSim < 0) {
            initFromWorlds();
        }
        if (config.isDynamicDistanceEnabled()) {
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
                // Step down simulation first (bigger CPU win), then view distance
                if (currentSim > sMin) {
                    currentSim--;
                    changed = true;
                } else if (currentView > vMin) {
                    currentView--;
                    changed = true;
                }
                if (changed) {
                    plugin.getLogger().info(String.format(
                            "[DynamicDistance] MSPT=%.1fms > %.1fms -> ha tam nhin=%d, mo phong=%d",
                            avg, downAt, currentView, currentSim));
                }
            } else if (avg < upAt) {
                long now = System.currentTimeMillis();
                if (lowMsptSinceMs == 0L) {
                    lowMsptSinceMs = now;
                }
                long stableSec = (now - lowMsptSinceMs) / 1000L;
                lastAdjustDeltaSec = (int) stableSec;
                if (stableSec >= config.getStableSecondsBeforeIncrease()) {
                    // Step up view distance first (better visual experience), then simulation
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
                                "[DynamicDistance] MSPT=%.1fms on dinh %ds -> tang tam nhin=%d, mo phong=%d",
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
        for (World w : Bukkit.getWorlds()) {
            try {
                if (w.getViewDistance() != view) w.setViewDistance(view);
                if (w.getSimulationDistance() != sim) w.setSimulationDistance(sim);
            } catch (Throwable ignored) {
            }
        }
    }

    public void applyPlayerCaps(Set<UUID> elytraThrottled) {
        int bedrockViewCap = config.getBedrockMaxViewDistance();
        int bedrockSimCap = config.getBedrockMaxSimDistance();
        int elytraView = config.getElytraThrottleViewDistance();

        for (Player p : Bukkit.getOnlinePlayers()) {
            applySinglePlayer(p, bedrockViewCap, bedrockSimCap, elytraView, elytraThrottled != null && elytraThrottled.contains(p.getUniqueId()));
        }
    }

    public void applySinglePlayer(Player p, int bedrockViewCap, int bedrockSimCap, int elytraView, boolean isElytraThrottled) {
        World w = p.getWorld();
        int targetView = w.getViewDistance();
        int targetSim = w.getSimulationDistance();

        if (PlatformDetector.isBedrock(p)) {
            if (bedrockViewCap > 0) targetView = Math.min(targetView, bedrockViewCap);
            if (bedrockSimCap > 0) targetSim = Math.min(targetSim, bedrockSimCap);
        }
        if (isElytraThrottled) {
            targetView = Math.min(targetView, elytraView);
        }

        targetView = clamp(targetView, 2, 32);
        targetSim = clamp(targetSim, 2, 32);
        try {
            if (p.getViewDistance() != targetView) {
                p.setViewDistance(targetView);
            }
            if (p.getSimulationDistance() != targetSim) {
                p.setSimulationDistance(targetSim);
            }
        } catch (Throwable ignored) {
        }
    }

    public void restoreAllPlayers() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            try {
                p.setViewDistance(clamp(w.getViewDistance(), 2, 32));
                p.setSimulationDistance(clamp(w.getSimulationDistance(), 2, 32));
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
