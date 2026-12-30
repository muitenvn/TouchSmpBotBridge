package com.touchsmp.optimizer.command;

import com.touchsmp.optimizer.TouchSmpOptimizerPlugin;
import com.touchsmp.optimizer.config.OptimizerConfig;
import com.touchsmp.optimizer.telemetry.PingTracker;
import com.touchsmp.optimizer.telemetry.PlatformDetector;
import com.touchsmp.optimizer.telemetry.SpikeDetector;
import com.touchsmp.optimizer.tuning.DynamicDistanceManager;
import com.touchsmp.optimizer.tuning.ElytraChunkThrottle;
import com.touchsmp.optimizer.tuning.EntityOptimizer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * Console & in-game administration command /tsopt with concise Vietnamese output
 * (zero broken emojis on Bedrock/mobile consoles).
 */
public class OptimizerCommand implements CommandExecutor, TabCompleter {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final List<String> SUBS = Arrays.asList("report", "spikes", "ping", "clean", "preset", "set", "status", "reload");
    private static final List<String> CLEAN_MODES = Arrays.asList("all", "items", "xp", "projectiles");

    private final TouchSmpOptimizerPlugin plugin;
    private final OptimizerConfig config;
    private final SpikeDetector spikes;
    private final PingTracker pings;
    private final DynamicDistanceManager distanceManager;
    private final ElytraChunkThrottle elytraThrottle;
    private final EntityOptimizer entityOptimizer;

    public OptimizerCommand(
            TouchSmpOptimizerPlugin plugin,
            OptimizerConfig config,
            SpikeDetector spikes,
            PingTracker pings,
            DynamicDistanceManager distanceManager,
            ElytraChunkThrottle elytraThrottle,
            EntityOptimizer entityOptimizer
    ) {
        this.plugin = plugin;
        this.config = config;
        this.spikes = spikes;
        this.pings = pings;
        this.distanceManager = distanceManager;
        this.elytraThrottle = elytraThrottle;
        this.entityOptimizer = entityOptimizer;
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
            case "clean" -> handleClean(sender, args.length >= 2 ? args[1] : "all");
            case "preset" -> handlePreset(sender, args.length >= 2 ? args[1] : "");
            case "set" -> handleSet(sender, args);
            case "reload" -> {
                plugin.reloadAll();
                msg(sender, "§a[TSOpt] Da tai lai config.yml & ap dung lai gioi han view/sim!");
            }
            case "status" -> sendStatus(sender);
            default -> msg(sender, "§e[TSOpt] Dung: /tsopt [report|spikes|ping|clean|preset|set|status|reload]");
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
                    .append("/s=").append(w.getSimulationDistance()).append(")");
        }
        msg(sender, "§6=== TouchSmpOptimizer v" + plugin.getPluginMeta().getVersion()
                + " §7| preset: §f" + config.getActivePreset() + " §6===");
        msg(sender, String.format(Locale.ROOT,
                "§7TPS: §a%.1f/%.1f/%.1f §7| MSPT: §favg %.1f / p95 %.1f / max %.1f ms",
                tps[0], tps[1], tps[2], mspt.avg(), mspt.p95(), mspt.max()));
        msg(sender, "§7World: §f" + worlds + " §7| Chunks: §f" + totalChunks + " §7| Entities: §f" + totalEntities);
        msg(sender, "§7Bedrock max view: §b" + (config.getBedrockMaxViewDistance() <= 0 ? "OFF" : config.getBedrockMaxViewDistance())
                + " §7| Spike nguong: §e" + (int) config.getSpikeThresholdMs() + "ms §7(" + spikes.getHistory().size() + " ghi nhan)");
        msg(sender, "§7Dang throttle Elytra: §f" + elytraThrottle.getThrottledCount()
                + " §7| Mob AI tam nghi: §f" + entityOptimizer.getPausedMobCount());
    }

    private void sendReport(CommandSender sender) {
        double[] tps = Bukkit.getTPS();
        SpikeDetector.MsptStats mspt = spikes.getMsptStats();
        SpikeDetector.GcSnapshot gc = spikes.getGcSnapshot();
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = rt.maxMemory() / (1024L * 1024L);

        msg(sender, "§6=== BAO CAO HIEU NANG TOUCHSMP OPTIMIZER ===");
        msg(sender, String.format(Locale.ROOT,
                "§7TPS (1m/5m/15m): §a%.2f §7/ §a%.2f §7/ §a%.2f",
                tps[0], tps[1], tps[2]));
        msg(sender, String.format(Locale.ROOT,
                "§7MSPT (200 tick): §favg %.1fms §7| §ep95 %.1fms §7| §cmax %.1fms",
                mspt.avg(), mspt.p95(), mspt.max()));
        msg(sender, "§7RAM: §f" + usedMb + "MB / " + maxMb + "MB §7| GC tong: §f" + gc.totalCount()
                + " lan (" + gc.totalTimeMs() + "ms) §7| Gan nhat: §e" + gc.lastDeltaMs() + "ms (" + gc.lastGcName() + ")");

        Map<String, Integer> entityCounts = new HashMap<>();
        record ChunkWeight(String world, int x, int z, int entities, int tiles, int score) {}
        List<ChunkWeight> heavyChunks = new ArrayList<>();
        StringBuilder worldLine = new StringBuilder();
        for (World w : Bukkit.getWorlds()) {
            Chunk[] chunks = w.getLoadedChunks();
            if (!worldLine.isEmpty()) worldLine.append(" | ");
            worldLine.append(w.getName()).append(": ").append(chunks.length).append(" chunk (E=")
                    .append(w.getEntityCount()).append(")");
            for (Chunk c : chunks) {
                int ec = c.getEntities().length;
                int te = c.getTileEntities(false).length;
                int score = ec + te * 2;
                if (score >= 8) {
                    heavyChunks.add(new ChunkWeight(w.getName(), c.getX(), c.getZ(), ec, te, score));
                }
            }
            for (Entity e : w.getEntities()) {
                entityCounts.merge(e.getType().name(), 1, Integer::sum);
            }
        }
        msg(sender, "§7Chunks: §f" + worldLine);

        // Top 5 entity types
        List<Map.Entry<String, Integer>> topEnt = new ArrayList<>(entityCounts.entrySet());
        topEnt.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        StringBuilder entStr = new StringBuilder();
        for (int i = 0; i < Math.min(5, topEnt.size()); i++) {
            if (!entStr.isEmpty()) entStr.append(", ");
            entStr.append(topEnt.get(i).getKey()).append("=").append(topEnt.get(i).getValue());
        }
        msg(sender, "§7Top 5 Entity: §f" + (entStr.isEmpty() ? "(khong co)" : entStr));

        // Top 5 heaviest chunks
        heavyChunks.sort((a, b) -> Integer.compare(b.score(), a.score()));
        msg(sender, "§7Top 5 Chunk nang:");
        if (heavyChunks.isEmpty()) {
            msg(sender, "  §aKhong co chunk nang (>= 8 diem).");
        } else {
            for (int i = 0; i < Math.min(5, heavyChunks.size()); i++) {
                ChunkWeight cw = heavyChunks.get(i);
                msg(sender, "  §7" + (i + 1) + ". §f" + cw.world() + " (" + cw.x() + ", " + cw.z()
                        + ") §7[block≈" + (cw.x() * 16 + 8) + "," + (cw.z() * 16 + 8)
                        + "] E=§e" + cw.entities() + " §7TE=§b" + cw.tiles());
            }
        }

        // Players online with Java/Bedrock tag & ping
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
                    + col + ps.quality() + " §7| view=" + p.getViewDistance());
        }
    }

    private void handleClean(CommandSender sender, String mode) {
        EntityOptimizer.CleanResult res = entityOptimizer.clean(mode);
        msg(sender, "§a[TSOpt] Da don dep (" + mode + "): §f" + res.totalRemoved()
                + " §7(items=" + res.items() + ", xp=" + res.xp() + ", proj=" + res.projectiles()
                + ") | §bBao ve an toan: " + res.protectedCount());
    }

    private void handlePreset(CommandSender sender, String preset) {
        if (preset.isEmpty()) {
            msg(sender, "§e[TSOpt] Preset: " + String.join(" | ", OptimizerConfig.PRESETS)
                    + " (dang dung: §f" + config.getActivePreset() + "§e)");
            return;
        }
        if (!config.applyPreset(preset)) {
            msg(sender, "§c[TSOpt] Khong co preset '" + preset + "'. Chon: " + String.join(", ", OptimizerConfig.PRESETS));
            return;
        }
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());
        msg(sender, "§a[TSOpt] Da ap dung preset §f" + preset.toLowerCase(Locale.ROOT)
                + " §a(view=" + config.getViewDistanceMin() + "-" + config.getViewDistanceMax()
                + ", sim=" + config.getSimDistanceMin() + "-" + config.getSimDistanceMax()
                + ", bedrock-view=" + config.getBedrockMaxViewDistance()
                + ", spike=" + (int) config.getSpikeThresholdMs() + "ms)!");
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (args.length < 3) {
            msg(sender, "§e[TSOpt] Dung: /tsopt set <key> <value>");
            msg(sender, "§7Keys: " + String.join(", ", OptimizerConfig.SET_KEYS));
            return;
        }
        String err = config.setValue(args[1], args[2]);
        if (err != null) {
            msg(sender, "§c[TSOpt] " + err);
            return;
        }
        distanceManager.applyImmediateCaps(elytraThrottle.getThrottledIds());
        if (!config.isMobAiThrottleEnabled()) {
            entityOptimizer.restoreAllMobs();
        }
        msg(sender, "§a[TSOpt] Da dat §f" + args[1] + " = " + args[2] + " §a(luu & ap dung ngay)!");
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
            if (sub.equals("clean")) return filter(CLEAN_MODES, args[1]);
            if (sub.equals("preset")) return filter(OptimizerConfig.PRESETS, args[1]);
            if (sub.equals("set")) return filter(OptimizerConfig.SET_KEYS, args[1]);
        }
        if (args.length == 3 && sub.equals("set")) {
            String k = args[1].toLowerCase(Locale.ROOT);
            if (k.equals("dynamic-distance") || k.equals("elytra-throttle") || k.equals("item-merge")
                    || k.equals("xp-merge") || k.equals("mob-ai-throttle")) {
                return filter(Arrays.asList("true", "false"), args[2]);
            }
        }
        return List.of();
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
