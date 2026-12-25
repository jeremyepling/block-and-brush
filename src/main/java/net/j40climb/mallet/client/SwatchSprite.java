package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.NativeImage;

/** Attached to sprite contents so a reload replaces the image and its measurements together. */
public interface SwatchSprite {
    NativeImage workshop$originalImage();
    SwatchSample workshop$metadata();
    SwatchSample workshop$measure();

    default int workshop$pixel(int x, int y) {
        //? if >=26.1 {
        return workshop$originalImage().getPixel(x, y);
        //?} else {
        /*int abgr = workshop$originalImage().getPixelRGBA(x, y);
        return (abgr & 0xff00ff00) | (abgr & 255) << 16 | (abgr >>> 16 & 255);
        *///?}
    }
}
