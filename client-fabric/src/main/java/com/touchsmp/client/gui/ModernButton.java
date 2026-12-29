package com.touchsmp.client.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Tactile beveled button blending modern Obsidian Glass gradients with clean Minecraft keycap depth.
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

        int topCol = this.active ? UiTheme.buttonTop(tone, hovered, toggled) : 0xCC191E26;
        int botCol = this.active ? UiTheme.buttonBottom(tone, hovered, toggled) : 0xCC14181F;
        int br = this.active ? UiTheme.buttonBorder(tone, hovered, toggled) : 0x663A4252;

        // Soft drop shadow beneath elevated button
        if (h >= 16) {
            ctx.fill(x + 2, y + h, x + w - 2, y + h + 1, 0x44000000);
        }

        // Rounded outer body (vertical gradient)
        ctx.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, topCol, botCol);
        ctx.fill(x + 2, y, x + w - 2, y + 1, topCol);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, botCol);

        // Crisp 1px chamfered border
        ctx.fill(x + 1, y, x + w - 1, y + 1, br);
        ctx.fill(x + 1, y + h - 1, x + w - 1, y + h, br);
        ctx.fill(x, y + 1, x + 1, y + h - 1, br);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, br);

        // Subtle inner top specular highlight & bottom keycap depth lip
        if (this.active) {
            ctx.fill(x + 2, y + 1, x + w - 2, y + 2, hovered ? 0x42FFFFFF : 0x24FFFFFF);
            if (!toggled && h >= 17) {
                ctx.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, 0x40000000);
            }
        }

        // Luminous bottom accent strip for active/toggled buttons
        if (toggled && this.active) {
            ctx.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, UiTheme.toneColor(tone));
        }

        // Centered label with safe clipping (fixes +1px downward drift on compact buttons)
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        String text = getMessage().getString();
        int maxTextW = Math.max(8, w - 8);
        String display = text;
        if (tr.getWidth(display) > maxTextW) {
            display = tr.trimToWidth(display, Math.max(4, maxTextW - tr.getWidth("…"))) + "…";
        }
        int tx = x + (w - tr.getWidth(display)) / 2;
        int ty = y + (h - tr.fontHeight + 1) / 2;
        int col = this.active ? (toggled ? 0xFFFFFFFF : UiTheme.textPrimary()) : 0xFF7B8596;
        ctx.drawTextWithShadow(tr, display, tx, ty, col);
    }
}
