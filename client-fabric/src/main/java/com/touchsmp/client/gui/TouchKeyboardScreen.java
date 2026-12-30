package com.touchsmp.client.gui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/**
 * Touch-friendly virtual keyboard for PojavLauncher / mobile Java players.
 */
public class TouchKeyboardScreen extends Screen {
    private static final String[] ROW1_ABC = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private static final String[] ROW2_ABC = {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"};
    private static final String[] ROW3_ABC = {"a", "s", "d", "f", "g", "h", "j", "k", "l", "_"};
    private static final String[] ROW4_ABC = {"z", "x", "c", "v", "b", "n", "m", "-", ".", "/"};

    private static final String[] ROW1_SYM = {"!", "@", "#", "$", "%", "^", "&", "*", "(", ")"};
    private static final String[] ROW2_SYM = {"~", "`", "+", "=", "{", "}", "[", "]", "|", "\\"};
    private static final String[] ROW3_SYM = {":", ";", "\"", "'", "<", ">", ",", "?", "!", "/"};
    private static final String[] ROW4_SYM = {"_", "-", ".", " ", "1", "2", "3", "4", "5", "0"};

    private final Screen parent;
    private final String fieldTitle;
    private final String placeholder;
    private final int maxLength;
    private final Consumer<String> onConfirm;
    private final Consumer<String> onSubmitNow;
    private final String submitLabel;

    private final StringBuilder buffer;
    private int shiftMode = 0; // 0 off, 1 once, 2 caps
    private boolean symbolMode = false;

    private int cardX, cardY, cardW, cardH;
    private int boxX, boxY, boxW, boxH;

    public TouchKeyboardScreen(Screen parent, String fieldTitle, String initialValue, String placeholder,
                               int maxLength, Consumer<String> onConfirm, Consumer<String> onSubmitNow,
                               String submitLabel) {
        super(Text.literal(fieldTitle));
        this.parent = parent;
        this.fieldTitle = fieldTitle;
        this.placeholder = placeholder == null ? "" : placeholder;
        this.maxLength = Math.max(8, maxLength);
        this.onConfirm = onConfirm;
        this.onSubmitNow = onSubmitNow;
        this.submitLabel = (submitLabel == null || submitLabel.isBlank()) ? "▶ Gửi" : submitLabel;
        this.buffer = new StringBuilder(initialValue == null ? "" : initialValue);
    }

    @Override
    protected void init() {
        clearChildren();
        cardW = Math.min(this.width - 16, 460);
        cardH = Math.min(this.height - 14, 214);
        cardX = (this.width - cardW) / 2;
        cardY = (this.height - cardH) / 2;

        boxX = cardX + 8;
        boxY = cardY + 24;
        boxW = cardW - 16;
        boxH = 22;

        int pad = 8;
        int innerW = cardW - pad * 2;
        int kbTop = boxY + boxH + 6;
        int rowH = Math.max(20, (cardY + cardH - kbTop - 36) / 4 - 2);
        int gap = 2;

        String[] r1 = symbolMode ? ROW1_SYM : ROW1_ABC;
        String[] r2 = symbolMode ? ROW2_SYM : ROW2_ABC;
        String[] r3 = symbolMode ? ROW3_SYM : ROW3_ABC;
        String[] r4 = symbolMode ? ROW4_SYM : ROW4_ABC;

        addRow(r1, cardX + pad, kbTop, innerW, rowH, gap);
        addRow(r2, cardX + pad, kbTop + (rowH + gap), innerW, rowH, gap);
        addRow(r3, cardX + pad, kbTop + (rowH + gap) * 2, innerW, rowH, gap);
        addRow(r4, cardX + pad, kbTop + (rowH + gap) * 3, innerW, rowH, gap);

        int fy = kbTop + (rowH + gap) * 4 + 2;
        int fh = Math.max(20, cardY + cardH - fy - 6);
        int cx = cardX + pad;
        boolean tight = innerW < 380;
        int shiftW = tight ? 24 : 36;
        int symW = tight ? 30 : 42;
        int bangW = tight ? 18 : 30;
        int slashW = tight ? 18 : 30;
        int bkW = tight ? 26 : 36;
        int pasteW = tight ? 32 : 44;
        int clrW = tight ? 30 : 44;
        int okW = tight ? 42 : 54;

        addDrawableChild(new ModernButton(cx, fy, shiftW, fh, shiftMode == 2 ? "⇪" : "⇧",
                shiftMode > 0 ? UiTheme.Tone.WARN : UiTheme.Tone.NEUTRAL, shiftMode > 0, b -> {
            shiftMode = (shiftMode + 1) % 3;
            init();
        }));
        cx += shiftW + 2;
        addDrawableChild(new ModernButton(cx, fy, symW, fh, symbolMode ? "ABC" : (tight ? "#?" : "#123"),
                UiTheme.Tone.INFO, symbolMode, b -> {
            symbolMode = !symbolMode;
            init();
        }));
        cx += symW + 2;
        addDrawableChild(new ModernButton(cx, fy, bangW, fh, "!", b -> append("!")));
        cx += bangW + 2;
        addDrawableChild(new ModernButton(cx, fy, slashW, fh, "/", b -> append("/")));
        cx += slashW + 2;
        int rightW = bkW + 2 + pasteW + 2 + clrW + 2 + okW;
        int spaceW = Math.max(24, innerW - (cx - (cardX + pad)) - rightW - 2);
        addDrawableChild(new ModernButton(cx, fy, spaceW, fh, tight ? "␣" : "Dấu cách", b -> append(" ")));
        cx += spaceW + 2;
        addDrawableChild(new ModernButton(cx, fy, bkW, fh, "⌫", UiTheme.Tone.DANGER, false, b -> backspace()));
        cx += bkW + 2;
        addDrawableChild(new ModernButton(cx, fy, pasteW, fh, "Dán", UiTheme.Tone.WARN, false, b -> paste()));
        cx += pasteW + 2;
        addDrawableChild(new ModernButton(cx, fy, clrW, fh, "Xóa", UiTheme.Tone.DANGER, false, b -> buffer.setLength(0)));
        cx += clrW + 2;
        addDrawableChild(new ModernButton(cx, fy, okW, fh, onSubmitNow != null ? submitLabel : (tight ? "✔ OK" : "✔ Xong"),
                UiTheme.Tone.SUCCESS, true, b -> {
            if (onSubmitNow != null) submitNow();
            else confirmReturn();
        }));

        // Top right quick buttons
        addDrawableChild(new ModernButton(cardX + cardW - 102, cardY + 4, 46, 16, "✔ Lưu",
                UiTheme.Tone.SUCCESS, false, b -> confirmReturn()));
        addDrawableChild(new ModernButton(cardX + cardW - 53, cardY + 4, 45, 16, "✖ Hủy",
                UiTheme.Tone.DANGER, false, b -> close()));
    }

    private void addRow(String[] keys, int startX, int y, int totalW, int h, int gap) {
        int keyW = (totalW - gap * (keys.length - 1)) / keys.length;
        int x = startX;
        for (String k : keys) {
            String disp = (!symbolMode && shiftMode > 0) ? k.toUpperCase() : k;
            addDrawableChild(new ModernButton(x, y, keyW, h, disp.equals(" ") ? "␣" : disp,
                    b -> append(disp)));
            x += keyW + gap;
        }
    }

    private void append(String s) {
        if (buffer.length() + s.length() <= maxLength) {
            buffer.append(s);
            if (shiftMode == 1) {
                shiftMode = 0;
                init();
            }
        }
    }

    private void backspace() {
        if (buffer.length() > 0) buffer.deleteCharAt(buffer.length() - 1);
    }

    private void paste() {
        if (this.client == null) return;
        String clip = this.client.keyboard.getClipboard();
        if (clip != null && !clip.isEmpty()) {
            String clean = clip.replace("\r", "").replace("\n", " ");
            int avail = maxLength - buffer.length();
            if (avail > 0) {
                buffer.append(clean, 0, Math.min(avail, clean.length()));
            }
        }
    }

    private void confirmReturn() {
        if (onConfirm != null) onConfirm.accept(buffer.toString());
        if (this.client != null) this.client.setScreen(parent);
    }

    private void submitNow() {
        String val = buffer.toString();
        if (onConfirm != null) onConfirm.accept(val);
        if (onSubmitNow != null) onSubmitNow.accept(val);
        if (this.client != null) this.client.setScreen(null);
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(parent);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (chr >= 32 && chr != 127) {
            append(String.valueOf(chr));
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            backspace();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (onSubmitNow != null) submitNow();
            else confirmReturn();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            paste();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, UiTheme.scrimBg());
        ctx.fill(cardX - 2, cardY + 2, cardX + cardW + 2, cardY + cardH + 3, 0x55000000);
        ctx.fill(cardX + 1, cardY, cardX + cardW - 1, cardY + cardH, UiTheme.panelBg());
        ctx.fill(cardX + 1, cardY + 1, cardX + cardW - 1, cardY + 22, UiTheme.headerBg());
        int br = UiTheme.borderColor();
        ctx.fill(cardX + 2, cardY, cardX + cardW - 2, cardY + 1, UiTheme.primaryAccent());
        ctx.fill(cardX + 1, cardY + cardH - 1, cardX + cardW - 1, cardY + cardH, br);
        ctx.fill(cardX, cardY + 1, cardX + 1, cardY + cardH - 1, br);
        ctx.fill(cardX + cardW - 1, cardY + 1, cardX + cardW, cardY + cardH - 1, br);

        ctx.drawTextWithShadow(textRenderer, "⌨ " + fieldTitle, cardX + 8, cardY + 7, UiTheme.textPrimary());

        // Styled input well
        ctx.fill(boxX + 1, boxY, boxX + boxW - 1, boxY + boxH, UiTheme.inputBg());
        ctx.fill(boxX + 1, boxY, boxX + boxW - 1, boxY + 1, UiTheme.primaryAccent());
        ctx.fill(boxX + 1, boxY + boxH - 1, boxX + boxW - 1, boxY + boxH, UiTheme.primaryAccent());
        ctx.fill(boxX, boxY + 1, boxX + 1, boxY + boxH - 1, UiTheme.primaryAccent());
        ctx.fill(boxX + boxW - 1, boxY + 1, boxX + boxW, boxY + boxH - 1, UiTheme.primaryAccent());

        String text = buffer.toString();
        boolean showCursor = ((System.currentTimeMillis() / 500L) % 2L) == 0L;
        if (text.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, placeholder, boxX + 6, boxY + 7, 0xFF64748B);
        } else {
            String vis = text + (showCursor ? "|" : "");
            int maxW = boxW - 44;
            while (textRenderer.getWidth(vis) > maxW && vis.length() > 1) {
                vis = vis.substring(1);
            }
            ctx.drawTextWithShadow(textRenderer, vis, boxX + 6, boxY + 7, 0xFFFFFFFF);
        }
        String countStr = text.length() + "/" + maxLength;
        ctx.drawTextWithShadow(textRenderer, countStr, boxX + boxW - textRenderer.getWidth(countStr) - 5, boxY + 7, 0xFF64748B);

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
