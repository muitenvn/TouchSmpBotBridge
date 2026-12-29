package com.touchsmp.ui.menu;

import com.touchsmp.ui.config.LangManager;
import com.touchsmp.ui.config.PluginConfig;
import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuDefinition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.response.result.InvalidFormResponseResult;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders YAML menus natively per platform:
 * - Bedrock (MCPE): Floodgate SimpleForm tagged with an invisible layout flag prefix
 *   so server_form.json transforms it into custom multi-column/grid/staggered UI.
 *   Safely degrades to clean vanilla SimpleForm if client did not download the pack!
 * - Java Edition: Classic Chest GUI (never forces Bedrock Forms on Java).
 */
public class MenuRenderer implements Listener {
    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final LangManager lang;
    private final ActionExecutor executor;
    private final boolean floodgateEnabled;

    public MenuRenderer(JavaPlugin plugin, PluginConfig config, LangManager lang, ActionExecutor executor, boolean floodgateEnabled) {
        this.plugin = plugin;
        this.config = config;
        this.lang = lang;
        this.executor = executor;
        this.floodgateEnabled = floodgateEnabled;
    }

    public boolean isBedrockPlayer(Player player) {
        if (!floodgateEnabled || player == null) return false;
        try {
            return FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    public void open(Player player, MenuDefinition menu) {
        if (player == null || menu == null) return;
        boolean bedrock = isBedrockPlayer(player);

        if (bedrock && !menu.supportsBedrock()) {
            player.sendMessage(lang.msg("bedrock-unsupported"));
            return;
        }
        if (!bedrock && !menu.supportsJava()) {
            player.sendMessage(lang.msg("java-unsupported"));
            return;
        }

        if (bedrock) {
            openBedrockForm(player, menu);
        } else {
            openJavaChest(player, menu);
        }
    }

    private void openBedrockForm(Player player, MenuDefinition menu) {
        List<String> orderedIds = menu.getOrderedButtonIds();
        boolean slotMode = "slot".equals(config.getPermissionHideMode());

        List<MenuButton> sentButtons = new ArrayList<>();
        List<String> visibleIds = new ArrayList<>();

        for (String id : orderedIds) {
            MenuButton btn = menu.buttons().get(id);
            if (btn == null) continue;
            boolean allowed = !btn.hasPermission() || player.hasPermission(btn.permission());
            if (allowed) {
                sentButtons.add(btn);
                visibleIds.add(id);
            } else if (slotMode) {
                // Keep index aligned inside slot mode
                sentButtons.add(null);
            }
        }

        String variantKey = slotMode
                ? menu.computeVariantKeyForVisible(orderedIds)
                : menu.computeVariantKeyForVisible(visibleIds);

        String flaggedTitle = menu.getVariantFlag(variantKey) + lang.color(menu.title());
        SimpleForm.Builder form = SimpleForm.builder().title(flaggedTitle);

        if (menu.subtitle() != null && !menu.subtitle().isEmpty()) {
            form.content(lang.color(menu.subtitle()));
        }

        for (MenuButton btn : sentButtons) {
            if (btn == null) {
                form.button("");
                continue;
            }
            String text = lang.color(btn.label());
            if (btn.subtext() != null && !btn.subtext().trim().isEmpty()) {
                text = text + "\n" + lang.color(btn.subtext());
            }
            if (btn.icon() != null && !btn.icon().trim().isEmpty()) {
                form.button(text, FormImage.Type.PATH, btn.icon().trim());
            } else {
                form.button(text);
            }
        }

        if (config.isDebugClicks()) {
            StringBuilder mapInfo = new StringBuilder();
            for (int i = 0; i < sentButtons.size(); i++) {
                if (i > 0) mapInfo.append(", ");
                MenuButton b = sentButtons.get(i);
                mapInfo.append(i).append('=').append(b != null ? b.id() : "EMPTY");
            }
            plugin.getLogger().info("[DEBUG] Sending SimpleForm player=" + player.getName()
                    + " menu=" + menu.id() + " variant=" + variantKey
                    + " buttons=" + sentButtons.size() + " [" + mapInfo + "]");
        }

        form.validResultHandler(response -> {
            int idx = response.clickedButtonId();
            if (idx >= 0 && idx < sentButtons.size()) {
                MenuButton clicked = sentButtons.get(idx);
                if (config.isDebugClicks()) {
                    String btnText = response.clickedButton() != null && response.clickedButton().text() != null
                            ? response.clickedButton().text().replace("\n", " | ")
                            : "";
                    plugin.getLogger().info("[DEBUG] SimpleForm VALID player=" + player.getName()
                            + " menu=" + menu.id() + " clickedButtonId=" + idx
                            + "/" + sentButtons.size()
                            + " btn=" + (clicked != null ? clicked.id() : "NULL")
                            + " text='" + btnText + "'");
                }
                if (clicked != null) {
                    executor.execute(player, menu, clicked, true);
                }
            } else {
                plugin.getLogger().warning("[DEBUG] SimpleForm OUT-OF-RANGE player=" + player.getName()
                        + " menu=" + menu.id() + " clickedButtonId=" + idx
                        + " size=" + sentButtons.size());
            }
        });

        form.closedOrInvalidResultHandler(result -> {
            if (result instanceof InvalidFormResponseResult<?> invalid) {
                plugin.getLogger().warning("[DEBUG] SimpleForm INVALID player=" + player.getName()
                        + " menu=" + menu.id()
                        + " componentIndex=" + invalid.componentIndex()
                        + " error='" + invalid.errorMessage() + "'");
            } else if (config.isDebugClicks()) {
                plugin.getLogger().info("[DEBUG] SimpleForm " + result.responseType()
                        + " player=" + player.getName() + " menu=" + menu.id());
            }
        });

        try {
            FloodgateApi.getInstance().sendForm(player.getUniqueId(), form.build());
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed to send Bedrock form for menu=" + menu.id() + ": " + t.getMessage());
            // Ultra-safe fallback: never leave player stuck
            openJavaChest(player, menu);
        }
    }

    private void openJavaChest(Player player, MenuDefinition menu) {
        int rows = Math.max(1, Math.min(6, menu.javaRows()));
        int size = rows * 9;
        JavaChestHolder holder = new JavaChestHolder(menu);
        Inventory inv = Bukkit.createInventory(holder, size, lang.color(menu.title()));
        holder.setInventory(inv);

        // Fill clean glass border
        ItemStack filler = new ItemStack(config.getJavaFillerMaterial());
        ItemMeta fm = filler.getItemMeta();
        if (fm != null) {
            fm.setDisplayName(" ");
            filler.setItemMeta(fm);
        }
        for (int i = 0; i < size; i++) {
            inv.setItem(i, filler);
        }

        List<String> orderedIds = menu.getOrderedButtonIds();
        int autoSlot = 10;
        for (String id : orderedIds) {
            MenuButton btn = menu.buttons().get(id);
            if (btn == null) continue;
            if (btn.hasPermission() && !player.hasPermission(btn.permission())) {
                continue;
            }
            int slot = menu.javaSlots().getOrDefault(id, -1);
            if (slot < 0 || slot >= size) {
                while (autoSlot < size - 1 && (autoSlot % 9 == 0 || autoSlot % 9 == 8)) {
                    autoSlot++;
                }
                if (autoSlot >= size) continue;
                slot = autoSlot++;
            }

            ItemStack item = new ItemStack(btn.javaMaterial());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(lang.color(btn.label()));
                if (btn.subtext() != null && !btn.subtext().trim().isEmpty()) {
                    List<String> lore = new ArrayList<>();
                    for (String line : btn.subtext().replace("\\n", "\n").split("\n")) {
                        lore.add(lang.color(line));
                    }
                    meta.setLore(lore);
                }
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                item.setItemMeta(meta);
            }
            inv.setItem(slot, item);
            holder.setButton(slot, btn);
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getInventory().getHolder() instanceof JavaChestHolder holder)) return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getInventory()) {
            return;
        }
        MenuButton btn = holder.getButton(event.getSlot());
        if (btn != null) {
            executor.execute(player, holder.getMenu(), btn, false);
        }
    }
}
