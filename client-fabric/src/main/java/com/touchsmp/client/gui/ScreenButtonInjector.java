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

        final ModernButton fBot = botBtn;
        final ModernButton fRad = radialBtn;
        positionInventoryButtons(screen, creative, scaledWidth, fBot, fRad);
        buttons.add(fBot);
        buttons.add(fRad);

        // Keep buttons aligned if player toggles the recipe book or resizes window
        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            boolean show = ClientConfig.get().showQuickOpenButtons;
            fBot.visible = show;
            fRad.visible = show;
            if (show && scr instanceof HandledScreenAccessor) {
                positionInventoryButtons(scr, creative, scr.width, fBot, fRad);
            }
        });
    }

    private static void positionInventoryButtons(Screen screen, boolean creative, int scaledWidth,
                                                 ModernButton botBtn, ModernButton radialBtn) {
        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        int invX = acc.touchsmp$getX();
        int invY = acc.touchsmp$getY();
        int panelW = creative ? CREATIVE_INV_W : SURVIVAL_INV_W;
        int rightEdge = invX + panelW;
        int rightSpace = scaledWidth - rightEdge;

        if (creative) {
            if (rightSpace >= 46) {
                // Plenty of room on the right (standard & wide mobile landscape)
                botBtn.setX(rightEdge + 4);
                botBtn.setY(Math.max(4, invY + 6));
                radialBtn.setX(rightEdge + 4);
                radialBtn.setY(Math.max(25, invY + 27));
            } else if (invY >= 22) {
                // Place cleanly above creative panel edge when width is tight
                int y = invY - 21;
                botBtn.setX(Math.max(4, Math.min(scaledWidth - 44, rightEdge - 40)));
                botBtn.setY(y);
                radialBtn.setX(Math.max(4, botBtn.getX() - 23));
                radialBtn.setY(y);
            } else {
                // Ultra-compact fallback pinned top-right clear of tabs
                botBtn.setX(Math.max(4, scaledWidth - 44));
                botBtn.setY(3);
                radialBtn.setX(Math.max(4, botBtn.getX() - 23));
                radialBtn.setY(3);
            }
            return;
        }

        // Survival InventoryScreen: smart 4-way non-overlapping placement for PojavLauncher
        if (invY >= 23) {
            // Standard: above top-right of inventory panel (never covers slots or recipe book!)
            int y = invY - 21;
            int clampedRight = Math.min(scaledWidth - 4, rightEdge);
            botBtn.setX(Math.max(28, clampedRight - 42));
            botBtn.setY(y);
            radialBtn.setX(Math.max(4, botBtn.getX() - 23));
            radialBtn.setY(y);
        } else if (rightSpace >= 48) {
            // Short screen height (high GUI scale on PojavLauncher): mount vertically on the right
            botBtn.setX(rightEdge + 4);
            botBtn.setY(Math.max(4, invY + 4));
            radialBtn.setX(rightEdge + 4);
            radialBtn.setY(Math.max(25, invY + 25));
        } else if (invX >= 48) {
            // Recipe book closed / shifted right: mount top-left clear of inventory
            botBtn.setX(4);
            botBtn.setY(4);
            radialBtn.setX(4);
            radialBtn.setY(25);
        } else {
            // Last-resort corner pin
            botBtn.setX(Math.max(4, scaledWidth - 46));
            botBtn.setY(2);
            radialBtn.setX(Math.max(4, botBtn.getX() - 23));
            radialBtn.setY(2);
        }
    }

    private static void injectPauseButtons(Screen screen, int scaledWidth) {
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        int xBot = Math.max(4, scaledWidth - 96);
        int xRad = Math.max(4, scaledWidth - 28);
        ModernButton botBtn = new ModernButton(xBot, 8, 65, 20, "Bot Menu", UiTheme.Tone.PRIMARY, false, b -> {
            net.minecraft.client.MinecraftClient.getInstance().setScreen(new TouchSmpScreen(screen));
        });
        ModernButton radialBtn = new ModernButton(xRad, 8, 22, 20, "◎", UiTheme.Tone.WARN, false, b -> {
            net.minecraft.client.MinecraftClient.getInstance().setScreen(new BotRadialScreen());
        });
        buttons.add(botBtn);
        buttons.add(radialBtn);

        ScreenEvents.beforeRender(screen).register((scr, ctx, mouseX, mouseY, delta) -> {
            boolean show = ClientConfig.get().showQuickOpenButtons;
            botBtn.visible = show;
            radialBtn.visible = show;
            if (show) {
                botBtn.setX(Math.max(4, scr.width - 96));
                radialBtn.setX(Math.max(4, scr.width - 28));
            }
        });
    }
}
