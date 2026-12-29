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

    // The occupied stone is the first block in the second row. All four sides must be marked.
    static boolean obstacle(NativeImage image) {
        if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
        int rows = 0, columns = 0;
        for (int d = -20; d < 20; d++) {
            if (redStroke(image, 504, 258 + d, 1, 0) && redStroke(image, 559, 258 + d, 1, 0)) rows++;
            if (redStroke(image, 531 + d, 231, 0, 1) && redStroke(image, 531 + d, 285, 0, 1)) columns++;
        }
        return rows >= 30 && columns >= 30;
    }

    // Each removed block projects to 48 pixels. Sample all four arms away from the
    // intersection and perimeter, so a red border or red wool cannot substitute for an X.
    static boolean removals(NativeImage image) {
        if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
        for (int x = 544; x <= 736; x += 48) {
            for (int sign = -1; sign <= 1; sign += 2) {
                int pairs = 0;
                for (int d = 7; d <= 18; d++) {
                    int y = 222 + sign * d;
                    if (redStroke(image, x - d, y, 1, 0) && redStroke(image, x + d, y, 1, 0)) pairs++;
                }
                if (pairs < 8) return false;
            }
        }
        return true;
    }

    // Complementary grades the warning red to about #c84040. Require a local red
    // peak above both flanks along the sampling axis, including over red wool.
    private static boolean redStroke(NativeImage image, int x, int y, int dx, int dy) {
        int before = redness(PlaytestFrame.pixel(image, x - 5 * dx, y - 5 * dy));
        int after = redness(PlaytestFrame.pixel(image, x + 5 * dx, y + 5 * dy));
        for (int i = -2; i <= 2; i++) {
            int pixel = PlaytestFrame.pixel(image, x + i * dx, y + i * dy);
            int red = redness(pixel);
            if ((pixel >> 16 & 255) >= 165 && red >= 90 && red - Math.max(before, after) >= 20) return true;
        }
        return false;
    }

    private static int redness(int pixel) {
        return (pixel >> 16 & 255) - Math.max(pixel >> 8 & 255, pixel & 255);
    }

    private static int brightness(int pixel) {
        return ((pixel >> 16 & 255) + 2 * (pixel >> 8 & 255) + (pixel & 255)) / 4;
    }
}
