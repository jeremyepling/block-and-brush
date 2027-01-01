package net.j40climb.mallet.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.client.WorkshopClicks;
import net.j40climb.mallet.client.WorkshopUndo;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
//? if <26.1 {
/*import org.lwjgl.glfw.GLFW;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class WorkshopUndoMixin {
    // Read modifiers on the actual press. Ctrl can already be up at the next tick.
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    //? if >=26.1 {
    private void workshop$undo(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle()) return;
        int key = event.key();
        //? if >=26.3 {
        /*boolean z = event.shortcutKey() == InputConstants.KEYCODE_Z;
        *///?} else {
        boolean z = event.key() == InputConstants.KEY_Z;
        //?}
        boolean controlOnly = (event.modifiers() & (InputConstants.MOD_CONTROL | InputConstants.MOD_SHIFT
                | InputConstants.MOD_ALT | InputConstants.MOD_SUPER)) == InputConstants.MOD_CONTROL;
    //?} else {
    /*private void workshop$undo(long window, int key, int scan, int action, int modifiers, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().getWindow()) return;
        boolean z = key == InputConstants.KEY_Z;
        int mask = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER;
        boolean controlOnly = (modifiers & mask) == GLFW.GLFW_MOD_CONTROL;
    *///?}
        if (action != InputConstants.PRESS) return;
        if (key == InputConstants.KEY_ESCAPE && WorkshopClicks.escape(mc)) ci.cancel();
        else if (z && controlOnly && WorkshopUndo.press(mc)) ci.cancel();
        //? if >=26.1 {
        else WorkshopClicks.rectanglePress(mc, binding -> binding.matches(event));
        //?} else {
        /*else WorkshopClicks.rectanglePress(mc, binding -> binding.matches(key, scan));
        *///?}
    }
}
