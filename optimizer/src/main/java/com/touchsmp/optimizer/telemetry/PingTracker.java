package com.touchsmp.optimizer.telemetry;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight rolling ping & jitter sampler for Java and Bedrock players.
 */
public class PingTracker implements Listener {
    private static final int WINDOW = 16;

    public record PingStats(int current, int avg, int jitter, int min, int max, String quality) {}

    private static final class SampleRing {
        final int[] values = new int[WINDOW];
        int head = 0;
        int count = 0;

        void add(int ping) {
            if (ping < 0) return;
            values[head] = ping;
            head = (head + 1) % WINDOW;
            if (count < WINDOW) count++;
        }

        PingStats stats(int current) {
            if (count == 0) {
                return new PingStats(current, current, 0, current, current, classify(current, 0));
            }
            int sum = 0;
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            int prev = -1;
            int jitterSum = 0;
            int jitterPairs = 0;
            int start = (head - count + WINDOW) % WINDOW;
            for (int i = 0; i < count; i++) {
                int v = values[(start + i) % WINDOW];
                sum += v;
                if (v < min) min = v;
                if (v > max) max = v;
                if (prev >= 0) {
                    jitterSum += Math.abs(v - prev);
                    jitterPairs++;
                }
                prev = v;
            }
            int avg = Math.round((float) sum / count);
            int jitter = jitterPairs > 0 ? Math.round((float) jitterSum / jitterPairs) : 0;
            return new PingStats(current, avg, jitter, min, max, classify(avg, jitter));
        }

        private static String classify(int avg, int jitter) {
            if (avg <= 65 && jitter <= 15) return "Tot";
            if (avg <= 120 && jitter <= 30) return "On";
            if (avg <= 180 || jitter <= 60) return "Dao dong";
            return "Lag";
        }
    }

    private final Map<UUID, SampleRing> rings = new ConcurrentHashMap<>();

    public void sampleAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            int ping = Math.max(0, p.getPing());
            rings.computeIfAbsent(p.getUniqueId(), k -> new SampleRing()).add(ping);
        }
    }

    public PingStats getStats(Player player) {
        int current = Math.max(0, player.getPing());
        SampleRing ring = rings.get(player.getUniqueId());
        if (ring == null) {
            return new PingStats(current, current, 0, current, current, SampleRing.classify(current, 0));
        }
        return ring.stats(current);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rings.remove(event.getPlayer().getUniqueId());
    }
}
