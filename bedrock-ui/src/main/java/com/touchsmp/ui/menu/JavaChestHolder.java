package com.touchsmp.ui.menu;

import com.touchsmp.ui.model.MenuButton;
import com.touchsmp.ui.model.MenuDefinition;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class JavaChestHolder implements InventoryHolder {
    private final MenuDefinition menu;
    private final Map<Integer, MenuButton> slotButtons = new HashMap<>();
    private Inventory inventory;

    public JavaChestHolder(MenuDefinition menu) {
        this.menu = menu;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public MenuDefinition getMenu() {
        return menu;
    }

    public void setButton(int slot, MenuButton button) {
        slotButtons.put(slot, button);
    }

    public MenuButton getButton(int slot) {
        return slotButtons.get(slot);
    }
}
