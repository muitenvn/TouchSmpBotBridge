package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Temporarily lowers individual player view-distance when flying fast (Elytra / ice boats)
 * during elevated MSPT so chunk generation/loading never stalls the entire server.
 */
public class ElytraChunkThrottle implements Listener {
    private final OptimizerConfig config;
    private final SpikeDetector spikes;
    private final DynamicDistanceManager distanceManager;
    private final Map<UUID, Long> throttledUntilMs = new ConcurrentHashMap<>();

    public ElytraChunkThrottle(OptimizerConfig config, SpikeDetector spikes, DynamicDistanceManager distanceManager) {
        this.config = config;
        this.spikes = spikes;
        this.distanceManager = distanceManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!config.isElytraThrottleEnabled()) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() != to.getWorld()) return;

        // Fast-path: ignore micro movements & head rotations
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double horizSq = dx * dx + dz * dz;
        double maxSpeed = config.getElytraMaxSpeed();
        if (horizSq < maxSpeed * maxSpeed) return;

        Player p = event.getPlayer();
        if (!p.isGliding() && horizSq < (maxSpeed * 1.35) * (maxSpeed * 1.35)) return;

        if (spikes.getMsptStats().avg() < config.getElytraMsptTrigger()) return;

        long now = System.currentTimeMillis();
        long until = now + config.getElytraRestoreDelaySeconds() * 1000L;
        UUID uid = p.getUniqueId();
        boolean newlyThrottled = !throttledUntilMs.containsKey(uid);
        throttledUntilMs.put(uid, until);
        if (newlyThrottled) {
            distanceManager.applySinglePlayer(p,
                    config.getBedrockMaxViewDistance(),
                    config.getBedrockMaxSimDistance(),
                    config.getElytraThrottleViewDistance(),
                    true);
            if (config.isElytraNotifyPlayer()) {
                p.sendActionBar(net.kyori.adventure.text.Component.text(
                        "§e[TSOpt] Server dang ban — tam giam tam nhin xuong " + config.getElytraThrottleViewDistance() + " chunk"));
            }
        }
    }

    public void cleanupExpired() {
        if (throttledUntilMs.isEmpty()) return;
        long now = System.currentTimeMillis();
        throttledUntilMs.entrySet().removeIf(entry -> {
            if (now >= entry.getValue()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null && p.isOnline()) {
                    distanceManager.applySinglePlayer(p,
                            config.getBedrockMaxViewDistance(),
                            config.getBedrockMaxSimDistance(),
                            config.getElytraThrottleViewDistance(),
                            false);
                }
                return true;
            }
            return false;
        });
    }

    public Set<UUID> getThrottledIds() {
        return Collections.unmodifiableSet(throttledUntilMs.keySet());
    }

    public int getThrottledCount() {
        return throttledUntilMs.size();
    }

    public void clear() {
        throttledUntilMs.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        throttledUntilMs.remove(event.getPlayer().getUniqueId());
    }
}
