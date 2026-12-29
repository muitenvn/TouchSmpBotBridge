package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;

/**
 * Modernized 5-theme palette system. Default (0) is Obsidian Glass, matching TouchSmpBedrockUI.
 */
public final class UiTheme {
    public static final int THEME_COUNT = 5;

    private static final String[] NAMES_VI = {"Obsidian Glass", "Slate Cyber", "Đá Sâu", "Gỗ Sồi", "MC Gốc"};
    private static final String[] NAMES_EN = {"Obsidian Glass", "Slate Cyber", "Deep Stone", "Oak Wood", "MC Native"};

    public enum Tone {
        NEUTRAL, PRIMARY, SUCCESS, WARN, DANGER, INFO, ACCENT
    }

    private UiTheme() {
    }

    public static int idx() {
        int i = ClientConfig.get().themeIndex;
        return (i < 0 || i >= THEME_COUNT) ? 0 : i;
    }

    public static String getThemeName() {
        return ClientConfig.get().isVietnamese() ? NAMES_VI[idx()] : NAMES_EN[idx()];
    }

    public static void cycleTheme() {
        ClientConfig.get().themeIndex = (idx() + 1) % THEME_COUNT;
        ClientConfig.save();
    }

    public static int scrimBg() {
        return switch (idx()) {
            case 1 -> 0xB8090D16;
            case 2 -> 0xA8101012;
            case 3 -> 0xA8140F0A;
            case 4 -> 0x99000000;
            default -> 0xB00B1018;
        };
    }

    public static int panelBg() {
        return switch (idx()) {
            case 1 -> 0xF2101522;
            case 2 -> 0xEE1D1F23;
            case 3 -> 0xEE2B2017;
            case 4 -> 0xEA202020;
            default -> 0xF0151B26;
        };
    }

    public static int cardBg() {
        return switch (idx()) {
            case 1 -> 0xE6182033;
            case 2 -> 0xDD272A30;
            case 3 -> 0xDD38291D;
            case 4 -> 0xD82C2C2C;
            default -> 0xE61E2636;
        };
    }

    public static int headerBg() {
        return switch (idx()) {
            case 1 -> 0xFA0C111C;
            case 2 -> 0xF515171A;
            case 3 -> 0xF5211811;
            case 4 -> 0xF0181818;
            default -> 0xFA10151F;
        };
    }

    public static int borderColor() {
        return switch (idx()) {
            case 1 -> 0xFF284162;
            case 2 -> 0xFF454B54;
            case 3 -> 0xFF634832;
            case 4 -> 0xFF5A5A5A;
            default -> 0xFF344563;
        };
    }

    public static int primaryAccent() {
        return switch (idx()) {
            case 1 -> 0xFF22D3EE;
            case 2 -> 0xFF60A5FA;
            case 3 -> 0xFFF59E0B;
            case 4 -> 0xFF7DD3FC;
            default -> 0xFF4E8DF5;
        };
    }

    public static int dividerColor() {
        return switch (idx()) {
            case 1 -> 0x5522D3EE;
            case 2 -> 0x44FFFFFF;
            case 3 -> 0x55D97706;
            case 4 -> 0x44FFFFFF;
            default -> 0x446082B6;
        };
    }

    public static int textPrimary() {
        return 0xFFF1F5F9;
    }

    public static int textMuted() {
        return 0xFF94A3B8;
    }

    public static int toneColor(Tone tone) {
        return switch (tone) {
            case PRIMARY -> primaryAccent();
            case SUCCESS -> 0xFF34D399;
            case WARN -> 0xFFFBBF24;
            case DANGER -> 0xFFF87171;
            case INFO -> 0xFF38BDF8;
            case ACCENT -> 0xFFA78BFA;
            default -> borderColor();
        };
    }

    public static int buttonBg(Tone tone, boolean hovered, boolean active) {
        if (active) {
            return withAlpha(blend(toneColor(tone), 0xFF141923, 0.55f), 0xF2);
        }
        int base = switch (tone) {
            case PRIMARY -> 0xFF1F365B;
            case SUCCESS -> 0xFF163D34;
            case WARN -> 0xFF423217;
            case DANGER -> 0xFF471F24;
            case INFO -> 0xFF17364A;
            case ACCENT -> 0xFF2D224A;
            default -> switch (idx()) {
                case 1 -> 0xFF182235;
                case 2 -> 0xFF2B2F36;
                case 3 -> 0xFF3D2E21;
                case 4 -> 0xFF363636;
                default -> 0xFF1E2636;
            };
        };
        if (hovered) {
            return blend(base, toneColor(tone), 0.28f);
        }
        return base;
    }

    public static int buttonBorder(Tone tone, boolean hovered, boolean active) {
        if (active) return toneColor(tone);
        if (hovered) return blend(toneColor(tone), 0xFFFFFFFF, 0.25f);
        if (tone == Tone.NEUTRAL) return borderColor();
        return withAlpha(toneColor(tone), 0xB8);
    }

    public static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int blend(int c1, int c2, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * r);
        int red = Math.round(r1 + (r2 - r1) * r);
        int grn = Math.round(g1 + (g2 - g1) * r);
        int blu = Math.round(b1 + (b2 - b1) * r);
        return (a << 24) | (red << 16) | (grn << 8) | blu;
    }
}
