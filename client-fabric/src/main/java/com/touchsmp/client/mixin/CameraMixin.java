package com.touchsmp.client.mixin;

import com.touchsmp.client.camera.DuelCameraController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean thirdPerson;

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void touchsmp$applyDuelCamera(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                          boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (!DuelCameraController.active || focusedEntity == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        DuelCameraController.onRenderFrame(client);
        if (!DuelCameraController.hasPose()) {
            return;
        }
        this.thirdPerson = true;
        this.setPos(DuelCameraController.camX, DuelCameraController.camY, DuelCameraController.camZ);
        this.setRotation(DuelCameraController.camYaw, DuelCameraController.camPitch);
    }
}
