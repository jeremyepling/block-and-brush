package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.Pigments;

/** Sidebar dimensions and control availability before narrow-screen scaling. */
final class BrushLayout {
    static final int EDGE = 6, WIDTH = 178, MIN_HEIGHT = 360, FOOTER = 74, PAGER = FOOTER + 20;

    static final int PICKER_CONTROLS = 20;
    static final int PATTERN_TOP = 41;
    static final int LOCKS_TOP = 214, ROW_STEP = 22;
    static final int EDIT_LEFT = WIDTH - EDGE - 2 * BrushIcon.BUTTON - 3;
    static final int PATTERN_LEFT = EDIT_LEFT - BrushIcon.BUTTON - 3;
    static final int STRIP_LEFT = EDGE + 4;
    static final int STRIP_WIDTH = EDIT_LEFT - STRIP_LEFT - 1;
    static final int LOCKED_STRIP_WIDTH = PATTERN_LEFT - STRIP_LEFT - 1;
    static final int PICKER_TOP = 88, ALL_TOP = PICKER_TOP + 20;

    private BrushLayout() {}

    static int swatchStride(int count, int available) {
        return Math.min(17, available / count);
    }

    static boolean acceptsClick(int button, boolean comparing) {
        return !comparing && button == InputConstants.MOUSE_BUTTON_LEFT;
    }

    static float scale(int width, int height) {
        return Math.min(1f, Math.min((width / 2f - 8) / WIDTH, height / (float) MIN_HEIGHT));
    }

    static int pickerRows(int height) {
        return pickerRows(height, PICKER_TOP);
    }

    static int pickerRows(int height, int top) {
        return (height - PAGER - PICKER_CONTROLS - top) / 23;
    }

    static List<String> visibleBlocks(List<String> matches, boolean showShapes) {
        if (showShapes) return matches;
        return matches.stream().filter(id -> Pigments.paletteShape(id) == BrushSettings.Shape.FULL).toList();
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
        // The start and optional end are fixed even when their slots have no pin.
        int limit = palette.end == null || palette.scheme != PaletteBuilder.Scheme.GRADIENT
                ? palette.steps : palette.steps - 1;
        for (int i = 1; i < limit; i++) if (!palette.locked.containsKey(i)) return true;
        return false;
    }
}
