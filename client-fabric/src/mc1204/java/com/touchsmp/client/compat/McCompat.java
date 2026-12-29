package com.touchsmp.client.compat;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

public final class McCompat {
    public static final String MC_VERSION = "1.20.4";

    private McCompat() {
    }

    public static Identifier id(String namespace, String path) {
        return new Identifier(namespace, path);
    }

    public static void registerHudRenderer(HudConsumer consumer) {
        HudRenderCallback.EVENT.register((DrawContext ctx, float tickDelta) -> consumer.render(ctx, tickDelta));
    }

    @FunctionalInterface
    public interface HudConsumer {
        void render(DrawContext ctx, float tickDelta);
    }
}
