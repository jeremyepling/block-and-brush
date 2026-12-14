// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
abstract class CameraScreenEffectMixin {
    //? if >=26.3 {
    /*@Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    *///?} else {
    @Inject(method = "renderScreenEffect", at = @At("HEAD"), cancellable = true)
    //?}
    //? if >=26.1 {
    private void workshop$cameraHideOverlays(CallbackInfo ci) {
    //?} else {
    /*private static void workshop$cameraHideOverlays(CallbackInfo ci) {
    *///?}
        if (ArchitectsCamera.active()) ci.cancel();
    }
}
