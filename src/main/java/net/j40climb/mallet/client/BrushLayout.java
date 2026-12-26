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

    static final int SEARCH_TOP = 70, SEARCH_HEIGHT = 16;
    static final int ATLAS_TOP = SEARCH_TOP + SEARCH_HEIGHT + 4, GRID_TOP = ATLAS_TOP + 52, TILE = 18;
    static final int GRID_BOTTOM = GRID_TOP + BrushColors.SIDE * TILE;

    static int colorX(int slot) {
        return WIDTH / 2 + (slot % BrushColors.SIDE - BrushColors.SIDE / 2) * TILE - TILE / 2;
    }

    static int colorY(int slot) {
        return GRID_TOP + slot / BrushColors.SIDE * TILE;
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
