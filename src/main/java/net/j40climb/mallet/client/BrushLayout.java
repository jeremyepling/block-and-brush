package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.brush.BrushSettings;

/** Sidebar dimensions and control availability before narrow-screen scaling. */
final class BrushLayout {
    static final int EDGE = 6, WIDTH = 178, MIN_HEIGHT = 360, FOOTER = 48, PAGER = FOOTER + 20;

    static final int PATTERN_TOP = 41;
    static final int PALETTE_TOP = PATTERN_TOP + 28;
    static final int WORKING_TOP = PALETTE_TOP + 20;
    static final int ACTIONS_TOP = WORKING_TOP + 28;
    static final int LOCKS_TOP = ACTIONS_TOP + 45, ROW_STEP = 22;
    static final int EDIT_LEFT = WIDTH - EDGE - 2 * BrushIcon.BUTTON - 3;
    static final int PATTERN_LEFT = EDIT_LEFT - BrushIcon.BUTTON - 3;
    static final int STRIP_LEFT = EDGE + 4;
    static final int STRIP_WIDTH = EDIT_LEFT - STRIP_LEFT - 1;
    static final int LOCKED_STRIP_WIDTH = PATTERN_LEFT - STRIP_LEFT - 1;

    private BrushLayout() {}

    /** The hue map ends at 149. Use the full width when the group has no accents. */
    record Matches(int bottom, int count) {
        static final int TOP = 153, ACCENT_TOP = TOP + 14;
        static final int DIVIDER = WIDTH - EDGE - 39;
        static final int ACCENT_CENTER = WIDTH - EDGE - 19;

        static Matches forPanel(int height, int count) {
            return new Matches(Math.min(TOP + 162, height - FOOTER - 4), count);
        }

        private int width() { return count == 0 ? WIDTH - 2 * EDGE : DIVIDER - EDGE - 1; }
        int size() { return Math.min(width(), bottom - TOP) / BrushColors.SIDE; }
        int capacity() { return (bottom - ACCENT_TOP) / size(); }
        int maxOffset() { return Math.max(0, count - capacity()); }

        int x(int slot, boolean accent) {
            if (accent) return ACCENT_CENTER - size() / 2;
            return EDGE + width() / 2 + (slot % BrushColors.SIDE - BrushColors.SIDE / 2) * size() - size() / 2;
        }

        int y(int slot, int accentIndex, int offset) {
            if (accentIndex >= 0) return ACCENT_TOP + (accentIndex - offset) * size();
            return TOP + (bottom - TOP - BrushColors.SIDE * size()) / 2 + slot / BrushColors.SIDE * size();
        }
    }

    static int swatchStride(int count, int available) {
        return Math.min(17, available / count);
    }

    static boolean acceptsClick(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT;
    }

    static float scale(int width, int height) {
        return Math.min(1f, Math.min((width / 2f - 8) / WIDTH, height / (float) MIN_HEIGHT));
    }

    static int channel(double linear) {
        double srgb = linear <= .0031308 ? linear * 12.92 : 1.055 * Math.pow(linear, 1 / 2.4) - .055;
        return (int) Math.round(srgb * 255);
    }

    static int costRows(int height, int contentEnd, boolean paged) {
        // The full list starts below Back and ends above the pager. Inline rows
        // grow up from the footer, leaving a rule and heading below the controls.
        return paged ? (height - PAGER - 80) / 18 : Math.max(0, (height - FOOTER - contentEnd - 23) / 18);
    }

    static boolean canShuffleColors(BrushPalette palette) {
        // The base occupies slot zero. The remaining slots can each be pinned.
        for (int i = 1; i < palette.steps; i++) if (!palette.locked.containsKey(i)) return true;
        return false;
    }
}
