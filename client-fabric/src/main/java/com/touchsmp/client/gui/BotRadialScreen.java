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

    public BotRadialScreen() {
        super(Text.literal("Vòng tròn Bot"));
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

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, UiTheme.scrimBg());
        ClientConfig cfg = ClientConfig.get();
        ClientConfig.BotProfile active = cfg.getActiveProfile();
        BotState.BotSnapshot s = BotState.get(active.name);
        int cx = this.width / 2;
        int cy = this.height / 2;

        String target = cfg.broadcastToSquad && !cfg.botSquad.isEmpty()
                ? ("Đội (" + cfg.botSquad.size() + " bot)")
                : active.displayLabel();
        String title = "VÒNG TRÒN BOT • " + target;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, Math.max(8, cy - Math.min(78, this.height / 3) - 34), UiTheme.textPrimary());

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
