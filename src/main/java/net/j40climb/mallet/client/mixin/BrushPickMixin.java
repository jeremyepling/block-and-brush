package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.BrushClient;
import net.j40climb.mallet.client.WorkshopTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class BrushPickMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void workshop$waitForPreview(CallbackInfo ci) {
        if (WorkshopTarget.waitingForPreview()) ci.cancel();
    }

    //? if >=26.1 {
    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    *///?}
    private void workshop$sample(CallbackInfo ci) {
        if (WorkshopTarget.toggleMove() || BrushClient.pick((Minecraft)(Object)this)) ci.cancel();
    }
}
