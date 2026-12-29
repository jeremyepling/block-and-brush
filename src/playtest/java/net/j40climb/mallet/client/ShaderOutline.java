package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.NativeImage;

/** Framebuffer checks for the fixed-camera Studio scenes. Iris grades both sky and preview. */
enum ShaderOutline {
    BRUSH, MALLET;

    // Projected x positions come from the wall corners at the fixture's 70-degree field of view.
    // Require the core and both dark flanks, so a sky/wool boundary alone cannot count as a stroke.
    boolean wall(NativeImage image, int left, int right, int top, int height, int maxWidth, int requiredRows) {
        if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
        int rows = 0;
        for (int y = top; y < top + height; y++) {
            if (stroke(image, left, y, maxWidth) && stroke(image, right, y, maxWidth)) rows++;
        }
        return rows >= requiredRows;
    }

    private boolean stroke(NativeImage image, int center, int y, int maxWidth) {
        // Depth and rounding can move the front of a close edge by a pixel. At 30 blocks
        // the front and rear strokes overlap, so the original distant limit is seven pixels.
        for (int start = center - maxWidth / 2 - 2; start <= center + 2; start++) {
            int before = PlaytestFrame.pixel(image, start - 1, y);
            int darkest = 255;
            for (int width = 1; width <= maxWidth; width++) {
                int pixel = PlaytestFrame.pixel(image, start + width - 1, y);
                int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
                boolean core = this == BRUSH ? Math.min(r, b) - g >= 30
                        : Math.min(r, Math.min(g, b)) >= 120 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) <= 70;
                if (!core) break;
                darkest = Math.min(darkest, brightness(pixel));
                if (width < 2 || Math.abs(2 * (start - center) + width - 1) > 4) continue;
                int after = PlaytestFrame.pixel(image, start + width, y);
                if (darkest - Math.max(brightness(before), brightness(after)) >= 20) return true;
            }
        }
        return false;
    }

    private static int brightness(int pixel) {
        return ((pixel >> 16 & 255) + 2 * (pixel >> 8 & 255) + (pixel & 255)) / 4;
    }
}
