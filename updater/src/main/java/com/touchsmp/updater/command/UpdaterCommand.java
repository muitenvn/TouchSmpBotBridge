package com.touchsmp.updater.command;

import com.touchsmp.updater.TouchSmpAutoUpdaterPlugin;
import com.touchsmp.updater.config.LangManager;
import com.touchsmp.updater.config.UpdaterConfig;
import com.touchsmp.updater.core.PluginInstaller;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class UpdaterCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = Arrays.asList("check", "download", "status", "apply", "reload");

    private final TouchSmpAutoUpdaterPlugin plugin;
    private final UpdaterConfig config;
    private final LangManager lang;
    private final PluginInstaller installer;

    public UpdaterCommand(
            TouchSmpAutoUpdaterPlugin plugin,
            UpdaterConfig config,
            LangManager lang,
            PluginInstaller installer
    ) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.installer = installer;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("touchsmp.updater")) {
            sender.sendMessage(lang.msg("no-permission"));
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "check" -> {
                if (!config.isEnabled()) {
                    sender.sendMessage(lang.msg("disabled"));
                    return true;
                }
                plugin.checkAllAsync(sender, false);
            }
            case "download", "dl" -> {
                if (!config.isEnabled()) {
                    sender.sendMessage(lang.msg("disabled"));
                    return true;
                }
                plugin.checkAllAsync(sender, true);
            }
            case "apply" -> {
                int count = installer.getPendingCount();
                if (count <= 0) {
                    sender.sendMessage(lang.msg("apply-none"));
                } else {
                    sender.sendMessage(lang.msg("apply-scheduled", "count", String.valueOf(count)));
                }
            }
            case "status" -> {
                sender.sendMessage(lang.msg("status-header",
                        "version", PluginInstaller.getOwnVersion(plugin),
                        "enabled", String.valueOf(config.isEnabled()),
                        "count", String.valueOf(config.getTargets().size())));
                for (TouchSmpAutoUpdaterPlugin.TargetStatus s : plugin.getStatuses()) {
                    sender.sendMessage(lang.get("messages.status-item",
                            "name", s.name(),
                            "current", s.current(),
                            "latest", s.latest(),
                            "staged", s.staged(),
                            "state", s.state()));
                }
            }
            case "reload" -> {
                plugin.reloadAll();
                sender.sendMessage(lang.msg("reloaded",
                        "lang", lang.getActiveLang(),
                        "count", String.valueOf(config.getTargets().size())));
            }
            default -> sender.sendMessage(lang.msg("usage"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("touchsmp.updater")) return List.of();
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : SUBS) {
                if (s.startsWith(p)) out.add(s);
            }
            return out;
        }
        return List.of();
    }
}
