package com.touchsmp.client.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * Tactile beveled button blending Obsidian Glass gradients with Minecraft keycap depth,
 * pressed +1px feedback, optional ItemStack icon, and hover tooltip support.
 */
public class ModernButton extends ButtonWidget {
    private UiTheme.Tone tone;
    private boolean toggled;
    private ItemStack iconStack = ItemStack.EMPTY;
    private String tooltipText = "";
    private boolean pressedVisual = false;
    private boolean truncated = false;

    public ModernButton(int x, int y, int width, int height, String label, UiTheme.Tone tone,
                        boolean toggled, PressAction onPress) {
        super(x, y, width, height, Text.literal(label), onPress, DEFAULT_NARRATION_SUPPLIER);
        this.tone = tone == null ? UiTheme.Tone.NEUTRAL : tone;
        this.toggled = toggled;
    }

    public ModernButton(int x, int y, int width, int height, String label, PressAction onPress) {
        this(x, y, width, height, label, UiTheme.Tone.NEUTRAL, false, onPress);
    }

    public ModernButton setTone(UiTheme.Tone tone) {
        this.tone = tone == null ? UiTheme.Tone.NEUTRAL : tone;
        return this;
    }

    public ModernButton setToggled(boolean toggled) {
        this.toggled = toggled;
        return this;
    }

    public ModernButton setIcon(ItemStack stack) {
        this.iconStack = stack == null ? ItemStack.EMPTY : stack;
        return this;
    }

    public ModernButton setTooltipText(String tip) {
        this.tooltipText = tip == null ? "" : tip;
        return this;
    }

    public String getEffectiveTooltip() {
        if (!tooltipText.isEmpty()) return tooltipText;
        if (truncated) return getMessage().getString();
        return "";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.active && this.visible && this.isMouseOver(mouseX, mouseY)) {
            this.pressedVisual = true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.pressedVisual = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean hovered = this.isHovered() && this.active;
        boolean down = this.pressedVisual && hovered;
        if (!hovered) this.pressedVisual = false;

        int drawY = down ? y + 1 : y;
        int topCol = this.active
                ? (down ? UiTheme.buttonBottom(tone, true, toggled) : UiTheme.buttonTop(tone, hovered, toggled))
                : 0xCC191E26;
        int botCol = this.active ? UiTheme.buttonBottom(tone, hovered, toggled) : 0xCC14181F;
        int br = this.active ? UiTheme.buttonBorder(tone, hovered, toggled) : 0x663A4252;

        if (h >= 16 && !down) {
            ctx.fill(x + 2, y + h, x + w - 2, y + h + 1, 0x44000000);
        }

        ctx.fillGradient(x + 1, drawY + 1, x + w - 1, drawY + h - 1, topCol, botCol);
        ctx.fill(x + 2, drawY, x + w - 2, drawY + 1, topCol);
        ctx.fill(x + 2, drawY + h - 1, x + w - 2, drawY + h, botCol);

        ctx.fill(x + 1, drawY, x + w - 1, drawY + 1, br);
        ctx.fill(x + 1, drawY + h - 1, x + w - 1, drawY + h, br);
        ctx.fill(x, drawY + 1, x + 1, drawY + h - 1, br);
        ctx.fill(x + w - 1, drawY + 1, x + w, drawY + h - 1, br);

        if (this.active) {
            ctx.fill(x + 2, drawY + 1, x + w - 2, drawY + 2, down ? 0x10000000 : (hovered ? 0x42FFFFFF : 0x24FFFFFF));
            if (!toggled && !down && h >= 17) {
                ctx.fill(x + 2, drawY + h - 2, x + w - 2, drawY + h - 1, 0x40000000);
            }
        }

        if (toggled && this.active) {
            ctx.fill(x + 3, drawY + h - 2, x + w - 3, drawY + h - 1, UiTheme.toneColor(tone));
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        String text = getMessage().getString();
        boolean hasIcon = !iconStack.isEmpty() && w >= 38 && h >= 14;
        int iconArea = hasIcon ? 14 : 0;
        int maxTextW = Math.max(8, w - 8 - iconArea);
        String display = text;
        truncated = false;
        if (tr.getWidth(display) > maxTextW) {
            truncated = true;
            display = tr.trimToWidth(display, Math.max(4, maxTextW - tr.getWidth("…"))) + "…";
        }
        int contentW = iconArea + tr.getWidth(display);
        int startX = x + Math.max(3, (w - contentW) / 2);
        if (hasIcon) {
            ctx.getMatrices().push();
            float sc = 0.72f;
            float ix = startX;
            float iy = drawY + (h - 16f * sc) / 2f;
            ctx.getMatrices().translate(ix, iy, 0);
            ctx.getMatrices().scale(sc, sc, 1f);
            ctx.drawItem(iconStack, 0, 0);
            ctx.getMatrices().pop();
        }
        int tx = startX + iconArea;
        int ty = drawY + (h - tr.fontHeight + 1) / 2;
        int col = this.active ? (toggled ? 0xFFFFFFFF : UiTheme.textPrimary()) : 0xFF7B8596;
        ctx.drawTextWithShadow(tr, display, tx, ty, col);
    }

    /**
     * Renders clean tooltip card over hovered buttons at the end of a Screen render pass.
     */
    public static void renderHoveredTooltip(DrawContext ctx, TextRenderer tr, int screenW, int screenH,
                                            int mouseX, int mouseY, Iterable<?> children) {
        if (children == null) return;
        for (Object ch : children) {
            if (!(ch instanceof ModernButton mb) || !mb.visible || !mb.isHovered()) continue;
            String tip = mb.getEffectiveTooltip();
            if (tip.isEmpty()) continue;
            String clean = tr.trimToWidth(tip, Math.min(240, screenW - 20));
            int tw = tr.getWidth(clean);
            int bw = tw + 10;
            int bh = 15;
            int tx = Math.max(4, Math.min(screenW - bw - 4, mouseX + 8));
            int ty = mouseY - bh - 5;
            if (ty < 4) ty = Math.min(screenH - bh - 4, mouseY + 14);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 320);
            ctx.fill(tx, ty, tx + bw, ty + bh, 0xEE0B1018);
            int br = UiTheme.primaryAccent();
            ctx.fill(tx, ty, tx + bw, ty + 1, br);
            ctx.fill(tx, ty + bh - 1, tx + bw, ty + bh, br);
            ctx.fill(tx, ty, tx + 1, ty + bh, br);
            ctx.fill(tx + bw - 1, ty, tx + bw, ty + bh, br);
            ctx.drawTextWithShadow(tr, clean, tx + 5, ty + 4, 0xFFF3F6FB);
            ctx.getMatrices().pop();
            return;
        }
    }
}
