package com.touchsmp.ui.model;

import org.bukkit.Material;

import java.util.List;

public record MenuButton(
        String id,
        String label,
        String subtext,
        String icon,
        Material javaMaterial,
        String permission,
        List<MenuAction> actions
) {
    public boolean hasPermission() {
        return permission != null && !permission.trim().isEmpty();
    }
}
