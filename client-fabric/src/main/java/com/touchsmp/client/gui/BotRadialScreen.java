package com.touchsmp.client.gui;

import com.touchsmp.client.TouchSmpClientMod;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.state.BotState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.Locale;

/**
 * Upgraded 8-slice quick Bot radial menu with live status hub.
 */
public class BotRadialScreen extends Screen {
    private record Slice(String title, String sub, UiTheme.Tone tone, Runnable action) {
    }

    private Slice[] slices;
    private final boolean holdMode;
    private final int holdKeyCode;
    private int hoveredIndex = -1;

    public BotRadialScreen() {
        this(false, -1);
    }

    public BotRadialScreen(boolean holdMode, int holdKeyCode) {
        super(Text.literal("Vòng tròn Bot"));
        this.holdMode = holdMode;
        this.holdKeyCode = holdKeyCode;
    }

    @Override
    protected void init() {
        clearChildren();
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile active = cfg.getActiveProfile();
        BotState.BotSnapshot s = BotState.get(active.name);

        slices = new Slice[]{
            new Slice("Lại đây", cfg.cmd("den"), UiTheme.Tone.PRIMARY,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("den"), true)),
            new Slice("Tâm: Đánh/Tới", "Crosshair", UiTheme.Tone.WARN,
                () -> TouchSmpClientMod.triggerSmartCrosshair(client)),
            new Slice(s.guardEnabled ? "Hộ vệ: BẬT" : "Hộ vệ", cfg.cmd("hove"), UiTheme.Tone.INFO,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("hove"), true)),
            new Slice("Đứng yên", cfg.cmd("dung"), UiTheme.Tone.DANGER,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("dung"), true)),
            new Slice("Đi tiếp", cfg.cmd("tiep"), UiTheme.Tone.SUCCESS,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("tiep"), true)),
            new Slice(s.pvpMode ? "PvP: BẬT" : "Đảo PvP", cfg.cmd("pvp"), s.pvpMode ? UiTheme.Tone.DANGER : UiTheme.Tone.WARN,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("pvp"), true)),
            new Slice("Mặc đồ mạnh", cfg.cmd("macdo"), UiTheme.Tone.ACCENT,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("macdo"), true)),
            new Slice("Ép ăn ngay", cfg.cmd("an"), UiTheme.Tone.SUCCESS,
                () -> TouchSmpClientMod.sendBotCommand(client, cfg.cmd("an"), true))
        };

        int cx = this.width / 2;
        int cy = this.height / 2;
        int radX = Math.min(126, this.width / 3);
        int radY = Math.min(78, this.height / 3);
        int bw = 88;
        int bh = 26;

        for (int i = 0; i < slices.length; i++) {
            double ang = Math.toRadians(i * 45.0 - 90.0);
            int bx = (int) Math.round(cx + Math.cos(ang) * radX) - bw / 2;
            int by = (int) Math.round(cy + Math.sin(ang) * radY) - bh / 2;
            Slice sl = slices[i];
            addDrawableChild(new ModernButton(bx, by, bw, bh, sl.title, sl.tone, false, b -> {
                sl.action.run();
                if (this.client != null) this.client.setScreen(null);
            }));
        }

        // Center hub button opens full TouchSmpScreen
        addDrawableChild(new ModernButton(cx - 42, cy - 11, 84, 22, "⚙ Menu Chính",
                UiTheme.Tone.PRIMARY, true, b -> {
            if (this.client != null) this.client.setScreen(new TouchSmpScreen(null));
        }));

        // Bottom switch-bot & close pills
        int botRowY = Math.min(this.height - 24, cy + radY + 20);
        addDrawableChild(new ModernButton(cx - 72, botRowY, 76, 18, "⇄ Đổi Bot",
                UiTheme.Tone.INFO, false, b -> {
            ClientConfig.BotProfile next = cfg.cycleTargetBot(1);
            com.touchsmp.client.api.BotApiClient.fetchState(client, next.name, false);
            com.touchsmp.client.api.BotApiClient.restartLiveStream(client);
            init();
        }));
        addDrawableChild(new ModernButton(cx + 8, botRowY, 64, 18, "✖ Đóng",
                UiTheme.Tone.DANGER, false, b -> close()));
    }

    private boolean isOverUtilityButtons(int mouseX, int mouseY) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int radY = Math.min(78, this.height / 3);
        // Center hub button ("Menu Chính")
        if (mouseX >= cx - 44 && mouseX <= cx + 44 && mouseY >= cy - 13 && mouseY <= cy + 13) return true;
        // Bottom control row ("Đổi Bot" & "Đóng")
        int botRowY = Math.min(this.height - 24, cy + radY + 20);
        return mouseX >= cx - 74 && mouseX <= cx + 74 && mouseY >= botRowY - 2 && mouseY <= botRowY + 20;
    }

    private int sliceForPointer(int mouseX, int mouseY) {
        if (slices == null || slices.length == 0 || isOverUtilityButtons(mouseX, mouseY)) return -1;
        int cx = this.width / 2;
        int cy = this.height / 2;
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        if (dx * dx + dy * dy < 24.0 * 24.0) return -1;
        double deg = Math.toDegrees(Math.atan2(dy, dx)) + 90.0;
        if (deg < 0) deg += 360.0;
        return ((int) Math.round(deg / 45.0)) % slices.length;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (holdMode && holdKeyCode >= 0 && keyCode == holdKeyCode) {
            if (hoveredIndex >= 0 && slices != null && hoveredIndex < slices.length) {
                slices[hoveredIndex].action.run();
            }
            if (this.client != null) this.client.setScreen(null);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (holdMode && holdKeyCode >= 0 && holdKeyCode == button && !isOverUtilityButtons((int) mouseX, (int) mouseY)) {
            int idx = sliceForPointer((int) mouseX, (int) mouseY);
            if (idx >= 0 && slices != null && idx < slices.length) {
                slices[idx].action.run();
            }
            if (this.client != null) this.client.setScreen(null);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, UiTheme.scrimBg());
        hoveredIndex = sliceForPointer(mouseX, mouseY);

        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile active = cfg.getActiveProfile();
        BotState.BotSnapshot s = BotState.get(active.name);
        int cx = this.width / 2;
        int cy = this.height / 2;
        int radX = Math.min(126, this.width / 3);
        int radY = Math.min(78, this.height / 3);

        // Highlight indicator around hovered radial slice in holdMode / hover
        if (hoveredIndex >= 0 && slices != null && hoveredIndex < slices.length) {
            double ang = Math.toRadians(hoveredIndex * 45.0 - 90.0);
            int bx = (int) Math.round(cx + Math.cos(ang) * radX) - 46;
            int by = (int) Math.round(cy + Math.sin(ang) * radY) - 15;
            int hl = holdMode ? 0xFFFBBF24 : UiTheme.primaryAccent();
            ctx.fill(bx, by, bx + 92, by + 30, UiTheme.withAlpha(hl, 0x44));
            ctx.fill(bx, by, bx + 92, by + 1, hl);
            ctx.fill(bx, by + 29, bx + 92, by + 30, hl);
            ctx.fill(bx, by, bx + 1, by + 30, hl);
            ctx.fill(bx + 91, by, bx + 92, by + 30, hl);
        }

        String target = cfg.broadcastToSquad && !cfg.botSquad.isEmpty()
                ? ("Đội (" + cfg.botSquad.size() + " bot)")
                : active.displayLabel();
        String hint = (holdMode && hoveredIndex >= 0 && slices != null)
                ? (" • Thả phím chạy: " + slices[hoveredIndex].title)
                : "";
        String title = "VÒNG TRÒN BOT • " + target + hint;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, Math.max(8, cy - radY - 34), UiTheme.textPrimary());

        String hpStr = s.hp >= 0f ? String.format(Locale.ROOT, "%.0f", s.hp) : "--";
        String totStr = s.totemCount >= 0 ? String.valueOf(s.totemCount) : "--";
        String status = s.instanceMismatch
                ? "§c⚠ HTTP 409 Sai luồng!"
                : ("HP: " + hpStr + "  •  Totem: " + totStr + (s.pvpMode ? "  •  §cPvP ON" : "  •  §aAn toàn"));
        int sw = textRenderer.getWidth(status) + 14;
        ctx.fill(cx - sw / 2, cy - 31, cx + sw / 2, cy - 16, UiTheme.cardBg());
        ctx.fill(cx - sw / 2, cy - 31, cx + sw / 2, cy - 30, UiTheme.borderColor());
        ctx.fill(cx - sw / 2, cy - 17, cx + sw / 2, cy - 16, UiTheme.borderColor());
        ctx.drawCenteredTextWithShadow(textRenderer, status, cx, cy - 27, UiTheme.textPrimary());

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
