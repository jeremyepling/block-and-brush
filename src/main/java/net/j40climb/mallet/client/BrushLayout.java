package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.brush.BrushSettings;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

/** Sidebar dimensions and control availability before narrow-screen scaling. */
final class BrushLayout {
    static final int EDGE = 6, WIDTH = 178, MIN_HEIGHT = 360, FOOTER = 48, PAGER = FOOTER + 20;

    static final int PATTERN_TOP = 41;
    static final int PALETTE_TOP = PATTERN_TOP + 28;
    static final int WORKING_TOP = PALETTE_TOP + 20;
    static final int ACTIONS_TOP = WORKING_TOP + 28;
    static final int LOCKS_TOP = ACTIONS_TOP + 45;
    // Keep the swatches and pattern stationary when the row actions appear.
    static final int ROW_HEIGHT = 20, ROW_INSET = (ROW_HEIGHT - BrushIcon.BUTTON) / 2;
    static final int ROW_STEP = ROW_HEIGHT + 2;
    private static final int ROW_STRIDE = BrushIcon.BUTTON + ROW_INSET;
    static final int REMOVE_LEFT = WIDTH - EDGE - ROW_STRIDE;
    static final int EDIT_LEFT = REMOVE_LEFT - ROW_STRIDE;
    static final int STAR_LEFT = EDIT_LEFT - ROW_STRIDE;
    static final int PATTERN_LEFT = STAR_LEFT - ROW_STRIDE;
    static final int STRIP_LEFT = EDGE + 4;
    static final int SLOT_STEP = 17, GRID_WIDTH = SLOT_STEP * BrushSettings.MAX_MIX;
    static final int SAVED_PATTERN_LEFT = WIDTH - EDGE - 31;
    static final int STRIP_WIDTH = SAVED_PATTERN_LEFT - STRIP_LEFT - 5;
    static final int LOCKED_STRIP_WIDTH = PATTERN_LEFT - STRIP_LEFT;

    private BrushLayout() {}

    static final int SEARCH_TOP = 70, SEARCH_HEIGHT = 16;
    static final int ATLAS_TOP = SEARCH_TOP + SEARCH_HEIGHT + 4, GRID_TOP = ATLAS_TOP + 52, TILE = 18;
    static int gridTop(int atlasRows) {
        return Math.min(GRID_TOP, ATLAS_TOP + 12 * atlasRows + 4);
    }

    static int divider(int panelHeight) { return panelHeight - FOOTER + 21; }

    /** Both search results and stacked hues use the space up to the footer line. */
    static final class GridScroll {
        private int top = GRID_TOP;
        private int height = divider(MIN_HEIGHT) - top;
        private int offset;
        private int content;

        void resize(int panelHeight, int atlasRows) {
            top = gridTop(atlasRows);
            height = divider(panelHeight) - top;
            offset = Math.min(offset, maximum());
        }

        void reset(int pixels) {
            content = pixels;
            offset = 0;
        }

        int top() { return top; }
        int y(int slot) { return top + slot / BrushColors.SIDE * TILE; }
        int height() { return height; }
        int content() { return content; }
        int offset() { return offset; }
        int maximum() { return Math.max(0, content - height); }
        void jump(int y) { offset = Math.clamp(y, 0, maximum()); }
        void scrollBy(int rows) { jump(offset + rows * TILE); }
    }

    // Keep hue IDs stable. Only populated columns advance the screen boundary.
    static final class AtlasColumns {
        private final int[] edges = new int[BrushAtlas.COLUMNS + 1];

        AtlasColumns(IntPredicate populated) {
            int count = 0;
            for (int i = 0; i < BrushAtlas.COLUMNS; i++) {
                if (populated.test(i)) count++;
                edges[i + 1] = count;
            }
            for (int i = 0; i < edges.length; i++)
                edges[i] = EDGE + (edges[i] * (WIDTH - 2 * EDGE) + count / 2) / Math.max(1, count);
        }

        int x(int slot) { return edges[slot % BrushAtlas.COLUMNS]; }

        int width(int slot) {
            int column = slot % BrushAtlas.COLUMNS;
            return edges[column + 1] - edges[column];
        }
    }

    // Center the occupied span, including the short final row of search results.
    static int colorX(int slot, IntFunction<String> blocks) {
        int first = slot - slot % BrushColors.SIDE, last = first + BrushColors.SIDE - 1;
        while (first < last && blocks.apply(first) == null) first++;
        while (last > first && blocks.apply(last) == null) last--;
        return (WIDTH - (last - first + 1) * TILE) / 2 + (slot - first) * TILE;
    }

    static int swatchStride(int count, int available) {
        return Math.min(SLOT_STEP, available / count);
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
