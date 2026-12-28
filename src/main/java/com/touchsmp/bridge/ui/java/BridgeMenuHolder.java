package com.touchsmp.bridge.ui.java;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/**
 * Type-safe InventoryHolder for Java Chest GUIs. Eliminates fragile title-string matching
 * and binds click handlers directly to the exact rendered slot.
 */
public class BridgeMenuHolder implements InventoryHolder {
    private final Map<Integer, Runnable> actions = new HashMap<>();
    private Inventory inventory;

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void bind(int slot, Runnable action) {
        if (action != null) actions.put(slot, action);
    }

    public boolean trigger(int slot) {
        Runnable action = actions.get(slot);
        if (action == null) return false;
        action.run();
        return true;
    }
}
