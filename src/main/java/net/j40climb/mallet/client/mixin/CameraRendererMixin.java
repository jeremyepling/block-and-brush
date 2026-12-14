// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.j40climb.mallet.client.camera.Optics;
import net.minecraft.client.renderer.GameRenderer;
//? if >=26.1 {
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class CameraRendererMixin {
    //? if >=26.3 {
    /*@Shadow @Final private java.util.List<net.minecraft.resources.Identifier> failedPostEffects;

    @Inject(method = "update", at = @At("RETURN"))
    private void workshop$cameraOptics(CallbackInfo ci) {
        Optics.request(((GameRenderer) (Object) this).getRequestedPostEffects(), failedPostEffects);
    }
    *///?} else if >=26.1 {
    @Shadow @Final private com.mojang.blaze3d.resource.CrossFrameResourcePool resourcePool;

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void workshop$cameraOptics(CallbackInfo ci) {
        Optics.apply(resourcePool);
    }
    //?} else {
    /*@Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
    private void workshop$cameraZoom(CallbackInfoReturnable<Double> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue((double) ArchitectsCamera.currentPose().fov());
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void workshop$cameraOptics(CallbackInfo ci) {
        Optics.apply();
    }

    @Inject(method = {"close", "reloadShaders", "resize"}, at = @At("HEAD"))
    private void workshop$releaseOptics(CallbackInfo ci) {
        Optics.reset();
    }
    *///?}

    @Inject(method = {"bobHurt", "bobView", "renderItemInHand"}, at = @At("HEAD"), cancellable = true)
    private void workshop$cameraHidePlayerEffects(CallbackInfo ci) {
        if (ArchitectsCamera.active()) ci.cancel();
    }

    @Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void workshop$cameraHideOutline(CallbackInfoReturnable<Boolean> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue(false);
    }
}
