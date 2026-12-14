// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class CameraInputMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void workshop$cameraInput(CallbackInfo ci) {
        if (!ArchitectsCamera.active()) return;
        Minecraft client = (Minecraft) (Object) this;
        // Keep F1 available for clean screenshots. F2 is handled separately by vanilla.
        //? if >=26.3 {
        /*while (client.options.keyToggleGui.consumeClick()) client.gui.hud.toggle();
        *///?} else if >=26.1 {
        while (client.options.keyToggleGui.consumeClick()) client.options.hideGui = !client.options.hideGui;
        //?}
        ArchitectsCamera.input(client);
        ci.cancel();
    }
}
