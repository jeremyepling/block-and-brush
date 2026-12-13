package net.j40climb.mallet.client.mixin;

import net.j40climb.mallet.client.WorkshopTarget;
import net.j40climb.mallet.client.BrushClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MalletScrollMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void workshop$adjust(long window, double horizontal, double vertical, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26.1 {
        if (window != mc.getWindow().handle()) return;
        //?} else {
        /*if (window != mc.getWindow().getWindow()) return;
        *///?}
        //? if >=26.3 {
        /*if (mc.gui.overlay() != null) return;
        *///?} else {
        if (mc.getOverlay() != null) return;
        //?}
        if (BrushClient.scroll(mc,vertical) || WorkshopTarget.scroll(vertical)) ci.cancel();
    }
}
