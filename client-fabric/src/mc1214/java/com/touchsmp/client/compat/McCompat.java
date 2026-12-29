package com.touchsmp.client.compat;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

public final class McCompat {
    public static final String MC_VERSION = "1.21.4";

    private McCompat() {
    }

    public static Identifier id(String namespace, String path) {
        return Identifier.of(namespace, path);
    }

    public static void registerHudRenderer(HudConsumer consumer) {
        HudRenderCallback.EVENT.register((DrawContext ctx, RenderTickCounter tickCounter) ->
                consumer.render(ctx, tickCounter.getTickDelta(true)));
    }

    @FunctionalInterface
    public interface HudConsumer {
        void render(DrawContext ctx, float tickDelta);
    }
}
