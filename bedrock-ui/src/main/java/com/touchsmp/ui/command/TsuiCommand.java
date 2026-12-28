package com.touchsmp.ui.command;

import com.touchsmp.ui.TouchSmpBedrockUIPlugin;
import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.menu.MenuManager;
import com.touchsmp.ui.menu.MenuRenderer;
import com.touchsmp.ui.model.MenuDefinition;
import com.touchsmp.ui.pack.BedrockPackGenerator;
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

public class TsuiCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = Arrays.asList("reload", "pack", "open", "list");

    private final TouchSmpBedrockUIPlugin plugin;
    private final LangManager lang;
    private final MenuManager menus;
    private final MenuRenderer renderer;

    public TsuiCommand(TouchSmpBedrockUIPlugin plugin, LangManager lang, MenuManager menus, MenuRenderer renderer) {
        this.plugin = plugin;
        this.lang = lang;
        this.menus = menus;
        this.renderer = renderer;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("touchsmp.ui.admin") && !(args.length >= 2 && args[0].equalsIgnoreCase("open") && args.length == 2)) {
            sender.sendMessage(lang.msg("no-permission"));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(lang.msg("usage"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("touchsmp.ui.admin")) {
                    sender.sendMessage(lang.msg("no-permission"));
                    return true;
                }
                plugin.reloadAll();
                sender.sendMessage(lang.msg("reloaded",
                        "lang", lang.getActiveLang(),
                        "count", String.valueOf(menus.getMenus().size())));
            }
            case "pack" -> {
                if (!sender.hasPermission("touchsmp.ui.admin")) {
                    sender.sendMessage(lang.msg("no-permission"));
                    return true;
                }
                try {
                    BedrockPackGenerator.BuildResult res = plugin.rebuildPack(true);
                    sender.sendMessage(lang.msg("pack-built",
                            "file", res.packFile().getName(),
                            "version", res.version(),
                            "menus", String.valueOf(res.menuCount()),
                            "variants", String.valueOf(res.variantCount())));
                    if (plugin.isLastCopySucceeded()) {
                        sender.sendMessage(lang.msg("pack-copied-geyser",
                                "path", "plugins/Geyser-Spigot/packs/" + res.packFile().getName()));
                    } else {
                        sender.sendMessage(lang.msg("pack-geyser-missing",
                                "file", res.packFile().getPath()));
                    }
                } catch (Exception e) {
                    sender.sendMessage(lang.msg("pack-failed", "error", e.getMessage()));
                }
            }
            case "open" -> {
                if (args.length < 2) {
                    sender.sendMessage(lang.msg("usage"));
                    return true;
                }
                MenuDefinition menu = menus.getMenu(args[1]);
                if (menu == null) {
                    sender.sendMessage(lang.msg("menu-not-found", "menu", args[1]));
                    return true;
                }
                Player target;
                if (args.length >= 3) {
                    if (!sender.hasPermission("touchsmp.ui.admin")) {
                        sender.sendMessage(lang.msg("no-permission"));
                        return true;
                    }
                    target = Bukkit.getPlayerExact(args[2]);
                    if (target == null) {
                        sender.sendMessage(lang.msg("player-not-found", "player", args[2]));
                        return true;
                    }
                } else {
                    if (!(sender instanceof Player p)) {
                        sender.sendMessage(lang.msg("player-only"));
                        return true;
                    }
                    target = p;
                }
                renderer.open(target, menu);
                if (args.length >= 3 && !target.equals(sender)) {
                    sender.sendMessage(lang.msg("menu-opened", "menu", menu.id(), "player", target.getName()));
                }
            }
            case "list" -> {
                sender.sendMessage(lang.msg("menu-list-header", "count", String.valueOf(menus.getMenus().size())));
                for (MenuDefinition m : menus.getMenus()) {
                    sender.sendMessage(lang.get("messages.menu-list-item",
                            "id", m.id(),
                            "command", m.command().isEmpty() ? "-" : m.command(),
                            "platform", m.platform(),
                            "buttons", String.valueOf(m.buttons().size())));
                }
            }
            default -> sender.sendMessage(lang.msg("usage"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : SUBS) {
                if (s.startsWith(p)) out.add(s);
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("open")) {
            String p = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (MenuDefinition m : menus.getMenus()) {
                if (m.id().toLowerCase(Locale.ROOT).startsWith(p)) out.add(m.id());
            }
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("open") && sender.hasPermission("touchsmp.ui.admin")) {
            String p = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player pl : Bukkit.getOnlinePlayers()) {
                if (pl.getName().toLowerCase(Locale.ROOT).startsWith(p)) out.add(pl.getName());
            }
            return out;
        }
        return List.of();
    }
}
