package com.touchsmp.optimizer.tuning;

import com.touchsmp.optimizer.config.OptimizerConfig;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Safely unloads empty chunks far from players and without plugin tickets or force-loads,
 * keeping RAM footprint low on 4 GB Seedloaf instances. NEVER forces region saves on main thread!
 */
public class ChunkUnloader {
    private static final int MAX_UNLOADS_PER_WORLD_PER_CYCLE = 64;

    private final JavaPlugin plugin;
    private final OptimizerConfig config;
    private volatile long totalUnloaded = 0L;

    public ChunkUnloader(JavaPlugin plugin, OptimizerConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    public long getTotalUnloaded() {
        return totalUnloaded;
    }

    public int unloadEmptyChunks() {
        if (!config.isUnloadEmptyEnabled()) return 0;

        int safeRadius = config.getUnloadSafeRadiusChunks();
        boolean keepSpawn = config.isKeepSpawnInMemory();
        Set<String> excluded = config.getExcludedUnloadWorlds();
        int unloaded = 0;

        for (World w : Bukkit.getWorlds()) {
            if (excluded.contains(w.getName().toLowerCase(Locale.ROOT))) continue;

            List<Player> players = w.getPlayers();
            Location spawn = keepSpawn ? w.getSpawnLocation() : null;
            int spawnCx = spawn != null ? spawn.getBlockX() >> 4 : 0;
            int spawnCz = spawn != null ? spawn.getBlockZ() >> 4 : 0;
            int spawnRadius = 0;
            if (keepSpawn) {
                Integer sr = w.getGameRuleValue(GameRule.SPAWN_CHUNK_RADIUS);
                spawnRadius = sr != null ? Math.max(0, sr) : 2;
            }

            int worldUnloaded = 0;
            for (Chunk c : w.getLoadedChunks()) {
                if (worldUnloaded >= MAX_UNLOADS_PER_WORLD_PER_CYCLE) break;
                if (c.isForceLoaded()) continue;
                if (!c.getPluginChunkTickets().isEmpty()) continue;

                int cx = c.getX();
                int cz = c.getZ();

                if (keepSpawn && Math.abs(cx - spawnCx) <= spawnRadius && Math.abs(cz - spawnCz) <= spawnRadius) {
                    continue;
                }

                boolean nearPlayer = false;
                for (Player p : players) {
                    Location pl = p.getLocation();
                    int px = pl.getBlockX() >> 4;
                    int pz = pl.getBlockZ() >> 4;
                    if (Math.abs(cx - px) <= safeRadius && Math.abs(cz - pz) <= safeRadius) {
                        nearPlayer = true;
                        break;
                    }
                }
                if (nearPlayer) continue;

                if (c.unload(true)) {
                    worldUnloaded++;
                    unloaded++;
                }
            }
        }
        if (unloaded > 0) {
            totalUnloaded += unloaded;
            if (config.isDebugLog()) {
                plugin.getLogger().info("[ChunkUnloader] Unloaded " + unloaded + " empty chunk(s) safely.");
            }
        }
        return unloaded;
    }
}
