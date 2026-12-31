package com.touchsmp.optimizer.command;

import com.touchsmp.optimizer.TouchSmpOptimizerPlugin;
import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.PingTracker;
import com.touchsmp.optimizer.telemetry.PlatformDetector;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import com.touchsmp.optimizer.tuning.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Hopper;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SpawnCategory;

import java.util.*;

/**
 * Full Console & in-game live-tuning command /tsopt for TouchSmpOptimizer v1.1.0.
 * Zero broken emojis, Vietnamese output, full tab-complete for every key, world, and player.
 */
public class OptimizerCommand implements CommandExecutor, TabCompleter {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final List<String> SUBS = Arrays.asList(
            "report", "spikes", "ping", "topchunks", "topentities",
            "clean", "emergency", "preset", "set", "config", "world", "player", "status", "reload"
    );
    private static final List<String> CLEAN_MODES = Arrays.asList("all", "items", "xp", "projectiles");
    private static final List<String> EMERGENCY_MODES = Arrays.asList("auto", "on", "off");
    private static final List<String> CONFIG_ACTIONS = Arrays.asList("list", "get", "set", "reset");
    private static final List<String> WORLD_ACTIONS = Arrays.asList("status", "view", "sim", "send-view", "spawn-limit", "spawn-ticks", "gamerule");
    private static final List<String> PLAYER_ACTIONS = Arrays.asList("view", "sim", "reset");

    private final TouchSmpOptimizerPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;
    private final PingTracker pings;
    private final DynamicDistanceManager distanceManager;
    private final ElytraChunkThrottle elytraThrottle;
    private final EntityOptimizer entityOptimizer;
    private final RedstoneHopperOptimizer redstoneHopper;
    private final ChunkUnloader chunkUnloader;
    private final EmergencyWatchdog emergency;
    private final WorldTuningManager worldTuning;

    public OptimizerCommand(
            TouchSmpOptimizerPlugin plugin,
            OptimizerConfig config,
            SpikeDetector spikes,
            PingTracker pings,
            DynamicDistanceManager distanceManager,
            ElytraChunkThrottle elytraThrottle,
            EntityOptimizer entityOptimizer,
            RedstoneHopperOptimizer redstoneHopper,
            ChunkUnloader chunkUnloader,
            EmergencyWatchdog emergency,
            WorldTuningManager worldTuning
    ) {
        this.plugin = plugin;
        this.config = config;
        this.spikes = spikes;
        this.pings = pings;
        this.distanceManager = distanceManager;
        this.elytraThrottle = elytraThrottle;
        this.entityOptimizer = entityOptimizer;
        this.redstoneHopper = redstoneHopper;
        this.chunkUnloader = chunkUnloader;
        this.emergency = emergency;
        this.worldTuning = worldTuning;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("touchsmp.optimizer")) {
            msg(sender, "§c[TSOpt] Ban khong co quyen dung lenh /tsopt!");
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "report" -> sendReport(sender);
            case "spikes", "spike" -> sendSpikes(sender);
            case "ping" -> sendPing(sender);
            case "topchunks" -> handleTopChunks(sender, args);
            case "topentities" -> handleTopEntities(sender);
            case "clean" -> handleClean(sender, args.length >= 2 ? args[1] : "all");
            case "emergency" -> handleEmergency(sender, args);
            case "preset" -> handlePreset(sender, args.length >= 2 ? args[1] : "");
            case "set" -> handleShortSet(sender, args);
            case "config", "cfg" -> handleConfig(sender, args);
            case "world", "w" -> handleWorld(sender, args);
            case "player", "p" -> handlePlayer(sender, args);
            case "reload" -> {
                plugin.reloadAll();
                msg(sender, "§a[TSOpt] Da tai lai config.yml (v" + config.raw().getInt("config-version", 2)
                        + ") & ap dung nong cho tat ca world/nguoi choi!");
            }
            case "status" -> sendStatus(sender);
            default -> msg(sender, "§e[TSOpt] Dung: /tsopt [" + String.join("|", SUBS) + "]");
        }
        return true;
    }

    private void sendStatus(CommandSender sender) {
        double[] tps = Bukkit.getTPS();
        SpikeDetector.MsptStats mspt = spikes.getMsptStats();
        int totalChunks = 0;
        int totalEntities = 0;
        StringBuilder worlds = new StringBuilder();
        for (World w : Bukkit.getWorlds()) {
            totalChunks += w.getLoadedChunks().length;
            totalEntities += w.getEntityCount();
            if (!worlds.isEmpty()) worlds.append(", ");
            worlds.append(w.getName()).append("(v=").append(w.getViewDistance())
                    .append("/s=").append(w.getSimulationDistance())
                    .append("/sv=").append(w.getSendViewDistance()).append(")");
        }
        msg(sender, "§6=== TouchSmpOptimizer v" + plugin.getPluginMeta().getVersion()
                + " §7| preset: §f" + config.getActivePreset()
                + " §7| emergency: " + (emergency.isActive() ? "§cON" : "§aOFF")
                + " §7(" + emergency.getMode().name() + ") §6===");
        msg(sender, String.format(Locale.ROOT,
                "§7TPS: §a%.1f/%.1f/%.1f §7| MSPT: §favg %.1f / p95 %.1f / max %.1f ms",
                tps[0], tps[1], tps[2], mspt.avg(), mspt.p95(), mspt.max()));
        msg(sender, "§7World: §f" + worlds + " §7| Chunks: §f" + totalChunks + " §7(unloaded=" + chunkUnloader.getTotalUnloaded() + ")");
        msg(sender, "§7Entities: §f" + totalEntities
                + " §7| blockedSpawn=" + entityOptimizer.getBlockedSpawns()
                + " merged=" + entityOptimizer.getMergedItems()
                + " trimmed=" + entityOptimizer.getTrimmedItems()
                + " aiPaused=" + entityOptimizer.getPausedMobCount());
        msg(sender, "§7Redstone blocked: §f" + redstoneHopper.getThrottledRedstoneCount()
                + " §7| Hopper warn chunks: §e" + redstoneHopper.getHeavyHopperChunks()
                + " §7(throttled=" + redstoneHopper.getThrottledHopperCount() + ")"
                + " | Elytra throttled: §f" + elytraThrottle.getThrottledCount());
    }

    private void sendReport(CommandSender sender) {
        double[] tps = Bukkit.getTPS();
        SpikeDetector.MsptStats mspt = spikes.getMsptStats();
        SpikeDetector.GcSnapshot gc = spikes.getGcSnapshot();
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = rt.maxMemory() / (1024L * 1024L);

        msg(sender, "§6=== BAO CAO HIEU NANG TOUCHSMP OPTIMIZER v" + plugin.getPluginMeta().getVersion() + " ===");
        msg(sender, String.format(Locale.ROOT,
                "§7TPS (1m/5m/15m): §a%.2f §7/ §a%.2f §7/ §a%.2f §7| Emergency: %s (%s)",
                tps[0], tps[1], tps[2],
                emergency.isActive() ? "§cON" : "§aOFF",
                emergency.getMode().name()));
        msg(sender, String.format(Locale.ROOT,
                "§7MSPT (200 tick): §favg %.1fms §7| §ep95 %.1fms §7| §cmax %.1fms",
                mspt.avg(), mspt.p95(), mspt.max()));
        msg(sender, "§7RAM: §f" + usedMb + "MB / " + maxMb + "MB §7| GC tong: §f" + gc.totalCount()
                + " lan (" + gc.totalTimeMs() + "ms) §7| Gan nhat: §e" + gc.lastDeltaMs() + "ms (" + gc.lastGcName() + ")");

        StringBuilder worldLine = new StringBuilder();
        for (World w : Bukkit.getWorlds()) {
            if (!worldLine.isEmpty()) worldLine.append(" | ");
            worldLine.append(w.getName()).append(": ").append(w.getLoadedChunks().length).append(" chunk (E=")
                    .append(w.getEntityCount()).append(")");
        }
        msg(sender, "§7Chunks: §f" + worldLine);

        sendTopEntitiesList(sender, 5);
        sendTopChunksList(sender, 5);

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        msg(sender, "§7Nguoi choi (" + players.size() + "):");
        if (players.isEmpty()) {
            msg(sender, "  §7(khong co nguoi choi online)");
        } else {
            for (Player p : players) {
                PingTracker.PingStats ps = pings.getStats(p);
                String tag = PlatformDetector.isBedrock(p) ? "§b[Bedrock]" : "§a[Java]";
                msg(sender, "  " + tag + " §f" + p.getName() + " §7— §e" + ps.current() + "ms §7(avg "
                        + ps.avg() + ", jit " + ps.jitter() + ", view=" + p.getViewDistance() + ")");
            }
        }
    }

    private void handleTopChunks(CommandSender sender, String[] args) {
        int limit = config.getTopChunksLimit();
        if (args.length >= 2) {
            try {
                limit = Math.max(1, Math.min(50, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
            }
        }
        msg(sender, "§6=== TOP " + limit + " CHUNK NANG NHAT (E + Hopper + TE) ===");
        sendTopChunksList(sender, limit);
    }

    private void sendTopChunksList(CommandSender sender, int limit) {
        record ChunkWeight(String world, int cx, int cz, int entities, int hoppers, int tiles, int score) {}
        List<ChunkWeight> list = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            for (Chunk c : w.getLoadedChunks()) {
                int ec = c.getEntities().length;
                BlockState[] tes = c.getTileEntities(false);
                int hoppers = 0;
                for (BlockState bs : tes) {
                    if (bs instanceof Hopper) hoppers++;
                }
                int score = ec + tes.length * 2 + hoppers * 2;
                if (score >= 4) {
                    list.add(new ChunkWeight(w.getName(), c.getX(), c.getZ(), ec, hoppers, tes.length, score));
                }
            }
        }
        list.sort((a, b) -> Integer.compare(b.score(), a.score()));
        if (list.isEmpty()) {
            msg(sender, "  §aKhong co chunk nang.");
            return;
        }
        for (int i = 0; i < Math.min(limit, list.size()); i++) {
            ChunkWeight cw = list.get(i);
            msg(sender, "  §7" + (i + 1) + ". §f" + cw.world()
                    + " §7chunk(§f" + cw.cx() + "," + cw.cz() + "§7) [block ~"
                    + (cw.cx() * 16 + 8) + " " + (cw.cz() * 16 + 8) + "]"
                    + " E=§e" + cw.entities() + " §7Hopper=§c" + cw.hoppers() + " §7TE=§b" + cw.tiles());
        }
    }

    private void handleTopEntities(CommandSender sender) {
        msg(sender, "§6=== TOP ENTITY DANG NAP ===");
        sendTopEntitiesList(sender, 15);
        msg(sender, "§7Chan spawn: §f" + entityOptimizer.getBlockedSpawns()
                + " §7| Auto-merge item: §f" + entityOptimizer.getMergedItems()
                + " §7| Trim item cu: §f" + entityOptimizer.getTrimmedItems()
                + " §7| Mob AI tam nghi: §f" + entityOptimizer.getPausedMobCount());
    }

    private void sendTopEntitiesList(CommandSender sender, int limit) {
        Map<String, Integer> counts = new HashMap<>();
        int total = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                counts.merge(e.getType().name(), 1, Integer::sum);
                total++;
            }
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(counts.entrySet());
        top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(limit, top.size()); i++) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(top.get(i).getKey()).append("=").append(top.get(i).getValue());
        }
        msg(sender, "§7Top Entity (" + total + " tong): §f" + (sb.isEmpty() ? "(khong co)" : sb));
    }

    private void sendSpikes(CommandSender sender) {
        List<SpikeDetector.SpikeRecord> list = spikes.getHistory();
        msg(sender, "§6=== LICH SU SPIKE (>=" + (int) config.getSpikeThresholdMs() + "ms, " + list.size() + " gan nhat) ===");
        if (list.isEmpty()) {
            msg(sender, "§aChua ghi nhan cu giat nao ke tu khi bat server!");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            SpikeDetector.SpikeRecord r = list.get(i);
            msg(sender, String.format(Locale.ROOT,
                    "§7%2d. [§f%s§7] §c%.1fms §7— %s", i + 1, r.time(), r.durationMs(), r.cause()));
        }
    }

    private void sendPing(CommandSender sender) {
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        msg(sender, "§6=== PING & JITTER (" + players.size() + " nguoi choi) ===");
        if (players.isEmpty()) {
            msg(sender, "§7Khong co nguoi choi online.");
            return;
        }
        for (Player p : players) {
            PingTracker.PingStats ps = pings.getStats(p);
            String tag = PlatformDetector.isBedrock(p) ? "§b[Bedrock]" : "§a[Java]";
            String col = switch (ps.quality()) {
                case "Tot" -> "§a";
                case "On" -> "§e";
                case "Dao dong" -> "§6";
                default -> "§c";
            };
            msg(sender, tag + " §f" + p.getName() + " §7| ping: §f" + ps.current() + "ms §7(avg " + ps.avg()
                    + ", " + ps.min() + "-" + ps.max() + ") | jitter: §e" + ps.jitter() + "ms §7| "
                    + col + ps.quality() + " §7| v=" + p.getViewDistance() + " s=" + p.getSimulationDistance());
        }
    }

    private void handleClean(CommandSender sender, String mode) {
        EntityOptimizer.CleanResult res = entityOptimizer.clean(mode, false);
        msg(sender, "§a[TSOpt] Da don dep (" + mode + "): §f" + res.totalRemoved()
                + " §7(items=" + res.items() + ", xp=" + res.xp() + ", proj=" + res.projectiles()
                + ") | §bBao ve an toan: " + res.protectedCount());
    }

    private void handleEmergency(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "§6[TSOpt Emergency] §7Che do: §f" + emergency.getMode().name()
                    + " §7| Trang thai: " + (emergency.isActive() ? "§cDANG BAT" : "§aBINH THUONG")
                    + " §7| So lan kich hoat: §e" + emergency.getActivationCount());
            msg(sender, "§7Dung: /tsopt emergency <auto|on|off>");
            return;
        }
        String mode = args[1].toLowerCase(Locale.ROOT);
        switch (mode) {
            case "on" -> {
                emergency.setMode(EmergencyWatchdog.Mode.FORCE_ON);
                msg(sender, "§c[TSOpt] Da EP BAT che do cuu ho khan cap!");
            }
            case "off" -> {
                emergency.setMode(EmergencyWatchdog.Mode.FORCE_OFF);
                msg(sender, "§a[TSOpt] Da TAT che do cuu ho khan cap va khoi phuc cau hinh cu!");
            }
            case "auto" -> {
                emergency.setMode(EmergencyWatchdog.Mode.AUTO);
                msg(sender, "§a[TSOpt] Da dat che do cuu ho sang TU DONG (auto)!");
            }
            default -> msg(sender, "§c[TSOpt] Chon: /tsopt emergency <auto|on|off>");
        }
    }

    private void handlePreset(CommandSender sender, String preset) {
        List<String> available = config.getAvailablePresets();
        if (preset.isEmpty()) {
            msg(sender, "§e[TSOpt] Preset: " + String.join(" | ", available)
                    + " (dang dung: §f" + config.getActivePreset() + "§e)");
            return;
        }
        if (!config.applyPreset(preset)) {
            msg(sender, "§c[TSOpt] Khong co preset '" + preset + "'. Chon: " + String.join(", ", available));
            return;
        }
        plugin.applyLiveSettings();
        msg(sender, "§a[TSOpt] Da ap dung preset §f" + preset.toLowerCase(Locale.ROOT)
                + " §a(view=" + config.getViewDistanceMin() + "-" + config.getViewDistanceMax()
                + ", sim=" + config.getSimDistanceMin() + "-" + config.getSimDistanceMax()
                + ", maxEnt=" + config.getMaxEntitiesPerChunk()
                + ", maxItem=" + config.getMaxItemsPerChunk() + ")!");
    }

    private void handleShortSet(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "§e[TSOpt] Dung: /tsopt set <key> <value>");
            msg(sender, "§7Keys nhanh: " + String.join(", ", OptimizerConfig.SHORT_SET_KEYS));
            msg(sender, "§7Hoac sua bat ky khoa nao: /tsopt config set <key.path> <value>");
            return;
        }
        String err = config.setValue(args[1], args[2]);
        if (err != null) {
            msg(sender, "§c[TSOpt] " + err);
            return;
        }
        plugin.applyLiveSettings();
        msg(sender, "§a[TSOpt] Da dat §f" + args[1] + " = " + args[2] + " §a(luu & ap dung ngay)!");
    }

    private void handleConfig(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "§e[TSOpt] Dung: /tsopt config <list [nhanh]|get <key>|set <key> <val>|reset [key]>");
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> {
                String prefix = args.length >= 3 ? args[2] : "";
                List<String> keys = config.listKeys(prefix);
                msg(sender, "§6=== CONFIG KEYS (" + keys.size() + (prefix.isEmpty() ? "" : ", filter=" + prefix) + ") ===");
                int shown = 0;
                for (String k : keys) {
                    msg(sender, "§7- §f" + k + " §7= §e" + config.getByPath(k));
                    if (++shown >= 40) {
                        msg(sender, "§7... (con " + (keys.size() - shown) + " khoa, dung /tsopt config list <nhanh> de loc)");
                        break;
                    }
                }
            }
            case "get" -> {
                if (args.length < 3) {
                    msg(sender, "§e[TSOpt] Dung: /tsopt config get <key.path>");
                    return;
                }
                Object val = config.getByPath(args[2]);
                msg(sender, val == null
                        ? "§c[TSOpt] Khong tim thay khoa: " + args[2]
                        : "§a[TSOpt] §f" + args[2] + " §7= §e" + val);
            }
            case "set" -> {
                if (args.length < 4) {
                    msg(sender, "§e[TSOpt] Dung: /tsopt config set <key.path> <value>");
                    return;
                }
                String value = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                String err = config.setByPath(args[2], value);
                if (err != null) {
                    msg(sender, "§c[TSOpt] " + err);
                    return;
                }
                plugin.applyLiveSettings();
                msg(sender, "§a[TSOpt] Da cap nhat §f" + args[2] + " §7= §e" + config.getByPath(args[2]) + " §a(da luu & ap dung ngay)!");
            }
            case "reset" -> {
                String path = args.length >= 3 ? args[2] : "all";
                String err = config.resetByPath(path);
                if (err != null) {
                    msg(sender, "§c[TSOpt] " + err);
                    return;
                }
                plugin.applyLiveSettings();
                msg(sender, "§a[TSOpt] Da khoi phuc mac dinh cho: §f" + path + "§a!");
            }
            default -> msg(sender, "§e[TSOpt] Dung: /tsopt config <list|get|set|reset>");
        }
    }

    private void handleWorld(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "§e[TSOpt] Dung: /tsopt world <ten_world|all> <status|view|sim|send-view|spawn-limit|spawn-ticks|gamerule> ...");
            return;
        }
        String targetName = args[1];
        List<World> targets = new ArrayList<>();
        if (targetName.equalsIgnoreCase("all")) {
            targets.addAll(Bukkit.getWorlds());
        } else {
            World w = Bukkit.getWorld(targetName);
            if (w == null) {
                msg(sender, "§c[TSOpt] Khong tim thay world '" + targetName + "'.");
                return;
            }
            targets.add(w);
        }

        String action = args[2].toLowerCase(Locale.ROOT);
        if (action.equals("status")) {
            for (World w : targets) {
                msg(sender, "§6[World " + w.getName() + "] §7view=§f" + w.getViewDistance()
                        + " §7sim=§f" + w.getSimulationDistance()
                        + " §7send-view=§f" + w.getSendViewDistance()
                        + " §7chunks=§f" + w.getLoadedChunks().length
                        + " §7entities=§f" + w.getEntityCount()
                        + " §7monsterLimit=§e" + w.getSpawnLimit(SpawnCategory.MONSTER)
                        + " §7animalLimit=§e" + w.getSpawnLimit(SpawnCategory.ANIMAL));
            }
            return;
        }

        if (args.length < 4) {
            msg(sender, "§e[TSOpt] Thieu gia tri cho /tsopt world " + targetName + " " + action);
            return;
        }

        try {
            switch (action) {
                case "view" -> {
                    int v = clamp(Integer.parseInt(args[3]), 2, 16);
                    for (World w : targets) w.setViewDistance(v);
                    worldTuning.persistWorldKey(targetName, "view-distance", v);
                    msg(sender, "§a[TSOpt] " + targetName + " view-distance = §f" + v + " §a(da luu config.yml)");
                }
                case "sim" -> {
                    int v = clamp(Integer.parseInt(args[3]), 2, 12);
                    for (World w : targets) w.setSimulationDistance(v);
                    worldTuning.persistWorldKey(targetName, "simulation-distance", v);
                    msg(sender, "§a[TSOpt] " + targetName + " simulation-distance = §f" + v + " §a(da luu config.yml)");
                }
                case "send-view" -> {
                    int v = clamp(Integer.parseInt(args[3]), 2, 16);
                    for (World w : targets) w.setSendViewDistance(v);
                    worldTuning.persistWorldKey(targetName, "send-view-distance", v);
                    msg(sender, "§a[TSOpt] " + targetName + " send-view-distance = §f" + v + " §a(da luu config.yml)");
                }
                case "spawn-limit" -> {
                    if (args.length < 5) {
                        msg(sender, "§e[TSOpt] Dung: /tsopt world <world|all> spawn-limit <" + String.join("|", WorldTuningManager.SPAWN_CATEGORIES) + "> <so>");
                        return;
                    }
                    SpawnCategory cat = WorldTuningManager.parseCategory(args[3]);
                    if (cat == null) {
                        msg(sender, "§c[TSOpt] Loai spawn khong hop le: " + args[3]);
                        return;
                    }
                    int val = Math.max(0, Integer.parseInt(args[4]));
                    for (World w : targets) w.setSpawnLimit(cat, val);
                    worldTuning.persistWorldKey(targetName, "spawn-limits." + cat.name().toLowerCase(Locale.ROOT), val);
                    msg(sender, "§a[TSOpt] " + targetName + " spawn-limit " + cat.name() + " = §f" + val + " §a(da luu config.yml)");
                }
                case "spawn-ticks" -> {
                    if (args.length < 5) {
                        msg(sender, "§e[TSOpt] Dung: /tsopt world <world|all> spawn-ticks <" + String.join("|", WorldTuningManager.SPAWN_CATEGORIES) + "> <ticks>");
                        return;
                    }
                    SpawnCategory cat = WorldTuningManager.parseCategory(args[3]);
                    if (cat == null) {
                        msg(sender, "§c[TSOpt] Loai spawn khong hop le: " + args[3]);
                        return;
                    }
                    int val = Math.max(1, Integer.parseInt(args[4]));
                    for (World w : targets) w.setTicksPerSpawns(cat, val);
                    worldTuning.persistWorldKey(targetName, "ticks-per-spawns." + cat.name().toLowerCase(Locale.ROOT), val);
                    msg(sender, "§a[TSOpt] " + targetName + " spawn-ticks " + cat.name() + " = §f" + val + " §a(da luu config.yml)");
                }
                case "gamerule" -> {
                    if (args.length < 5) {
                        msg(sender, "§e[TSOpt] Dung: /tsopt world <world|all> gamerule <ten_rule> <value>");
                        return;
                    }
                    String rule = args[3];
                    String rawVal = args[4];
                    for (World w : targets) {
                        String err = worldTuning.applyGameRule(w, rule, rawVal);
                        if (err != null) {
                            msg(sender, "§c[TSOpt] " + err);
                            return;
                        }
                    }
                    Object saveVal = rawVal.equalsIgnoreCase("true") || rawVal.equalsIgnoreCase("false")
                            ? Boolean.parseBoolean(rawVal)
                            : tryParseIntOrString(rawVal);
                    worldTuning.persistWorldKey(targetName, "gamerules." + rule, saveVal);
                    msg(sender, "§a[TSOpt] " + targetName + " gamerule " + rule + " = §f" + saveVal + " §a(da luu config.yml)");
                }
                default -> msg(sender, "§e[TSOpt] Hanh dong world khong hop le: " + action);
            }
        } catch (NumberFormatException e) {
            msg(sender, "§c[TSOpt] Gia tri so khong hop le!");
        }
    }

    private void handlePlayer(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "§e[TSOpt] Dung: /tsopt player <ten> <view|sim> <so> | /tsopt player <ten> reset");
            return;
        }
        String pName = args[1];
        String action = args[2].toLowerCase(Locale.ROOT);
        Player p = Bukkit.getPlayerExact(pName);

        if (action.equals("reset")) {
            config.clearPlayerOverride(pName);
            if (p != null && p.isOnline()) {
                distanceManager.applySinglePlayer(p, config.getBedrockMaxViewDistance(), config.getBedrockMaxSimDistance(),
                        config.getElytraThrottleViewDistance(), elytraThrottle.getThrottledIds().contains(p.getUniqueId()));
            }
            msg(sender, "§a[TSOpt] Da xoa ghi de view/sim cho nguoi choi §f" + pName + "§a.");
            return;
        }
        if (args.length < 4) {
            msg(sender, "§e[TSOpt] Thieu so chunk cho /tsopt player " + pName + " " + action);
            return;
        }
        try {
            int val = Integer.parseInt(args[3]);
            if (action.equals("view")) {
                val = clamp(val, 2, 16);
                config.setPlayerOverride(pName, "view", val);
                if (p != null && p.isOnline()) {
                    p.setViewDistance(val);
                    p.setSendViewDistance(clamp(val + config.getSendViewDistanceOffset(), 2, 16));
                }
                msg(sender, "§a[TSOpt] Da dat view-distance rieng cho §f" + pName + " = " + val
                        + (p == null ? " §7(luu config, ap dung khi vao game)" : " §a(ap dung ngay!)"));
            } else if (action.equals("sim")) {
                val = clamp(val, 2, 12);
                config.setPlayerOverride(pName, "sim", val);
                if (p != null && p.isOnline()) {
                    p.setSimulationDistance(val);
                }
                msg(sender, "§a[TSOpt] Da dat simulation-distance rieng cho §f" + pName + " = " + val
                        + (p == null ? " §7(luu config, ap dung khi vao game)" : " §a(ap dung ngay!)"));
            } else {
                msg(sender, "§e[TSOpt] Chon view | sim | reset");
            }
        } catch (NumberFormatException e) {
            msg(sender, "§c[TSOpt] So chunk khong hop le: " + args[3]);
        }
    }

    private void msg(CommandSender sender, String legacyText) {
        Component c = LEGACY.deserialize(legacyText);
        sender.sendMessage(c);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("touchsmp.optimizer")) return List.of();
        if (args.length == 1) return filter(SUBS, args[0]);
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "clean" -> filter(CLEAN_MODES, args[1]);
                case "emergency" -> filter(EMERGENCY_MODES, args[1]);
                case "preset" -> filter(config.getAvailablePresets(), args[1]);
                case "set" -> filter(OptimizerConfig.SHORT_SET_KEYS, args[1]);
                case "config", "cfg" -> filter(CONFIG_ACTIONS, args[1]);
                case "world", "w" -> {
                    List<String> names = new ArrayList<>();
                    names.add("all");
                    for (World w : Bukkit.getWorlds()) names.add(w.getName());
                    yield filter(names, args[1]);
                }
                case "player", "p" -> {
                    List<String> names = new ArrayList<>();
                    for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                    yield filter(names, args[1]);
                }
                default -> List.of();
            };
        }
        if (args.length == 3) {
            if (sub.equals("config") || sub.equals("cfg")) {
                String a = args[1].toLowerCase(Locale.ROOT);
                if (a.equals("get") || a.equals("set") || a.equals("reset")) {
                    return filter(config.listKeys(""), args[2]);
                }
                if (a.equals("list")) {
                    return filter(Arrays.asList("general", "telemetry", "dynamic-distance", "elytra-chunk-throttle",
                            "entities", "distant-mob-ai-throttle", "auto-emergency", "redstone-and-hoppers",
                            "chunks", "worlds", "presets"), args[2]);
                }
            }
            if (sub.equals("world") || sub.equals("w")) return filter(WORLD_ACTIONS, args[2]);
            if (sub.equals("player") || sub.equals("p")) return filter(PLAYER_ACTIONS, args[2]);
            if (sub.equals("set")) {
                String k = args[1].toLowerCase(Locale.ROOT);
                if (k.equals("dynamic-distance") || k.equals("elytra-throttle") || k.equals("item-merge")
                        || k.equals("mob-ai-throttle") || k.equals("redstone-anti-clock")
                        || k.equals("hopper-monitor") || k.equals("unload-empty") || k.equals("auto-emergency")) {
                    return filter(Arrays.asList("true", "false"), args[2]);
                }
            }
        }
        if (args.length == 4 && (sub.equals("world") || sub.equals("w"))) {
            String act = args[2].toLowerCase(Locale.ROOT);
            if (act.equals("spawn-limit") || act.equals("spawn-ticks")) {
                return filter(WorldTuningManager.SPAWN_CATEGORIES, args[3]);
            }
            if (act.equals("gamerule")) {
                List<String> rules = new ArrayList<>();
                for (GameRule<?> r : GameRule.values()) rules.add(r.getName());
                return filter(rules, args[3]);
            }
        }
        if (args.length == 4 && (sub.equals("config") || sub.equals("cfg")) && args[1].equalsIgnoreCase("set")) {
            Object cur = config.getByPath(args[2]);
            if (cur instanceof Boolean) return filter(Arrays.asList("true", "false"), args[3]);
        }
        return List.of();
    }

    private static Object tryParseIntOrString(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return s;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static List<String> filter(List<String> src, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String s : src) {
            if (s.toLowerCase(Locale.ROOT).startsWith(p)) out.add(s);
        }
        return out;
    }
}
