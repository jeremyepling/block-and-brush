// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
//? if >=26.1 {
abstract class CameraPlayerInputMixin extends net.minecraft.client.player.ClientInput {
//?} else {
/*abstract class CameraPlayerInputMixin extends net.minecraft.client.player.Input {
*///?}
    @Inject(method = "tick", at = @At("TAIL"))
    private void workshop$neutralInput(CallbackInfo ci) {
        if (!ArchitectsCamera.active()) return;
        //? if >=26.1 {
        keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
        moveVector = net.minecraft.world.phys.Vec2.ZERO;
        //?} else {
        /*forwardImpulse = leftImpulse = 0;
        up = down = left = right = jumping = shiftKeyDown = false;
        *///?}
    }
}
