package com.touchsmp.client.gui;

import com.touchsmp.client.TouchSmpClientMod;
import com.touchsmp.client.camera.DuelCameraController;
import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.mixin.HandledScreenAccessor;
import com.touchsmp.client.state.BotState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.List;

/**
 * Adds quick-open buttons inside InventoryScreen, CreativeInventoryScreen & GameMenuScreen:
 *   - Bot, ◎ (Radial), /menu (Server UI), ★ Chỉ số
 *   - Contextual: Tắt Cam (duel cam active), ✔ Nhận TPA (pending TPA), ↺ /back (within 5m of death)
 * Safely clamped inside viewport bounds even on narrow PojavLauncher phone screens (sw=320).
 */
public final class ScreenButtonInjector {
    private static final int SURVIVAL_INV_W = 176;
    private static final int CREATIVE_INV_W = 195;

    private ScreenButtonInjector() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!ClientConfig.get().showQuickOpenButtons) return;
            if (screen instanceof InventoryScreen) {
                injectInventoryButtons(screen, false, scaledWidth);
            } else if (screen instanceof CreativeInventoryScreen) {
                injectInventoryButtons(screen, true, scaledWidth);
            } else if (screen instanceof GameMenuScreen) {
                injectPauseButtons(screen, scaledWidth);
            }
        });
    }

    private static void injectInventoryButtons(Screen screen, boolean creative, int scaledWidth) {
        if (!(screen instanceof HandledScreenAccessor)) return;
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        boolean large = ClientConfig.get().touchLargeMode;
        int bh = large ? 20 : 18;

        ModernButton botBtn = new ModernButton(0, 0, creative ? 42 : 44, bh, "Bot",
                UiTheme.Tone.PRIMARY, false, b -> MinecraftClient.getInstance().setScreen(new TouchSmpScreen(screen)))
                .setIcon(new ItemStack(Items.COMMAND_BLOCK))
                .setTooltipText("Mở menu TouchSmpBotBridge");
        ModernButton radialBtn = new ModernButton(0, 0, 20, bh, "◎",
                UiTheme.Tone.WARN, false, b -> MinecraftClient.getInstance().setScreen(new BotRadialScreen()))
                .setTooltipText("Vòng tròn Bot nhanh");
        ModernButton menuBtn = new ModernButton(0, 0, 42, bh, "/menu",
                UiTheme.Tone.ACCENT, false, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "menu");
            mc.setScreen(null);
        }).setTooltipText("Mở Menu Nhanh của Server");
        ModernButton statusBtn = new ModernButton(0, 0, 48, bh, "★ Chỉ số",
                UiTheme.Tone.INFO, false, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.sendBotCommand(mc, ClientConfig.get().cmd("trangthai"), true);
            mc.setScreen(null);
        });
        ModernButton camOffBtn = new ModernButton(0, 0, 50, bh, "Tắt Cam",
                UiTheme.Tone.DANGER, false, b -> DuelCameraController.setActive(false, MinecraftClient.getInstance()));
        ModernButton tpaBtn = new ModernButton(0, 0, 62, bh, "✔ Nhận TPA",
                UiTheme.Tone.SUCCESS, true, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "tpaccept");
            BotState.pendingTpaExpireMs = 0L;
            mc.setScreen(null);
        });
        ModernButton backBtn = new ModernButton(0, 0, 50, bh, "↺ /back",
                UiTheme.Tone.WARN, true, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "back");
            mc.setScreen(null);
        }).setTooltipText("Quay lại điểm chết gần nhất");

        positionInventoryButtons(screen, creative, scaledWidth, botBtn, radialBtn, menuBtn, statusBtn, camOffBtn, tpaBtn, backBtn);
        buttons.add(botBtn);
        buttons.add(radialBtn);
        buttons.add(menuBtn);
        buttons.add(statusBtn);
        buttons.add(camOffBtn);
        buttons.add(tpaBtn);
        buttons.add(backBtn);

        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            ClientConfig cfg = ClientConfig.get();
            boolean show = cfg.showQuickOpenButtons;
            botBtn.visible = show;
            radialBtn.visible = show;
            menuBtn.visible = show && cfg.serverPluginIntegration;
            statusBtn.visible = show;
            camOffBtn.visible = show && DuelCameraController.active;
            tpaBtn.visible = show && BotState.hasPendingTpa();
            backBtn.visible = show && cfg.hasRecentDeathPoint();
            if (show && scr instanceof HandledScreenAccessor) {
                positionInventoryButtons(scr, creative, scr.width, botBtn, radialBtn, menuBtn, statusBtn, camOffBtn, tpaBtn, backBtn);
            }
        });
    }

    private static void positionInventoryButtons(Screen screen, boolean creative, int scaledWidth,
                                                 ModernButton botBtn, ModernButton radialBtn, ModernButton menuBtn,
                                                 ModernButton statusBtn, ModernButton camOffBtn,
                                                 ModernButton tpaBtn, ModernButton backBtn) {
        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        int invX = acc.touchsmp$getX();
        int invY = acc.touchsmp$getY();
        int panelW = creative ? CREATIVE_INV_W : SURVIVAL_INV_W;
        int rightEdge = invX + panelW;
        int rightSpace = scaledWidth - rightEdge;
        int step = botBtn.getHeight() + 3;

        if (rightSpace >= 58) {
            // Stack cleanly down the right side of the inventory panel
            int bx = Math.min(scaledWidth - 52, rightEdge + 4);
            int y = Math.max(4, invY + 4);
            botBtn.setX(bx); botBtn.setY(y); y += step;
            radialBtn.setX(bx); radialBtn.setY(y);
            if (menuBtn.visible) { menuBtn.setX(Math.min(scaledWidth - menuBtn.getWidth() - 2, bx + 22)); menuBtn.setY(y); }
            y += step;
            statusBtn.setX(bx); statusBtn.setY(y); y += step;
            if (camOffBtn.visible) { camOffBtn.setX(bx); camOffBtn.setY(y); y += step; }
            if (tpaBtn.visible) { tpaBtn.setX(Math.min(scaledWidth - tpaBtn.getWidth() - 2, bx)); tpaBtn.setY(y); y += step; }
            if (backBtn.visible) { backBtn.setX(bx); backBtn.setY(y); }
        } else if (invY >= step + 2) {
            // Top bar above inventory panel (clamped safely inside viewport)
            int y = invY - step;
            int rx = Math.min(scaledWidth - 4, rightEdge);
            rx -= botBtn.getWidth();
            botBtn.setX(Math.max(4, rx)); botBtn.setY(y);
            rx = botBtn.getX() - radialBtn.getWidth() - 3;
            radialBtn.setX(Math.max(4, rx)); radialBtn.setY(y);
            rx = radialBtn.getX();
            if (menuBtn.visible && rx >= menuBtn.getWidth() + 6) {
                menuBtn.setX(rx - menuBtn.getWidth() - 3); menuBtn.setY(y);
                rx = menuBtn.getX();
            } else if (menuBtn.visible) {
                menuBtn.setX(4); menuBtn.setY(Math.max(2, y - step));
            }
            if (rx >= statusBtn.getWidth() + 6) {
                statusBtn.setX(rx - statusBtn.getWidth() - 3); statusBtn.setY(y);
            } else {
                statusBtn.setX(Math.max(4, invX)); statusBtn.setY(Math.max(2, y - step));
            }
            // Contextual pills stack safely inside left viewport margin
            int cy = Math.max(4, invY + 4);
            if (camOffBtn.visible) { camOffBtn.setX(4); camOffBtn.setY(cy); cy += step; }
            if (tpaBtn.visible) { tpaBtn.setX(4); tpaBtn.setY(cy); cy += step; }
            if (backBtn.visible) { backBtn.setX(4); backBtn.setY(cy); }
        } else {
            // Ultra-compact mobile fallback: pin top-right strip
            int rx = scaledWidth - 4;
            rx -= botBtn.getWidth();
            botBtn.setX(Math.max(4, rx)); botBtn.setY(2);
            rx = botBtn.getX() - radialBtn.getWidth() - 2;
            radialBtn.setX(Math.max(4, rx)); radialBtn.setY(2);
            rx = radialBtn.getX();
            if (menuBtn.visible) { rx -= (menuBtn.getWidth() + 2); menuBtn.setX(Math.max(4, rx)); menuBtn.setY(2); }
            statusBtn.setX(Math.max(4, rx - statusBtn.getWidth() - 2)); statusBtn.setY(2);
            int ny = 2 + step;
            if (camOffBtn.visible) { camOffBtn.setX(Math.max(4, scaledWidth - camOffBtn.getWidth() - 4)); camOffBtn.setY(ny); ny += step; }
            if (tpaBtn.visible) { tpaBtn.setX(Math.max(4, scaledWidth - tpaBtn.getWidth() - 4)); tpaBtn.setY(ny); ny += step; }
            if (backBtn.visible) { backBtn.setX(Math.max(4, scaledWidth - backBtn.getWidth() - 4)); backBtn.setY(ny); }
        }
    }

    private static void injectPauseButtons(Screen screen, int scaledWidth) {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        ModernButton botBtn = new ModernButton(Math.max(4, scaledWidth - 96), 8, 65, 20, "Bot Menu",
                UiTheme.Tone.PRIMARY, false, b -> MinecraftClient.getInstance().setScreen(new TouchSmpScreen(screen)))
                .setIcon(new ItemStack(Items.COMMAND_BLOCK));
        ModernButton radialBtn = new ModernButton(Math.max(4, scaledWidth - 28), 8, 22, 20, "◎",
                UiTheme.Tone.WARN, false, b -> MinecraftClient.getInstance().setScreen(new BotRadialScreen()));
        ModernButton menuBtn = new ModernButton(Math.max(4, scaledWidth - 142), 8, 43, 20, "/menu",
                UiTheme.Tone.ACCENT, false, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "menu");
            mc.setScreen(null);
        });
        ModernButton statusBtn = new ModernButton(Math.max(4, scaledWidth - 197), 8, 52, 20, "★ Chỉ số",
                UiTheme.Tone.INFO, false, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.sendBotCommand(mc, ClientConfig.get().cmd("trangthai"), true);
            mc.setScreen(null);
        });
        ModernButton camOffBtn = new ModernButton(Math.max(4, scaledWidth - 58), 32, 52, 18, "Tắt Cam",
                UiTheme.Tone.DANGER, false, b -> DuelCameraController.setActive(false, MinecraftClient.getInstance()));
        ModernButton tpaBtn = new ModernButton(Math.max(4, scaledWidth - 124), 32, 62, 18, "✔ Nhận TPA",
                UiTheme.Tone.SUCCESS, true, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "tpaccept");
            BotState.pendingTpaExpireMs = 0L;
            mc.setScreen(null);
        });
        ModernButton backBtn = new ModernButton(Math.max(4, scaledWidth - 180), 32, 52, 18, "↺ /back",
                UiTheme.Tone.WARN, true, b -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            TouchSmpClientMod.runServerCommand(mc, "back");
            mc.setScreen(null);
        });

        buttons.add(botBtn);
        buttons.add(radialBtn);
        buttons.add(menuBtn);
        buttons.add(statusBtn);
        buttons.add(camOffBtn);
        buttons.add(tpaBtn);
        buttons.add(backBtn);

        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            ClientConfig cfg = ClientConfig.get();
            boolean show = cfg.showQuickOpenButtons;
            botBtn.visible = show;
            radialBtn.visible = show;
            menuBtn.visible = show && cfg.serverPluginIntegration;
            statusBtn.visible = show;
            camOffBtn.visible = show && DuelCameraController.active;
            tpaBtn.visible = show && BotState.hasPendingTpa();
            backBtn.visible = show && cfg.hasRecentDeathPoint();
            if (show) {
                int rx = scr.width - 6;
                radialBtn.setX(Math.max(4, rx - radialBtn.getWidth())); rx = radialBtn.getX() - 3;
                botBtn.setX(Math.max(4, rx - botBtn.getWidth())); rx = botBtn.getX() - 3;
                if (menuBtn.visible) { menuBtn.setX(Math.max(4, rx - menuBtn.getWidth())); rx = menuBtn.getX() - 3; }
                statusBtn.setX(Math.max(4, rx - statusBtn.getWidth()));

                int rx2 = scr.width - 6;
                if (camOffBtn.visible) { camOffBtn.setX(Math.max(4, rx2 - camOffBtn.getWidth())); rx2 = camOffBtn.getX() - 4; }
                if (tpaBtn.visible) { tpaBtn.setX(Math.max(4, rx2 - tpaBtn.getWidth())); rx2 = tpaBtn.getX() - 4; }
                if (backBtn.visible) { backBtn.setX(Math.max(4, rx2 - backBtn.getWidth())); }
            }
        });
    }
}
