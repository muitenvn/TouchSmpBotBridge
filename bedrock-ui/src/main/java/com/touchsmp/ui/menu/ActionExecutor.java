package com.touchsmp.ui.menu;

import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.model.MenuAction;
import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuDefinition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.BiConsumer;

public class ActionExecutor {
    private final JavaPlugin plugin;
    private final LangManager lang;
    private final BiConsumer<Player, String> menuOpener;

    public ActionExecutor(JavaPlugin plugin, LangManager lang, BiConsumer<Player, String> menuOpener) {
        this.plugin = plugin;
        this.lang = lang;
        this.menuOpener = menuOpener;
    }

    public void execute(Player player, MenuDefinition menu, MenuButton button) {
        if (player == null || button == null) return;
        if (button.hasPermission() && !player.hasPermission(button.permission())) {
            player.sendMessage(lang.msg("no-permission"));
            return;
        }
        // Always run actions cleanly on the main Bukkit thread
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            for (MenuAction action : button.actions()) {
                if (action == null) continue;
                String val = replaceVars(action.value(), player);
                switch (action.type()) {
                    case CLOSE -> player.closeInventory();
                    case MESSAGE -> player.sendMessage(lang.color(val));
                    case PLAYER_COMMAND -> {
                        if (!val.isEmpty()) {
                            player.performCommand(val);
                        }
                    }
                    case CONSOLE_COMMAND -> {
                        if (!val.isEmpty()) {
                            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), val);
                        }
                    }
                    case OPEN_MENU -> {
                        if (!val.isEmpty()) {
                            menuOpener.accept(player, val);
                        }
                    }
                }
            }
        });
    }

    private String replaceVars(String raw, Player player) {
        if (raw == null) return "";
        return raw
                .replace("{player}", player.getName())
                .replace("{uuid}", player.getUniqueId().toString());
    }
}
