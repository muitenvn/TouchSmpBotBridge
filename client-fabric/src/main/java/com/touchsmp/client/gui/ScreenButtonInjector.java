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
        List<ClickableWidget> buttons = Screens.getButtons(screen);
        ModernButton botBtn = new ModernButton(0, 0, creative ? 40 : 44, 18,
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
            if (show) {
                positionInventoryButtons(scr, creative, scr.width, fBot, fRad);
            }
        });
    }

    private static void positionInventoryButtons(Screen screen, boolean creative, int scaledWidth,
                                                 ModernButton botBtn, ModernButton radialBtn) {
        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        int invX = acc.touchsmp$getX();
        int invY = acc.touchsmp$getY();
        if (creative) {
            int rightSpace = scaledWidth - (invX + CREATIVE_INV_W);
            if (rightSpace >= 46) {
                botBtn.setX(invX + CREATIVE_INV_W + 4);
                botBtn.setY(Math.max(4, invY + 6));
                radialBtn.setX(invX + CREATIVE_INV_W + 4);
                radialBtn.setY(Math.max(25, invY + 27));
            } else {
                int y = Math.max(2, invY - 46);
                botBtn.setX(Math.max(4, invX + CREATIVE_INV_W - 40));
                botBtn.setY(y);
                radialBtn.setX(Math.max(4, botBtn.getX() - 23));
                radialBtn.setY(y);
            }
        } else {
            int y = Math.max(3, invY - 21);
            int rightEdge = Math.min(scaledWidth - 4, invX + SURVIVAL_INV_W);
            botBtn.setX(Math.max(28, rightEdge - 44));
            botBtn.setY(y);
            radialBtn.setX(Math.max(4, botBtn.getX() - 23));
            radialBtn.setY(y);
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
    }
}
