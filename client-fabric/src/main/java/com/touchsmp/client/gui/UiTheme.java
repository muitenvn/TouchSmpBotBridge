package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;

/**
 * Modernized 5-theme palette system. Default (0) is Obsidian Glass, matching TouchSmpBedrockUI.
 */
public final class UiTheme {
    public static final int THEME_COUNT = 5;

    private static final String[] NAMES_VI = {"Obsidian", "Cyber", "Đá Sâu", "Gỗ Sồi", "MC Gốc"};
    private static final String[] NAMES_EN = {"Obsidian", "Cyber", "Stone", "Oak", "Vanilla"};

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
            case 1 -> 0xBD070B14;
            case 2 -> 0xAD0E1014;
            case 3 -> 0xAD140F0A;
            case 4 -> 0x9E000000;
            default -> 0xB8090E16;
        };
    }

    public static int panelBg() {
        return switch (idx()) {
            case 1 -> 0xF50E1421;
            case 2 -> 0xF21B1F26;
            case 3 -> 0xF2261C14;
            case 4 -> 0xEE1E1E1E;
            default -> 0xF4121824;
        };
    }

    public static int cardBg() {
        return switch (idx()) {
            case 1 -> 0xEE151E30;
            case 2 -> 0xE6242932;
            case 3 -> 0xE633251A;
            case 4 -> 0xE02A2A2A;
            default -> 0xEC1B2333;
        };
    }

    public static int inputBg() {
        return switch (idx()) {
            case 1 -> 0xF2080D17;
            case 2 -> 0xF013161B;
            case 3 -> 0xF01B130D;
            case 4 -> 0xEC141414;
            default -> 0xF20B1019;
        };
    }

    public static int headerBg() {
        return switch (idx()) {
            case 1 -> 0xFA0A101B;
            case 2 -> 0xF814181E;
            case 3 -> 0xF81E1610;
            case 4 -> 0xF5161616;
            default -> 0xFA0D131D;
        };
    }

    public static int borderColor() {
        return switch (idx()) {
            case 1 -> 0xFF2B466A;
            case 2 -> 0xFF474E5A;
            case 3 -> 0xFF694B33;
            case 4 -> 0xFF5E5E5E;
            default -> 0xFF334461;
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
            case 1 -> 0x6622D3EE;
            case 2 -> 0x44FFFFFF;
            case 3 -> 0x66D97706;
            case 4 -> 0x44FFFFFF;
            default -> 0x555477AE;
        };
    }

    public static int textPrimary() {
        return 0xFFF3F6FB;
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
            default -> primaryAccent();
        };
    }

    public static int buttonTop(Tone tone, boolean hovered, boolean active) {
        int base = buttonBase(tone);
        if (active) return blend(base, toneColor(tone), 0.34f);
        if (hovered) return blend(base, 0xFFFFFFFF, 0.14f);
        return blend(base, 0xFFFFFFFF, 0.08f);
    }

    public static int buttonBottom(Tone tone, boolean hovered, boolean active) {
        int base = buttonBase(tone);
        if (active) return blend(base, toneColor(tone), 0.16f);
        if (hovered) return blend(base, toneColor(tone), 0.18f);
        return blend(base, 0xFF000000, 0.18f);
    }

    public static int buttonBase(Tone tone) {
        return switch (tone) {
            case PRIMARY -> 0xFF213C68;
            case SUCCESS -> 0xFF17453A;
            case WARN -> 0xFF4A3616;
            case DANGER -> 0xFF522027;
            case INFO -> 0xFF173D57;
            case ACCENT -> 0xFF342459;
            default -> switch (idx()) {
                case 1 -> 0xFF1B273D;
                case 2 -> 0xFF2E333C;
                case 3 -> 0xFF423123;
                case 4 -> 0xFF3B3B3B;
                default -> 0xFF212B3D;
            };
        };
    }

    public static int buttonBorder(Tone tone, boolean hovered, boolean active) {
        if (active) return toneColor(tone);
        if (hovered) return blend(toneColor(tone), 0xFFFFFFFF, 0.25f);
        if (tone == Tone.NEUTRAL) return borderColor();
        return withAlpha(toneColor(tone), 0xC4);
    }

    public static int hudBg(float opacityScale) {
        int base = switch (idx()) {
            case 1 -> 0x0A111E;
            case 2 -> 0x171B22;
            case 3 -> 0x201710;
            case 4 -> 0x141414;
            default -> 0x111620;
        };
        int alpha = Math.max(80, Math.min(248, Math.round(212 * Math.max(0.35f, Math.min(1.0f, opacityScale)))));
        return (alpha << 24) | base;
    }

    public static int hudBorder() {
        return switch (idx()) {
            case 1 -> 0xFF2B466A;
            case 2 -> 0xFF525A66;
            case 3 -> 0xFF7A5638;
            case 4 -> 0xFF666666;
            default -> 0xFF334461;
        };
    }

    public static int hudAccent() {
        return primaryAccent();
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
