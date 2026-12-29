package com.touchsmp.bridge.command;

import com.touchsmp.bridge.TouchSmpBotPlugin;
import com.touchsmp.bridge.action.BotActionService;
import com.touchsmp.bridge.api.BotApiService;
import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.hud.BotHudService;
import com.touchsmp.bridge.item.RemoteItemService;
import com.touchsmp.bridge.kit.BotKitService;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Unified /bot command handler (aliases: /b, /tsmp, /botmenu) with strict whitelist-only
 * enforcement, kit/give commands, and hidden tab completion.
 */
public class BotCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "quick", "nodes", "health", "pos", "players", "invapi", "near", "waypoint",
            "kit", "give", "item", "hud", "ping", "status", "synccmds",
            "tp", "here", "inv", "switch", "cmd", "chat",
            "allow", "block", "unblock", "unbind", "list", "reload"
    );

    private final TouchSmpBotPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final BotApiService api;
    private final BotActionService actions;
    private final BotKitService kits;
    private final RemoteItemService remoteItem;
    private final BotHudService hud;

    public BotCommand(
            TouchSmpBotPlugin plugin,
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions,
            BotKitService kits,
            RemoteItemService remoteItem,
            BotHudService hud
    ) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.api = api;
        this.actions = actions;
        this.kits = kits;
        this.remoteItem = remoteItem;
        this.hud = hud;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return handleConsole(sender, args);
        }

        if (!guard.isAuthorized(player, true, "/" + label)) {
            player.sendMessage(lang.msg("no-permission"));
            return true;
        }

        if (args.length == 0) {
            plugin.openMenuFor(player, false);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "quick", "q" -> plugin.openMenuFor(player, true);
            case "nodes", "node" -> player.sendMessage(api.buildNodesReport(true));
            case "health", "hp" -> api.fetchHealthApi(player);
            case "pos" -> api.fetchPosApi(player);
            case "players" -> api.fetchPlayersApi(player);
            case "invapi" -> api.fetchInventoryApi(player);
            case "near" -> {
                String r = args.length >= 2 ? args[1].trim() : "";
                api.sendCommand(player, actions.getNearCommand(r));
            }
            case "waypoint", "wp" -> {
                String wpArgs = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "";
                api.sendCommand(player, actions.getWaypointCommand(wpArgs));
            }
            case "kit", "kits" -> {
                if (args.length < 2) {
                    plugin.openKitsMenuFor(player);
                    return true;
                }
                ParsedTarget pt = parseBotTarget(args, 2);
                String targetBot = pt.targetBot();
                BotKitService.DeliveryMode mode = kits.getPlayerMode(player);
                for (String tok : pt.rest()) {
                    BotKitService.DeliveryMode parsed = parseStrictDeliveryMode(tok);
                    if (parsed != null) {
                        mode = parsed;
                    } else if (targetBot == null) {
                        // Support trailing bare bot name: /bot kit pvp-full MinhKhoiVN
                        targetBot = tok;
                    }
                }
                kits.giveKit(player, args[1].trim(), mode, null, targetBot);
            }
            case "give" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-give"));
                    return true;
                }
                ParsedTarget pt = parseBotTarget(args, 2);
                String targetBot = pt.targetBot();
                int amount = 1;
                boolean gotAmount = false;
                BotKitService.DeliveryMode mode = kits.getPlayerMode(player);
                for (String tok : pt.rest()) {
                    if (!gotAmount) {
                        try {
                            amount = Integer.parseInt(tok);
                            gotAmount = true;
                            continue;
                        } catch (NumberFormatException ignored) {
                            // fall through to check mode or trailing bot name
                        }
                    }
                    BotKitService.DeliveryMode parsed = parseStrictDeliveryMode(tok);
                    if (parsed != null) {
                        mode = parsed;
                    } else if (targetBot == null) {
                        targetBot = tok;
                    } else if (!gotAmount) {
                        player.sendMessage(lang.msg("usage-give"));
                        return true;
                    }
                }
                kits.giveCustomItem(player, args[1].trim(), amount, false, false, false, mode, targetBot);
            }
            case "item", "remote" -> remoteItem.giveRemoteItem(player);
            case "hud" -> hud.toggle(player);
            case "ping" -> api.handshake(player, null);
            case "synccmds", "synccommands" -> api.syncCommandsFromBackend(player, config.getActiveNode());
            case "status" -> {
                com.touchsmp.bridge.api.BotNode node = config.getActiveNode();
                player.sendMessage(actions.getStatusSummary(player)
                        + "\n§7Node: §f" + node.getId() + " §e" + node.getTypeBadge() + " §7(" + node.getHostOnly() + ")"
                        + "\n" + lang.get("status.key-source", "source", config.getNodeKeySource(node)));
            }
            case "tp" -> {
                ParsedTarget pt = parseBotTarget(args, 1);
                String targetBot = pt.targetBot() != null ? pt.targetBot() : (pt.rest().isEmpty() ? null : pt.rest().get(0));
                actions.teleportPlayerToBot(player, targetBot);
            }
            case "here" -> {
                ParsedTarget pt = parseBotTarget(args, 1);
                String targetBot = pt.targetBot() != null ? pt.targetBot() : (pt.rest().isEmpty() ? null : pt.rest().get(0));
                actions.teleportBotToPlayer(player, targetBot);
            }
            case "inv", "tui" -> {
                ParsedTarget pt = parseBotTarget(args, 1);
                String targetBot = pt.targetBot() != null ? pt.targetBot() : (pt.rest().isEmpty() ? null : pt.rest().get(0));
                actions.openBotInventory(player, targetBot);
            }
            case "switch" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-switch"));
                    return true;
                }
                String target = args[1].trim();
                String resolved = actions.setActiveBotName(target);
                String display = resolved.equalsIgnoreCase(target) ? resolved : (resolved + " (node " + target + ")");
                player.sendMessage(lang.msg("switched-bot", "bot", display));
            }
            case "reload" -> {
                plugin.reloadAll();
                player.sendMessage(lang.msg("reloaded", "lang", lang.getActiveLang()));
            }
            case "allow" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-allow"));
                    return true;
                }
                String target = args[1].trim();
                guard.allowPlayer(target);
                player.sendMessage(lang.msg("allowed-added", "target", target));
            }
            case "block" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-block"));
                    return true;
                }
                String target = args[1].trim();
                guard.blockPlayer(target);
                player.sendMessage(lang.msg("blocked-added", "target", target));
            }
            case "unblock" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-unblock"));
                    return true;
                }
                String target = args[1].trim();
                boolean ok = guard.unblockPlayer(target);
                player.sendMessage(lang.msg(ok ? "unblocked-ok" : "unblocked-missing", "target", target));
            }
            case "unbind" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-unbind"));
                    return true;
                }
                String target = args[1].trim();
                boolean ok = guard.unbindUuid(target);
                player.sendMessage(lang.msg(ok ? "unbind-ok" : "unbind-missing", "target", target));
            }
            case "list" -> {
                List<String> allowed = guard.getAllowedPlayers();
                List<String> blocked = guard.getBlockedPlayers();
                String empty = lang.get("messages.empty-list");
                player.sendMessage(lang.msg("list-allowed", "list", allowed.isEmpty() ? empty : String.join(", ", allowed)));
                player.sendMessage(lang.msg("list-blocked", "list", blocked.isEmpty() ? empty : String.join(", ", blocked)));
            }
            case "cmd" -> {
                ParsedTarget pt = parseBotTarget(args, 1);
                if (pt.rest().isEmpty()) {
                    player.sendMessage(lang.msg("usage-cmd"));
                    return true;
                }
                api.sendCommandToBot(player, pt.targetBot(), String.join(" ", pt.rest()), null);
            }
            case "chat" -> {
                ParsedTarget pt = parseBotTarget(args, 1);
                if (pt.rest().isEmpty()) {
                    player.sendMessage(lang.msg("usage-chat"));
                    return true;
                }
                String text = String.join(" ", pt.rest());
                if (pt.targetBot() != null) {
                    api.sendCommandToBot(player, pt.targetBot(), config.getMappedCommand("chat", "!chat") + " " + text, null);
                } else {
                    api.sendQuickChatApi(player, text);
                }
            }
            default -> plugin.openMenuFor(player, false);
        }
        return true;
    }

    private record ParsedTarget(String targetBot, List<String> rest) {}

    private static ParsedTarget parseBotTarget(String[] args, int startIdx) {
        String target = null;
        List<String> rest = new ArrayList<>();
        for (int i = startIdx; i < args.length; i++) {
            String tok = args[i] == null ? "" : args[i].trim();
            if (tok.isEmpty()) continue;
            if (tok.equalsIgnoreCase("--bot") && i + 1 < args.length) {
                String next = args[++i].trim();
                if (!next.isEmpty()) target = next;
                continue;
            }
            if (tok.toLowerCase(Locale.ROOT).startsWith("bot=")) {
                String val = tok.substring(4).trim();
                if (!val.isEmpty()) target = val;
                continue;
            }
            rest.add(tok);
        }
        return new ParsedTarget(target, rest);
    }

    private static BotKitService.DeliveryMode parseStrictDeliveryMode(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.equals("drop") || s.equals("tha") || s.equals("survival")) return BotKitService.DeliveryMode.DROP;
        if (s.equals("direct") || s.equals("give") || s.equals("inv")) return BotKitService.DeliveryMode.DIRECT;
        return null;
    }

    private boolean handleConsole(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("allow")) {
            guard.allowPlayer(args[1].trim());
            sender.sendMessage("[Bot] Allowed: " + args[1].trim());
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("block")) {
            guard.blockPlayer(args[1].trim());
            sender.sendMessage("[Bot] Blocked: " + args[1].trim());
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("unblock")) {
            boolean ok = guard.unblockPlayer(args[1].trim());
            sender.sendMessage("[Bot] " + (ok ? "Unblocked: " : "Not in blocklist: ") + args[1].trim());
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("unbind")) {
            boolean ok = guard.unbindUuid(args[1].trim());
            sender.sendMessage("[Bot] " + (ok ? "Unbound UUID for: " : "No bound UUID for: ") + args[1].trim());
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("switch")) {
            String target = args[1].trim();
            String resolved = actions.setActiveBotName(target);
            String display = resolved.equalsIgnoreCase(target) ? resolved : (resolved + " (node " + target + ")");
            sender.sendMessage("[Bot] Active bot switched to: " + display);
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            sender.sendMessage("[Bot] Allowed: " + guard.getAllowedPlayers());
            sender.sendMessage("[Bot] Blocked: " + guard.getBlockedPlayers());
            return true;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("nodes") || args[0].equalsIgnoreCase("node"))) {
            sender.sendMessage(api.buildNodesReport(false));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("status")) {
            com.touchsmp.bridge.api.BotNode node = config.getActiveNode();
            sender.sendMessage("[Bot] Active=" + actions.getActiveBotName()
                    + " | Node=" + node.getId() + " " + node.getTypeBadge()
                    + " | ApiState=" + api.getNodeState(node)
                    + " | KeySource=" + config.getNodeKeySource(node)
                    + " | BotRuntime=" + api.getCachedState().runtimeStatus);
            return true;
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("synccmds") || args[0].equalsIgnoreCase("synccommands"))) {
            api.syncCommandsFromBackend(null, config.getActiveNode());
            sender.sendMessage("[Bot] Syncing commands from GET /api/mod/commands (" + config.getActiveNode().getId() + ")...");
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadAll();
            sender.sendMessage("[Bot] Reloaded config.yml, kits.yml, secrets.yml & lang/" + lang.getActiveLang() + ".yml!");
            return true;
        }
        sender.sendMessage("Console usage: /bot <allow|block|unblock|unbind|switch> <name> | nodes | synccmds | list | status | reload");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (sender instanceof Player player && !guard.isAuthorized(player)) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix)) out.add(sub);
            }
            return out;
        }
        if (args.length >= 2 && args[args.length - 2].equalsIgnoreCase("--bot")) {
            String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String b : config.getKnownBots()) {
                if (b.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(b);
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix) && !out.contains(p.getName())) {
                    out.add(p.getName());
                }
            }
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("kit") || sub.equals("kits")) {
                List<String> out = new ArrayList<>();
                for (BotKitService.KitDefinition k : kits.getKits()) {
                    if (k.id().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(k.id());
                }
                return out;
            }
            if (sub.equals("give")) {
                List<String> out = new ArrayList<>();
                for (List<String> grp : kits.getQuickGroups().values()) {
                    for (String mat : grp) {
                        if (mat.toLowerCase(Locale.ROOT).startsWith(prefix) && !out.contains(mat)) out.add(mat);
                    }
                }
                return out;
            }
            if (sub.equals("switch") || sub.equals("tp") || sub.equals("here") || sub.equals("inv") || sub.equals("tui")) {
                List<String> out = new ArrayList<>();
                if (!sub.equals("switch") && "--bot".startsWith(prefix)) out.add("--bot");
                for (String b : config.getKnownBots()) {
                    if (b.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(b);
                }
                return out;
            }
            if (sub.equals("cmd") || sub.equals("chat")) {
                if ("--bot".startsWith(prefix)) return List.of("--bot");
            }
            if (sub.equals("allow") || sub.equals("block") || sub.equals("unblock") || sub.equals("unbind")) {
                List<String> out = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(p.getName());
                }
                return out;
            }
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("kit") || args[0].equalsIgnoreCase("kits"))) {
            List<String> out = new ArrayList<>(Arrays.asList("direct", "drop", "--bot"));
            out.addAll(config.getKnownBots());
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return Arrays.asList("1", "8", "16", "32", "64", "--bot");
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            return Arrays.asList("direct", "drop", "--bot");
        }
        return List.of();
    }
}
