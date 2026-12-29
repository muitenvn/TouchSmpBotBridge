package com.touchsmp.ui.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record MenuDefinition(
        String id,
        String command,
        List<String> aliases,
        String title,
        String subtitle,
        String platform,          // "bedrock", "java", "both"
        String flagCode,          // short unique code e.g. "m1"
        int panelWidth,
        int panelHeight,
        String panelBgColor,
        String panelBorderColor,
        double panelOpacity,
        int panelPadding,
        int rowGap,
        List<MenuRow> rows,
        int javaRows,
        Map<String, Integer> javaSlots,
        Map<String, MenuButton> buttons,
        double fontScaleLabel,    // <= 0 means use config default
        double fontScaleSubtext   // <= 0 means use config default
) {
    public MenuDefinition(
            String id,
            String command,
            List<String> aliases,
            String title,
            String subtitle,
            String platform,
            String flagCode,
            int panelWidth,
            int panelHeight,
            String panelBgColor,
            String panelBorderColor,
            double panelOpacity,
            int panelPadding,
            int rowGap,
            List<MenuRow> rows,
            int javaRows,
            Map<String, Integer> javaSlots,
            Map<String, MenuButton> buttons
    ) {
        this(id, command, aliases, title, subtitle, platform, flagCode,
                panelWidth, panelHeight, panelBgColor, panelBorderColor, panelOpacity,
                panelPadding, rowGap, rows, javaRows, javaSlots, buttons, 0.0, 0.0);
    }

    /**
     * Unique layout flag prefix embedded in SimpleForm title:
     *   §r§t§s§u§i§<c0>§<c1>§<mask>§r
     * Invisible in rendered text on Bedrock (reset by trailing §r) while letting
     * server_form.json detect both the menu AND its exact permission-filtered variant.
     */
    public static final String GLOBAL_PREFIX = "§r§t§s§u§i";
    /** Special flag for players who chose /tsui mode classic (single-column vertical SimpleForm). */
    public static final String CLASSIC_FLAG = GLOBAL_PREFIX + "§c§l§r";

    public static String encodeCharsAsSectionCodes(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            sb.append('§').append(s.charAt(i));
        }
        return sb.toString();
    }

    public String getMenuBaseFlag() {
        String clean = (flagCode == null || flagCode.isEmpty()) ? "00" : flagCode.toLowerCase();
        return GLOBAL_PREFIX + encodeCharsAsSectionCodes(clean);
    }

    public String getVariantFlag(String variantKey) {
        return getMenuBaseFlag() + encodeCharsAsSectionCodes(variantKey) + "§r";
    }

    public boolean supportsBedrock() {
        return platform.equals("bedrock") || platform.equals("both");
    }

    public boolean supportsJava() {
        return platform.equals("java") || platform.equals("both");
    }

    /**
     * Collects all unique ordered button IDs referenced inside layout.rows
     * (plus any remaining buttons not explicitly placed in a row).
     */
    public List<String> getOrderedButtonIds() {
        List<String> out = new ArrayList<>();
        for (MenuRow row : rows) {
            for (MenuCell cell : row.cells()) {
                if (!cell.spacer() && cell.buttonId() != null && buttons.containsKey(cell.buttonId())) {
                    if (!out.contains(cell.buttonId())) {
                        out.add(cell.buttonId());
                    }
                }
            }
        }
        for (String id : buttons.keySet()) {
            if (!out.contains(id)) out.add(id);
        }
        return out;
    }

    /**
     * Computes all distinct permission-visibility variants for this menu so Bedrock JSON UI
     * always draws a perfectly balanced layout with ZERO empty gaps or blank buttons!
     * Capped at 16 variants per menu (covers up to 4 permission-gated buttons per menu).
     */
    public Map<String, List<String>> computePermissionVariants() {
        List<String> ordered = getOrderedButtonIds();
        List<String> permIds = new ArrayList<>();
        for (String id : ordered) {
            MenuButton btn = buttons.get(id);
            if (btn != null && btn.hasPermission() && permIds.size() < 4) {
                permIds.add(id);
            }
        }

        Map<String, List<String>> variants = new LinkedHashMap<>();
        int count = 1 << permIds.size();
        for (int mask = 0; mask < count; mask++) {
            String key = Integer.toHexString(mask);
            List<String> visibleIds = new ArrayList<>();
            for (String id : ordered) {
                int pIdx = permIds.indexOf(id);
                if (pIdx >= 0) {
                    if (((mask >> pIdx) & 1) == 1) {
                        visibleIds.add(id);
                    }
                } else {
                    visibleIds.add(id);
                }
            }
            variants.put(key, visibleIds);
        }
        return variants;
    }

    public String computeVariantKeyForVisible(List<String> visibleIds) {
        List<String> ordered = getOrderedButtonIds();
        List<String> permIds = new ArrayList<>();
        for (String id : ordered) {
            MenuButton btn = buttons.get(id);
            if (btn != null && btn.hasPermission() && permIds.size() < 4) {
                permIds.add(id);
            }
        }
        int mask = 0;
        for (int i = 0; i < permIds.size(); i++) {
            if (visibleIds.contains(permIds.get(i))) {
                mask |= (1 << i);
            }
        }
        return Integer.toHexString(mask);
    }
}
