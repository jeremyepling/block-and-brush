package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;

/** Sidebar dimensions and control availability before narrow-screen scaling. */
final class BrushLayout {
    static final int WIDTH = 178, MIN_HEIGHT = 360, FOOTER = 74, PAGER = FOOTER + 20;

    static final int PICKER_CONTROLS = 20;
    static final int PATTERN_TOP = 174, PATTERN_SETTINGS = 199, ADVANCED_SETTINGS = 64, SETTING_STEP = 20;
    static final int SWATCH_TOP = 44, SUGGESTIONS_TOP = 108, DEPTH_TOP = 244;
    static final int PICKER_TOP = 88, ALL_TOP = PICKER_TOP + 20;

    private BrushLayout() {}

    static String initialPage(String mode) {
        return mode.equals("depth") ? "depth" : "home";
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

    // Preserve familiar spacing for small mixes and keep even nine shades on a single row.
    static int paintStride(int slots) {
        return Math.min(31, (WIDTH - 12) / slots);
    }

    static List<String> visibleBlocks(List<String> matches, boolean showShapes) {
        if (showShapes) return matches;
        return matches.stream().filter(id -> switch (Pigments.shape(id)) {
            case FULL, LEAVES -> true;
            default -> false;
        }).toList();
    }

    /** Convert a neutral OKLab lightness to a display gray, independent of the world shader. */
    static int gray(double lightness) {
        return 0xff000000 | channel(lightness * lightness * lightness) * 0x010101;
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

    static boolean canShuffle(BrushDraft draft) {
        // Depth uses the same seed for position and shape, even at full coverage.
        if (draft.depth > 0 && draft.mask != 0) return true;
        if (draft.mode.equals("depth") || draft.mode.equals("paint") || draft.mode.equals("single")) return false;
        // Drips along a continuous eave move even with a single color.
        if (draft.pattern.equals("runoff")) return true;
        if (draft.mix.size() < 2) return false;
        if (draft.mode.equals("texture") && draft.pattern.equals("patches")) {
            return draft.weight != 100 && (draft.weight != 0 || draft.mix.size() > 2);
        }
        return true;
    }
}
