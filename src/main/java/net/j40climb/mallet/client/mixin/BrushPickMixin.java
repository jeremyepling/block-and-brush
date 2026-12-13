package net.j40climb.mallet.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.j40climb.mallet.client.BrushClient;
import net.j40climb.mallet.client.WorkshopClicks;
import net.j40climb.mallet.client.WorkshopTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class BrushPickMixin {
    // Use the attack binding so remaps work, without intercepting mouse events in screens.
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void workshop$select(CallbackInfoReturnable<Boolean> ci) {
        if (WorkshopClicks.attack((Minecraft)(Object)this)) ci.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void workshop$noMining(boolean held, CallbackInfo ci) {
        if (held && WorkshopClicks.active((Minecraft)(Object)this)) ci.cancel();
    }

    // The first call consumes a queued press. The second repeats while held, which
    // could otherwise confirm a second build or open the editor again after Apply.
    @WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 1))
    private boolean workshop$allowRepeat(Minecraft client) {
        return !WorkshopClicks.active(client);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void workshop$waitForPreview(CallbackInfo ci) {
        if (BrushClient.use((Minecraft)(Object)this) || WorkshopTarget.waitingForPreview()) ci.cancel();
    }

    //? if >=26.1 {
    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    //?} else {
    /*@Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    *///?}
    private void workshop$sample(CallbackInfo ci) {
        if (WorkshopTarget.cycleAxis() || BrushClient.pick((Minecraft)(Object)this)) ci.cancel();
    }
}
