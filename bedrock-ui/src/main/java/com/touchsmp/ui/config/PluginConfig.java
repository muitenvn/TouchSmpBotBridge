package com.touchsmp.ui.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

public class PluginConfig {
    private final JavaPlugin plugin;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
    }

    public FileConfiguration raw() {
        return plugin.getConfig();
    }

    public String getLanguage() {
        String l = raw().getString("language", "vi");
        return (l == null || l.trim().isEmpty()) ? "vi" : l.trim().toLowerCase(Locale.ROOT);
    }

    public String getDefaultPlatform() {
        return raw().getString("default-platform", "both").trim().toLowerCase(Locale.ROOT);
    }

    public boolean isDebugClicks() {
        return raw().getBoolean("debug-clicks", false);
    }

    public long getActionDelayTicks() {
        return Math.max(0L, Math.min(40L, raw().getLong("action-delay-ticks", 2L)));
    }

    public String getPackName() {
        return raw().getString("pack.name", "TouchSmpBedrockUI");
    }

    public String getPackDescription() {
        return raw().getString("pack.description", "Custom horizontal/grid server_form JSON UI pack for TouchSMP");
    }

    public boolean isPackAutoBuildOnStart() {
        return raw().getBoolean("pack.auto-build-on-start", true);
    }

    public boolean isPackAutoCopyToGeyser() {
        return raw().getBoolean("pack.auto-copy-to-geyser", true);
    }

    public String getGeyserPacksFolder() {
        return raw().getString("pack.geyser-packs-folder", "../Geyser-Spigot/packs");
    }

    public boolean isTryGeyserApiRegister() {
        return raw().getBoolean("pack.try-geyser-api-register", true);
    }

    public String getPackOutputFile() {
        String f = raw().getString("pack.output-file", "TouchSmpBedrockUI.mcpack");
        return (f == null || f.trim().isEmpty()) ? "TouchSmpBedrockUI.mcpack" : f.trim();
    }

    public boolean isReskinVanillaForms() {
        return raw().getBoolean("pack.reskin-vanilla-forms", true);
    }

    public int getVanillaGridColumns() {
        return Math.max(1, Math.min(3, raw().getInt("pack.vanilla-grid-columns", 2)));
    }

    public int getVanillaButtonHeight() {
        return Math.max(24, Math.min(56, raw().getInt("pack.vanilla-button-height", 34)));
    }

    public String getPackBindMode() {
        String m = raw().getString("pack.bind-mode", "static");
        if (m == null) return "static";
        m = m.trim().toLowerCase(Locale.ROOT);
        return m.equals("dynamic") ? "dynamic" : "static";
    }

    public boolean isAutoBumpVersion() {
        return raw().getBoolean("pack.auto-bump-version", true);
    }

    public int[] getMinEngineVersion() {
        List<Integer> list = raw().getIntegerList("pack.min-engine-version");
        if (list.size() >= 3) {
            return new int[]{list.get(0), list.get(1), list.get(2)};
        }
        return new int[]{1, 20, 0};
    }

    public int getDefaultPanelWidth() {
        return raw().getInt("defaults.panel-width", 268);
    }

    public int getDefaultPanelHeight() {
        return raw().getInt("defaults.panel-height", 206);
    }

    public String getTheme() {
        String t = raw().getString("defaults.theme", "obsidian");
        return (t == null || t.trim().isEmpty()) ? "obsidian" : t.trim().toLowerCase(Locale.ROOT);
    }

    public String getDefaultPanelBgColor() {
        return switch (getTheme()) {
            case "cyber" -> "#0E1421";
            case "stone" -> "#1B1F26";
            case "oak" -> "#261C14";
            case "obsidian" -> "#121824";
            default -> raw().getString("defaults.panel-bg-color", "#1B1E26");
        };
    }

    public String getDefaultSubBoxBgColor() {
        return switch (getTheme()) {
            case "cyber" -> "#080D17";
            case "stone" -> "#13161B";
            case "oak" -> "#1B130D";
            default -> "#0B1019";
        };
    }

    public String getDefaultPanelBorderColor() {
        return switch (getTheme()) {
            case "cyber" -> "#2B466A";
            case "stone" -> "#474E5A";
            case "oak" -> "#694B33";
            case "obsidian" -> "#334461";
            default -> raw().getString("defaults.panel-border-color", "#3A4256");
        };
    }

    public double getDefaultPanelOpacity() {
        return clamp01(raw().getDouble("defaults.panel-opacity", 0.94));
    }

    public String getDefaultButtonBgColor() {
        return switch (getTheme()) {
            case "cyber" -> "#1B273D";
            case "stone" -> "#2E333C";
            case "oak" -> "#423123";
            case "obsidian" -> "#212B3D";
            default -> raw().getString("defaults.button-bg-color", "#2C3242");
        };
    }

    public String getDefaultButtonHoverColor() {
        return switch (getTheme()) {
            case "cyber" -> "#27496D";
            case "stone" -> "#3E516E";
            case "oak" -> "#6B4F2B";
            case "obsidian" -> "#36557E";
            default -> raw().getString("defaults.button-hover-color", "#3D6299");
        };
    }

    public String getDefaultButtonPressedColor() {
        return switch (getTheme()) {
            case "cyber" -> "#152D46";
            case "stone" -> "#222E40";
            case "oak" -> "#3B2916";
            case "obsidian" -> "#1E3554";
            default -> raw().getString("defaults.button-pressed-color", "#22406D");
        };
    }

    public String getDefaultButtonBorderColor() {
        return switch (getTheme()) {
            case "cyber" -> "#22D3EE";
            case "stone" -> "#60A5FA";
            case "oak" -> "#D97706";
            case "obsidian" -> "#4E8DF5";
            default -> raw().getString("defaults.button-border-color", "#525E7A");
        };
    }

    public double getDefaultButtonOpacity() {
        return clamp01(raw().getDouble("defaults.button-opacity", 0.96));
    }

    public int getDefaultRowGap() {
        return Math.max(0, raw().getInt("defaults.row-gap", 4));
    }

    public int getDefaultCellGap() {
        return Math.max(0, raw().getInt("defaults.cell-gap", 4));
    }

    public int getDefaultIconSize() {
        return Math.max(10, raw().getInt("defaults.icon-size", 20));
    }

    public double getDefaultFontScaleLabel() {
        return clampDouble(raw().getDouble("defaults.font-scale-label", 0.94), 0.65, 1.40);
    }

    public double getDefaultFontScaleSubtext() {
        return clampDouble(raw().getDouble("defaults.font-scale-subtext", 0.80), 0.55, 1.25);
    }

    public double getVanillaFontScale() {
        return clampDouble(raw().getDouble("defaults.vanilla-font-scale", 0.90), 0.65, 1.35);
    }

    public double getModeFooterScale() {
        return clampDouble(raw().getDouble("defaults.mode-footer-scale", 0.78), 0.62, 1.10);
    }

    public boolean isShowModeButton() {
        return raw().getBoolean("defaults.show-mode-button", true);
    }

    public Material getJavaFillerMaterial() {
        String name = raw().getString("defaults.java-filler-material", "GRAY_STAINED_GLASS_PANE");
        Material m = Material.matchMaterial(name != null ? name.trim() : "GRAY_STAINED_GLASS_PANE");
        return m != null ? m : Material.GRAY_STAINED_GLASS_PANE;
    }

    public String getPermissionHideMode() {
        return raw().getString("defaults.permission-hide-mode", "compact").trim().toLowerCase(Locale.ROOT);
    }

    public static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    public static double clampDouble(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
