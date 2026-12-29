package com.touchsmp.client.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Crisp elevated button widget with tone colors, active accent bar, and safe text clipping.
 */
public class ModernButton extends ButtonWidget {
    private UiTheme.Tone tone;
    private boolean toggled;

    public ModernButton(int x, int y, int width, int height, String label, UiTheme.Tone tone,
                        boolean toggled, PressAction onPress) {
        super(x, y, width, height, Text.literal(label), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.tone = tone == null ? UiTheme.Tone.NEUTRAL : tone;
        this.toggled = toggled;
    }

    public ModernButton(int x, int y, int width, int height, String label, PressAction onPress) {
        this(x, y, width, height, label, UiTheme.Tone.NEUTRAL, false, onPress);
    }

    public void setTone(UiTheme.Tone tone) {
        this.tone = tone == null ? UiTheme.Tone.NEUTRAL : tone;
    }

    public void setToggled(boolean toggled) {
        this.toggled = toggled;
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hovered = this.isHovered() && this.active;

        int bg = this.active ? UiTheme.buttonBg(tone, hovered, toggled) : 0xAA171A21;
        int br = this.active ? UiTheme.buttonBorder(tone, hovered, toggled) : 0x663A3F4B;

        // Main rounded-corner visual approximation (1px clipped corners)
        ctx.fill(x + 1, y, x + w - 1, y + h, bg);
        ctx.fill(x, y + 1, x + 1, y + h - 1, bg);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);

        // Subtle crisp border
        ctx.fill(x + 1, y, x + w - 1, y + 1, br);
        ctx.fill(x + 1, y + h - 1, x + w - 1, y + h, br);
        ctx.fill(x, y + 1, x + 1, y + h - 1, br);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, br);

        // Accent indicator strip for active/toggled buttons
        if (toggled && this.active) {
            ctx.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, UiTheme.toneColor(tone));
        }

        // Top gloss highlight on hover
        if (hovered) {
            ctx.fill(x + 2, y + 1, x + w - 2, y + 2, 0x2AFFFFFF);
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        String text = getMessage().getString();
        int maxTextW = Math.max(8, w - 6);
        String display = text;
        if (tr.getWidth(display) > maxTextW) {
            display = tr.trimToWidth(display, Math.max(4, maxTextW - tr.getWidth("…"))) + "…";
        }
        int tx = x + (w - tr.getWidth(display)) / 2;
        int ty = y + (h - tr.fontHeight) / 2 + 1;
        int col = this.active ? (toggled ? 0xFFFFFFFF : UiTheme.textPrimary()) : 0xFF7B8596;
        ctx.drawTextWithShadow(tr, display, tx, ty, col);
    }
}
