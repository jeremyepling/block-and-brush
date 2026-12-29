package net.j40climb.mallet.playtest.mixin;

import net.j40climb.mallet.client.PlaytestInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Supply a held key only at the native input read. Wands still owns its bindings, edges and actions. */
@Pseudo
@Mixin(targets = "net.nicguzzo.wands.compat.Compat", remap = false)
abstract class WandsKeyboardMixin {
    //? if >=26.3 {
    /*@Redirect(method = "isKeyDown(JI)Z", at = @At(value = "INVOKE", target = "Ljava/nio/ByteBuffer;get(I)B"), require = 0)
    private static byte playtest$scancode(java.nio.ByteBuffer keyboard, int key) {
        return PlaytestInput.heldForWands(key) ? (byte) 1 : keyboard.get(key);
    }
    *///?} else {
    @Redirect(method = "isKeyDown(JI)Z", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwGetKey(JI)I"), require = 0)
    private static int playtest$key(long window, int key) {
        return PlaytestInput.heldForWands(key) ? org.lwjgl.glfw.GLFW.GLFW_PRESS : org.lwjgl.glfw.GLFW.glfwGetKey(window, key);
    }
    //?}
}
