// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class CameraTransformMixin {
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow private boolean detached;

    //? if >=26.1 {
    @Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
    private void workshop$cameraZoom(CallbackInfoReturnable<Float> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue(ArchitectsCamera.currentPose().fov());
    }

    @Inject(method = "alignWithEntity", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "setup", at = @At("TAIL"))
    *///?}
    private void workshop$cameraTransform(CallbackInfo ci) {
        if (!ArchitectsCamera.active()) return;
        ArchitectsCamera.advanceFlight();
        if (!ArchitectsCamera.active()) return;
        var pose = ArchitectsCamera.currentPose();
        Vec3 position = pose.position();
        setPosition(position);
        setRotation(pose.yaw(), pose.pitch());
        detached = !Minecraft.getInstance().player.getBoundingBox().inflate(0.45).contains(position);
        //? if >=26.1 {
        ci.cancel();
        //?}
    }
}
