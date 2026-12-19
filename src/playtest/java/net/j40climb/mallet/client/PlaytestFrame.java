package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** Read native framebuffers and resource textures in the same ARGB format. */
final class PlaytestFrame {
    private PlaytestFrame() {}

    static void hideGui(Minecraft mc, boolean hidden) {
        //? if >=26.3 {
        /*if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
        *///?} else {
        mc.options.hideGui = hidden;
        //?}
    }

    static void resize(Minecraft mc, int width, int height) {
        //? if >=26.3 {
        /*mc.getWindow().setWindowed(width, height);
        *///?} else {
        // setWindowed uses a monitor switch, which the hidden-window guard blocks.
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(PlaytestInput.handle(mc), width, height);
        //?}
        //? if >=26.1 {
        mc.resizeGui();
        //?} else {
        /*mc.resizeDisplay();
        *///?}
    }

    static void capture(Minecraft mc, Consumer<NativeImage> callback) {
        //? if >=26.3 {
        /*Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), callback);
        *///?} else if >=26.1 {
        Screenshot.takeScreenshot(mc.getMainRenderTarget(), callback);
        //?} else {
        /*callback.accept(Screenshot.takeScreenshot(mc.getMainRenderTarget()));
        *///?}
    }

    static int pixel(NativeImage image, int x, int y) {
        //? if >=26.1 {
        return image.getPixel(x, y);
        //?} else {
        /*int abgr = image.getPixelRGBA(x, y);
        return (abgr & 0xff00ff00) | ((abgr & 0xff) << 16) | ((abgr >> 16) & 0xff);
        *///?}
    }
}
