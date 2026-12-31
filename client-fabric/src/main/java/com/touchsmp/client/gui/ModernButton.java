package com.touchsmp.client.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * Lightweight, high-FPS beveled button using cached text measurement and minimal
 * ctx.fill() draw calls (no heavy fillGradient shader switches) for locked 60 FPS on PojavLauncher.
 */
public class ModernButton extends ButtonWidget {
    private UiTheme.Tone tone;
    private boolean toggled;
    private ItemStack iconStack = ItemStack.EMPTY;
    private String tooltipText = "";
    private boolean pressedVisual = false;
    private boolean truncated = false;

    private String lastLabel = null;
    private int lastMaxTextW = -1;
    private String cachedDisplay = "";
    private int cachedTextW = 0;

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
        int bodyCol = this.active
                ? (down ? UiTheme.buttonBottom(tone, true, toggled) : UiTheme.buttonTop(tone, hovered, toggled))
                : 0xCC191E26;
        int br = this.active ? UiTheme.buttonBorder(tone, hovered, toggled) : 0x663A4252;

        // Crisp 3-fill button (eliminates fillGradient + 7 redundant edge fills per button!)
        ctx.fill(x, drawY, x + w, drawY + h, br);
        ctx.fill(x + 1, drawY + 1, x + w - 1, drawY + h - 1, bodyCol);
        if (toggled && this.active) {
            ctx.fill(x + 2, drawY + h - 2, x + w - 2, drawY + h - 1, UiTheme.toneColor(tone));
        } else if (this.active && !down && h >= 15) {
            ctx.fill(x + 1, drawY + 1, x + w - 1, drawY + 2, hovered ? 0x38FFFFFF : 0x1EFFFFFF);
        }

        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean hasIcon = !iconStack.isEmpty() && w >= 42 && h >= 14;
        int iconArea = hasIcon ? 14 : 0;
        int maxTextW = Math.max(8, w - 8 - iconArea);

        String rawText = getMessage().getString();
        if (!rawText.equals(lastLabel) || maxTextW != lastMaxTextW) {
            lastLabel = rawText;
            lastMaxTextW = maxTextW;
            if (tr.getWidth(rawText) > maxTextW) {
                truncated = true;
                cachedDisplay = tr.trimToWidth(rawText, Math.max(4, maxTextW - tr.getWidth("…"))) + "…";
            } else {
                truncated = false;
                cachedDisplay = rawText;
            }
            cachedTextW = tr.getWidth(cachedDisplay);
        }

        int contentW = iconArea + cachedTextW;
        int startX = x + Math.max(3, (w - contentW) / 2);
        if (hasIcon) {
            ctx.getMatrices().push();
            float sc = 0.72f;
            ctx.getMatrices().translate(startX, drawY + (h - 16f * sc) / 2f, 0);
            ctx.getMatrices().scale(sc, sc, 1f);
            ctx.drawItem(iconStack, 0, 0);
            ctx.getMatrices().pop();
        }
        int tx = startX + iconArea;
        int ty = drawY + (h - tr.fontHeight + 1) / 2;
        int col = this.active ? (toggled ? 0xFFFFFFFF : UiTheme.textPrimary()) : 0xFF7B8596;
        ctx.drawTextWithShadow(tr, cachedDisplay, tx, ty, col);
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
            ctx.fill(tx - 1, ty - 1, tx + bw + 1, ty + bh + 1, UiTheme.primaryAccent());
            ctx.fill(tx, ty, tx + bw, ty + bh, 0xEE0B1018);
            ctx.drawTextWithShadow(tr, clean, tx + 5, ty + 4, 0xFFF3F6FB);
            ctx.getMatrices().pop();
            return;
        }
    }
}
