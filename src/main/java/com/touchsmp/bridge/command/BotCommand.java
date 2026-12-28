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
import com.touchsmp.bridge.update.ServerAutoUpdater;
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
 * enforcement, kit/give commands, server-v* auto-update checks, and hidden tab completion.
 */
public class BotCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "quick", "kit", "give", "item", "hud", "ping", "status",
            "tp", "here", "inv", "switch", "cmd", "chat", "update",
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
    private final ServerAutoUpdater autoUpdater;

    public BotCommand(
            TouchSmpBotPlugin plugin,
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BotApiService api,
            BotActionService actions,
            BotKitService kits,
            RemoteItemService remoteItem,
            BotHudService hud,
            ServerAutoUpdater autoUpdater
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
        this.autoUpdater = autoUpdater;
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
            case "kit", "kits" -> {
                if (args.length < 2) {
                    plugin.openKitsMenuFor(player);
                    return true;
                }
                BotKitService.DeliveryMode mode = args.length >= 3
                        ? BotKitService.DeliveryMode.parse(args[2], kits.getPlayerMode(player))
                        : kits.getPlayerMode(player);
                kits.giveKit(player, args[1].trim(), mode, null);
            }
            case "give" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-give"));
                    return true;
                }
                int amount = 1;
                if (args.length >= 3) {
                    try {
                        amount = Integer.parseInt(args[2].trim());
                    } catch (NumberFormatException e) {
                        player.sendMessage(lang.msg("usage-give"));
                        return true;
                    }
                }
                BotKitService.DeliveryMode mode = args.length >= 4
                        ? BotKitService.DeliveryMode.parse(args[3], kits.getPlayerMode(player))
                        : kits.getPlayerMode(player);
                kits.giveCustomItem(player, args[1].trim(), amount, false, false, false, mode);
            }
            case "item", "remote" -> remoteItem.giveRemoteItem(player);
            case "hud" -> hud.toggle(player);
            case "ping" -> api.handshake(player, null);
            case "status" -> player.sendMessage(actions.getStatusSummary(player)
                    + "\n" + lang.get("status.key-source", "source", config.getApiKeySource()));
            case "tp" -> actions.teleportPlayerToBot(player);
            case "here" -> actions.teleportBotToPlayer(player);
            case "inv", "tui" -> actions.openBotInventory(player);
            case "switch" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-switch"));
                    return true;
                }
                String target = args[1].trim();
                actions.setActiveBotName(target);
                player.sendMessage(lang.msg("switched-bot", "bot", target));
            }
            case "update" -> {
                String mode = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "check";
                if (mode.equals("status")) {
                    player.sendMessage(lang.msg("update-status",
                            "current", autoUpdater.getCurrentVersion(),
                            "available", autoUpdater.getAvailableVersion().isEmpty() ? "-" : autoUpdater.getAvailableVersion(),
                            "staged", autoUpdater.getStagedVersion().isEmpty() ? "-" : autoUpdater.getStagedVersion(),
                            "status", autoUpdater.getLastStatus()));
                } else if (mode.equals("download") || mode.equals("dl")) {
                    player.sendMessage(lang.msg("update-checking"));
                    autoUpdater.checkForUpdates(player, true);
                } else {
                    player.sendMessage(lang.msg("update-checking"));
                    autoUpdater.checkForUpdates(player, config.isUpdateAutoDownload());
                }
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
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-cmd"));
                    return true;
                }
                api.sendCommand(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }
            case "chat" -> {
                if (args.length < 2) {
                    player.sendMessage(lang.msg("usage-chat"));
                    return true;
                }
                String cChat = config.getMappedCommand("chat", "!chat");
                api.sendCommand(player, cChat + " " + String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }
            default -> plugin.openMenuFor(player, false);
        }
        return true;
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
            actions.setActiveBotName(args[1].trim());
            sender.sendMessage("[Bot] Active bot switched to: " + args[1].trim());
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            sender.sendMessage("[Bot] Allowed: " + guard.getAllowedPlayers());
            sender.sendMessage("[Bot] Blocked: " + guard.getBlockedPlayers());
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("[Bot] Active=" + actions.getActiveBotName()
                    + " | ApiState=" + api.getApiState()
                    + " | KeySource=" + config.getApiKeySource()
                    + " | BotRuntime=" + api.getCachedState().runtimeStatus
                    + " | Update=" + autoUpdater.getLastStatus());
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("update")) {
            String mode = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "check";
            if (mode.equals("status")) {
                sender.sendMessage("[AutoUpdate] Current=" + autoUpdater.getCurrentVersion()
                        + " | Available=" + (autoUpdater.getAvailableVersion().isEmpty() ? "-" : autoUpdater.getAvailableVersion())
                        + " | Staged=" + (autoUpdater.getStagedVersion().isEmpty() ? "-" : autoUpdater.getStagedVersion())
                        + " | Status=" + autoUpdater.getLastStatus());
            } else {
                autoUpdater.checkForUpdates(sender, mode.equals("download") || mode.equals("dl") || config.isUpdateAutoDownload());
            }
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadAll();
            sender.sendMessage("[Bot] Reloaded config.yml, kits.yml, secrets.yml & lang/" + lang.getActiveLang() + ".yml!");
            return true;
        }
        sender.sendMessage("Console usage: /bot <allow|block|unblock|unbind|switch> <name> | list | status | update [check|download|status] | reload");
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
            if (sub.equals("update")) {
                List<String> out = new ArrayList<>();
                for (String opt : Arrays.asList("check", "download", "status")) {
                    if (opt.startsWith(prefix)) out.add(opt);
                }
                return out;
            }
            if (sub.equals("switch")) {
                List<String> out = new ArrayList<>();
                for (String b : config.getKnownBots()) {
                    if (b.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(b);
                }
                return out;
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
            return Arrays.asList("direct", "drop");
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            return Arrays.asList("1", "8", "16", "32", "64");
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("give")) {
            return Arrays.asList("direct", "drop");
        }
        return List.of();
    }
}
