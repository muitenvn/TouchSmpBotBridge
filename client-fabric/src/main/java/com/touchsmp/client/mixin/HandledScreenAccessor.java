package com.touchsmp.client.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes HandledScreen x/y so quick-open buttons track the inventory panel
 * cleanly even when the recipe book opens or closes.
 */
@Mixin(HandledScreen.class)
public interface HandledScreenAccessor {
    @Accessor("x")
    int touchsmp$getX();

    @Accessor("y")
    int touchsmp$getY();
}
