// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
abstract class CameraActionMixin {
    @Inject(method = {"destroyBlock", "startDestroyBlock", "continueDestroyBlock"}, at = @At("HEAD"), cancellable = true)
    private void workshop$preventMining(CallbackInfoReturnable<Boolean> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue(false);
    }

    @Inject(method = {"useItem", "useItemOn", "interact"
            //? if <26.1 {
            /*, "interactAt"
            *///?}
    }, at = @At("HEAD"), cancellable = true)
    private void workshop$preventUse(CallbackInfoReturnable<InteractionResult> ci) {
        if (ArchitectsCamera.active()) ci.setReturnValue(InteractionResult.FAIL);
    }

    @Inject(method = {"attack", "handlePlaceRecipe", "handleInventoryButtonClick", "handleCreativeModeItemAdd",
            "handleCreativeModeItemDrop", "handleSlotStateChanged",
            //? if >=26.3 {
            /*"dropItem",
            *///?}
            //? if >=26.1 {
            "piercingAttack", "spectate", "handleContainerInput", "handlePickItemFromBlock", "handlePickItemFromEntity"
            //?} else {
            /*"handleInventoryMouseClick", "handlePickItem"
            *///?}
    }, at = @At("HEAD"), cancellable = true)
    private void workshop$preventActions(CallbackInfo ci) {
        if (ArchitectsCamera.active()) ci.cancel();
    }
}
