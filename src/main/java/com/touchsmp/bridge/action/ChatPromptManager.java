package com.touchsmp.bridge.action;

import com.touchsmp.bridge.config.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Provides safe, expiring chat-input prompts so Java Edition players have
 * full free-text input parity with Bedrock CustomForm dialogs.
 */
public class ChatPromptManager implements Listener {
    private static final long TIMEOUT_MS = 60_000L;

    private record PromptSession(Consumer<String> onSubmit, Runnable onCancel, long expiresAt) {}

    private final JavaPlugin plugin;
    private final LangManager lang;
    private final Map<UUID, PromptSession> pending = new ConcurrentHashMap<>();

    public ChatPromptManager(JavaPlugin plugin, LangManager lang) {
        this.plugin = plugin;
        this.lang = lang;
    }

    public void prompt(Player player, String promptMessage, Consumer<String> onSubmit, Runnable onCancel) {
        player.closeInventory();
        pending.put(player.getUniqueId(), new PromptSession(onSubmit, onCancel, System.currentTimeMillis() + TIMEOUT_MS));
        player.sendMessage(promptMessage);
        player.sendMessage(lang.msg("prompt-hint"));
    }

    public void clear(UUID uuid) {
        pending.remove(uuid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PromptSession session = pending.get(uuid);
        if (session == null) return;

        if (System.currentTimeMillis() > session.expiresAt()) {
            pending.remove(uuid);
            return;
        }

        event.setCancelled(true);
        pending.remove(uuid);
        String msg = event.getMessage().trim();
        Player player = event.getPlayer();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            if (msg.equalsIgnoreCase("cancel") || msg.equalsIgnoreCase("huy") || msg.equalsIgnoreCase("!cancel")) {
                player.sendMessage(lang.msg("prompt-cancelled"));
                if (session.onCancel() != null) session.onCancel().run();
                return;
            }
            if (session.onSubmit() != null) {
                session.onSubmit().accept(msg);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
