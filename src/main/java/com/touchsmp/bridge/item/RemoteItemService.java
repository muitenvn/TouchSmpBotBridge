package com.touchsmp.bridge.item;

import com.touchsmp.bridge.config.LangManager;
import com.touchsmp.bridge.config.PluginConfig;
import com.touchsmp.bridge.security.AccessGuard;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * PDC-tagged Remote control item that stays valid across language changes and cannot
 * be forged with an anvil. Includes debounce to eliminate Bedrock double-trigger events.
 */
public class RemoteItemService implements Listener {
    private final PluginConfig config;
    private final LangManager lang;
    private final AccessGuard guard;
    private final NamespacedKey remoteKey;
    private final BiConsumer<Player, Boolean> openHandler;
    private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();

    public RemoteItemService(
            JavaPlugin plugin,
            PluginConfig config,
            LangManager lang,
            AccessGuard guard,
            BiConsumer<Player, Boolean> openHandler
    ) {
        this.config = config;
        this.lang = lang;
        this.guard = guard;
        this.remoteKey = new NamespacedKey(plugin, "bot_remote");
        this.openHandler = openHandler;
    }

    public ItemStack createRemoteItem() {
        ItemStack item = new ItemStack(config.getRemoteMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(lang.get("remote-item.name"));
            meta.setLore(lang.getList("remote-item.lore"));
            meta.getPersistentDataContainer().set(remoteKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public void giveRemoteItem(Player player) {
        if (!guard.isAuthorized(player, true, "remote.give")) return;
        player.getInventory().addItem(createRemoteItem());
        player.sendMessage(lang.msg("remote-given", "item", lang.get("remote-item.name")));
    }

    public boolean isRemoteItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte tag = meta.getPersistentDataContainer().get(remoteKey, PersistentDataType.BYTE);
        return tag != null && tag == (byte) 1;
    }

    @EventHandler
    public void onUseRemote(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action act = event.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (!isRemoteItem(item)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!guard.isAuthorized(player, true, "remote.use")) {
            player.sendMessage(lang.msg("no-permission-remote"));
            return;
        }

        long now = System.currentTimeMillis();
        Long last = cooldowns.get(player.getUniqueId());
        if (last != null && now - last < config.getRemoteCooldownMs()) {
            return;
        }
        cooldowns.put(player.getUniqueId(), now);

        openHandler.accept(player, player.isSneaking());
    }

    @EventHandler
    public void onDropRemote(PlayerDropItemEvent event) {
        if (!config.isRemotePreventDrop()) return;
        if (isRemoteItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(lang.msg("remote-drop-blocked"));
        }
    }

    @EventHandler
    public void onCraftWithRemote(PrepareItemCraftEvent event) {
        if (!config.isRemotePreventCraft()) return;
        for (ItemStack item : event.getInventory().getMatrix()) {
            if (isRemoteItem(item)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }
}
