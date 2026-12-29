package com.touchsmp.ui.menu;

import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.config.PluginConfig;
import com.touchsmp.ui.model.MenuAction;
import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuDefinition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.BiConsumer;

public class ActionExecutor {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final BiConsumer<Player, String> menuOpener;

    public ActionExecutor(JavaPlugin plugin, PluginConfig config, LangManager lang, BiConsumer<Player, String> menuOpener) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.menuOpener = menuOpener;
    }

    public void execute(Player player, MenuDefinition menu, MenuButton button) {
        execute(player, menu, button, false);
    }

    public void execute(Player player, MenuDefinition menu, MenuButton button, boolean fromBedrockForm) {
        if (player == null || button == null) return;
        if (button.hasPermission() && !player.hasPermission(button.permission())) {
            player.sendMessage(lang.msg("no-permission"));
            return;
        }

        Runnable task = () -> {
            if (!player.isOnline()) return;
            for (MenuAction action : button.actions()) {
                if (action == null) continue;
                String val = replaceVars(action.value(), player);
                switch (action.type()) {
                    case CLOSE -> {
                        // Bedrock SimpleForm is already closing when validResultHandler fires;
                        // skip closeInventory() to avoid interfering with chained forms like /bot or /homes.
                        if (!fromBedrockForm) {
                            player.closeInventory();
                        } else if (config.isDebugClicks()) {
                            plugin.getLogger().info("[DEBUG] Skip closeInventory() for Bedrock form click player=" + player.getName());
                        }
                    }
                    case MESSAGE -> player.sendMessage(lang.color(val));
                    case PLAYER_COMMAND -> {
                        String cmd = stripLeadingSlash(val);
                        if (!cmd.isEmpty()) {
                            boolean ok = player.performCommand(cmd);
                            if (config.isDebugClicks()) {
                                plugin.getLogger().info("[DEBUG] PLAYER_COMMAND player=" + player.getName()
                                        + " menu=" + menu.id() + " btn=" + button.id()
                                        + " cmd='/" + cmd + "' ok=" + ok);
                            }
                        }
                    }
                    case CONSOLE_COMMAND -> {
                        String cmd = stripLeadingSlash(val);
                        if (!cmd.isEmpty()) {
                            boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
                            if (config.isDebugClicks()) {
                                plugin.getLogger().info("[DEBUG] CONSOLE_COMMAND player=" + player.getName()
                                        + " menu=" + menu.id() + " btn=" + button.id()
                                        + " cmd='" + cmd + "' ok=" + ok);
                            }
                        }
                    }
                    case OPEN_MENU -> {
                        if (!val.isEmpty()) {
                            if (config.isDebugClicks()) {
                                plugin.getLogger().info("[DEBUG] OPEN_MENU player=" + player.getName()
                                        + " menu=" + menu.id() + " btn=" + button.id()
                                        + " target='" + val + "'");
                            }
                            menuOpener.accept(player, val);
                        }
                    }
                }
            }
        };

        long delayTicks = fromBedrockForm ? config.getActionDelayTicks() : 0L;
        if (delayTicks > 0L) {
            Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    private String stripLeadingSlash(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.startsWith("/")) {
            s = s.substring(1).trim();
        }
        return s;
    }

    private String replaceVars(String raw, Player player) {
        if (raw == null) return "";
        return raw
                .replace("{player}", player.getName())
                .replace("{uuid}", player.getUniqueId().toString());
    }
}
