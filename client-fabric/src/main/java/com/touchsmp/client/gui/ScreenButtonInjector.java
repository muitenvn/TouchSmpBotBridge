package com.touchsmp.client.gui;

import com.touchsmp.client.config.ClientConfig;
import com.touchsmp.client.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ClickableWidget;

import java.util.List;

/**
 * Adds unobtrusive quick-open Bot Menu + Radial Wheel buttons inside:
 *   - InventoryScreen (tracks panel x/y even when Recipe Book opens/closes)
 *   - CreativeInventoryScreen (side-mounted clear of tabs & slots)
 *   - GameMenuScreen (top-right corner clear of pause stack)
 * Controlled by ClientConfig.showQuickOpenButtons (default: true).
 */
public final class ScreenButtonInjector {
    private static final int SURVIVAL_INV_W = 176;
    private static final int CREATIVE_INV_W = 195;

    private ScreenButtonInjector() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!ClientConfig.get().showQuickOpenButtons) {
                return;
            }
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
        if (!(screen instanceof HandledScreenAccessor)) {
            return;
        }
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        ModernButton botBtn = new ModernButton(0, 0, creative ? 40 : 42, 18,
                "Bot", UiTheme.Tone.PRIMARY, false, b -> {
            if (b != null) {
                net.minecraft.client.MinecraftClient.getInstance().setScreen(new TouchSmpScreen(screen));
            }
        });
        ModernButton radialBtn = new ModernButton(0, 0, 20, 18,
                "◎", UiTheme.Tone.WARN, false, b -> {
            if (b != null) {
                net.minecraft.client.MinecraftClient.getInstance().setScreen(new BotRadialScreen());
            }
        });
        ModernButton statusBtn = new ModernButton(0, 0, 48, 18,
                "★ Chỉ số", UiTheme.Tone.INFO, false, b -> {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            com.touchsmp.client.TouchSmpClientMod.sendBotCommand(mc, ClientConfig.get().cmd("trangthai"), true);
            mc.setScreen(null);
        });
        ModernButton camOffBtn = new ModernButton(0, 0, 50, 18,
                "Tắt Cam", UiTheme.Tone.DANGER, false, b -> {
            com.touchsmp.client.camera.DuelCameraController.setActive(false, net.minecraft.client.MinecraftClient.getInstance());
        });
        ModernButton tpaBtn = new ModernButton(0, 0, 62, 18,
                "✔ Nhận TPA", UiTheme.Tone.SUCCESS, true, b -> {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            com.touchsmp.client.TouchSmpClientMod.runServerCommand(mc, "tpaccept");
            com.touchsmp.client.state.BotState.pendingTpaExpireMs = 0L;
            mc.setScreen(null);
        });

        positionInventoryButtons(screen, creative, scaledWidth, botBtn, radialBtn, statusBtn, camOffBtn, tpaBtn);
        buttons.add(botBtn);
        buttons.add(radialBtn);
        buttons.add(statusBtn);
        buttons.add(camOffBtn);
        buttons.add(tpaBtn);

        // Keep buttons aligned if player toggles the recipe book or resizes window
        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            boolean show = ClientConfig.get().showQuickOpenButtons;
            botBtn.visible = show;
            radialBtn.visible = show;
            statusBtn.visible = show;
            camOffBtn.visible = show && com.touchsmp.client.camera.DuelCameraController.active;
            tpaBtn.visible = show && com.touchsmp.client.state.BotState.hasPendingTpa();
            if (show && scr instanceof HandledScreenAccessor) {
                positionInventoryButtons(scr, creative, scr.width, botBtn, radialBtn, statusBtn, camOffBtn, tpaBtn);
            }
        });
    }

    private static void positionInventoryButtons(Screen screen, boolean creative, int scaledWidth,
                                                 ModernButton botBtn, ModernButton radialBtn,
                                                 ModernButton statusBtn, ModernButton camOffBtn, ModernButton tpaBtn) {
        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        int invX = acc.touchsmp$getX();
        int invY = acc.touchsmp$getY();
        int panelW = creative ? CREATIVE_INV_W : SURVIVAL_INV_W;
        int rightEdge = invX + panelW;
        int rightSpace = scaledWidth - rightEdge;

        if (creative) {
            if (rightSpace >= 54) {
                int bx = rightEdge + 4;
                int y = Math.max(4, invY + 4);
                botBtn.setX(bx);
                botBtn.setY(y);
                radialBtn.setX(bx);
                radialBtn.setY(y + 21);
                statusBtn.setX(bx);
                statusBtn.setY(y + 42);
                int ny = y + 63;
                if (camOffBtn.visible) { camOffBtn.setX(bx); camOffBtn.setY(ny); ny += 21; }
                if (tpaBtn.visible) { tpaBtn.setX(bx); tpaBtn.setY(ny); }
            } else if (invY >= 22) {
                int y = invY - 21;
                botBtn.setX(Math.max(4, Math.min(scaledWidth - 44, rightEdge - 40)));
                botBtn.setY(y);
                radialBtn.setX(Math.max(4, botBtn.getX() - 23));
                radialBtn.setY(y);
                int nx = radialBtn.getX();
                if (nx >= 55) {
                    statusBtn.setX(nx - 51);
                    statusBtn.setY(y);
                    nx = statusBtn.getX();
                } else {
                    statusBtn.setX(Math.max(4, invX));
                    statusBtn.setY(Math.max(2, y - 21));
                    nx = statusBtn.getX();
                }
                int overflowY = Math.max(4, invY + 4);
                if (camOffBtn.visible) {
                    if (nx >= 57) {
                        camOffBtn.setX(nx - 53);
                        camOffBtn.setY(y);
                        nx = camOffBtn.getX();
                    } else {
                        camOffBtn.setX(4);
                        camOffBtn.setY(overflowY);
                        overflowY += 21;
                    }
                }
                if (tpaBtn.visible) {
                    if (nx >= 69) {
                        tpaBtn.setX(nx - 65);
                        tpaBtn.setY(y);
                    } else {
                        tpaBtn.setX(4);
                        tpaBtn.setY(overflowY);
                    }
                }
            } else {
                botBtn.setX(Math.max(4, scaledWidth - 44));
                botBtn.setY(3);
                radialBtn.setX(Math.max(4, botBtn.getX() - 23));
                radialBtn.setY(3);
                statusBtn.setX(Math.max(4, radialBtn.getX() - 51));
                statusBtn.setY(3);
                int ny = 24;
                if (camOffBtn.visible) { camOffBtn.setX(Math.max(4, scaledWidth - 54)); camOffBtn.setY(ny); ny += 21; }
                if (tpaBtn.visible) { tpaBtn.setX(Math.max(4, scaledWidth - 66)); tpaBtn.setY(ny); }
            }
            return;
        }

        // Survival InventoryScreen: smart 4-way non-overlapping placement for PojavLauncher
        if (invY >= 23) {
            int y = invY - 21;
            int clampedRight = Math.min(scaledWidth - 4, rightEdge);
            botBtn.setX(Math.max(28, clampedRight - 42));
            botBtn.setY(y);
            radialBtn.setX(Math.max(4, botBtn.getX() - 23));
            radialBtn.setY(y);
            statusBtn.setX(Math.max(4, radialBtn.getX() - 51));
            statusBtn.setY(y);
            int nx = statusBtn.getX();
            if (camOffBtn.visible && nx >= 54) {
                camOffBtn.setX(nx - 53);
                camOffBtn.setY(y);
                nx = camOffBtn.getX();
            } else if (camOffBtn.visible) {
                camOffBtn.setX(Math.max(4, rightEdge + 4));
                camOffBtn.setY(Math.max(4, invY + 4));
            }
            if (tpaBtn.visible && nx >= 66) {
                tpaBtn.setX(nx - 65);
                tpaBtn.setY(y);
            } else if (tpaBtn.visible) {
                tpaBtn.setX(Math.max(4, rightEdge + 4));
                tpaBtn.setY(Math.max(25, invY + 25));
            }
        } else if (rightSpace >= 54) {
            int bx = rightEdge + 4;
            int y = Math.max(4, invY + 4);
            botBtn.setX(bx);
            botBtn.setY(y);
            radialBtn.setX(bx);
            radialBtn.setY(y + 21);
            statusBtn.setX(bx);
            statusBtn.setY(y + 42);
            int ny = y + 63;
            if (camOffBtn.visible) { camOffBtn.setX(bx); camOffBtn.setY(ny); ny += 21; }
            if (tpaBtn.visible) { tpaBtn.setX(bx); tpaBtn.setY(ny); }
        } else if (invX >= 54) {
            botBtn.setX(4);
            botBtn.setY(4);
            radialBtn.setX(4);
            radialBtn.setY(25);
            statusBtn.setX(4);
            statusBtn.setY(46);
            int ny = 67;
            if (camOffBtn.visible) { camOffBtn.setX(4); camOffBtn.setY(ny); ny += 21; }
            if (tpaBtn.visible) { tpaBtn.setX(4); tpaBtn.setY(ny); }
        } else {
            botBtn.setX(Math.max(4, scaledWidth - 46));
            botBtn.setY(2);
            radialBtn.setX(Math.max(4, botBtn.getX() - 23));
            radialBtn.setY(2);
            statusBtn.setX(Math.max(4, radialBtn.getX() - 51));
            statusBtn.setY(2);
            int ny = 23;
            if (camOffBtn.visible) { camOffBtn.setX(Math.max(4, scaledWidth - 54)); camOffBtn.setY(ny); ny += 21; }
            if (tpaBtn.visible) { tpaBtn.setX(Math.max(4, scaledWidth - 66)); tpaBtn.setY(ny); }
        }
    }

    private static void injectPauseButtons(Screen screen, int scaledWidth) {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        ModernButton botBtn = new ModernButton(Math.max(4, scaledWidth - 96), 8, 65, 20, "Bot Menu", UiTheme.Tone.PRIMARY, false, b -> {
            net.minecraft.client.MinecraftClient.getInstance().setScreen(new TouchSmpScreen(screen));
        });
        ModernButton radialBtn = new ModernButton(Math.max(4, scaledWidth - 28), 8, 22, 20, "◎", UiTheme.Tone.WARN, false, b -> {
            net.minecraft.client.MinecraftClient.getInstance().setScreen(new BotRadialScreen());
        });
        ModernButton statusBtn = new ModernButton(Math.max(4, scaledWidth - 151), 8, 52, 20, "★ Chỉ số", UiTheme.Tone.INFO, false, b -> {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            com.touchsmp.client.TouchSmpClientMod.sendBotCommand(mc, ClientConfig.get().cmd("trangthai"), true);
            mc.setScreen(null);
        });
        ModernButton camOffBtn = new ModernButton(Math.max(4, scaledWidth - 58), 32, 52, 18, "Tắt Cam", UiTheme.Tone.DANGER, false, b -> {
            com.touchsmp.client.camera.DuelCameraController.setActive(false, net.minecraft.client.MinecraftClient.getInstance());
        });
        ModernButton tpaBtn = new ModernButton(Math.max(4, scaledWidth - 124), 32, 62, 18, "✔ Nhận TPA", UiTheme.Tone.SUCCESS, true, b -> {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            com.touchsmp.client.TouchSmpClientMod.runServerCommand(mc, "tpaccept");
            com.touchsmp.client.state.BotState.pendingTpaExpireMs = 0L;
            mc.setScreen(null);
        });
        buttons.add(botBtn);
        buttons.add(radialBtn);
        buttons.add(statusBtn);
        buttons.add(camOffBtn);
        buttons.add(tpaBtn);

        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            boolean show = ClientConfig.get().showQuickOpenButtons;
            botBtn.visible = show;
            radialBtn.visible = show;
            statusBtn.visible = show;
            camOffBtn.visible = show && com.touchsmp.client.camera.DuelCameraController.active;
            tpaBtn.visible = show && com.touchsmp.client.state.BotState.hasPendingTpa();
            if (show) {
                botBtn.setX(Math.max(4, scr.width - 96));
                radialBtn.setX(Math.max(4, scr.width - 28));
                statusBtn.setX(Math.max(4, scr.width - 151));
                camOffBtn.setX(Math.max(4, scr.width - 58));
                tpaBtn.setX(Math.max(4, scr.width - (camOffBtn.visible ? 124 : 68)));
            }
        });
    }
}
