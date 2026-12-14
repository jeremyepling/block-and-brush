// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyboardHandler.class)
abstract class CameraKeyboardMixin {
    @Inject(method = "handleDebugKeys", at = @At("HEAD"), cancellable = true)
    private void workshop$cameraDebug(CallbackInfoReturnable<Boolean> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue(true);
    }
}
