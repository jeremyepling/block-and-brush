package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushLayoutTest {
    @Test
    void narrowWindowsLeaveTheCrosshairClearAndFitTheFullPanel() {
        for (int width : new int[] {320, 371, 372, 640, 960}) {
            for (int height : new int[] {200, 240, 270, 360, 540}) {
                float scale = BrushLayout.scale(width, height);
                assertTrue(scale * BrushLayout.WIDTH <= width / 2f - 8 + .001);
                assertTrue(scale * BrushLayout.MIN_HEIGHT <= height + .001);
                assertTrue(scale <= 1);
            }
        }
    }

    @Test
    void pickerAndSuppliesFitAbovePaginationAtEveryRowBoundary() {
        for (int height = 240; height <= 600; height++) {
            int pager = height - BrushLayout.PAGER;
            int footer = height - BrushLayout.FOOTER;
            assertTrue(footer >= 166); // Longest Paint view includes weather reach and tone controls.
            assertTrue(pager + 16 <= footer);
            int shades = BrushLayout.pickerRows(height);
            assertTrue(shades >= 1 && 76 + shades * 23 <= pager);
            int supplies = BrushLayout.costRows(height, 0, true);
            assertTrue(supplies >= 1 && 80 + supplies * 18 <= pager);
            for (int end : new int[] {113, 131, 132, 135, 148, 165, 166}) {
                int rows = BrushLayout.costRows(height, end, false);
                assertTrue(rows >= 0);
                if (rows > 0) assertTrue(footer - 14 - rows * 18 - 5 > end);
            }
        }
    }

    @Test
    void shuffleRequiresASeedDependentTreatment() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of("minecraft:red_wool"), 1));
        assertFalse(BrushLayout.canShuffle(draft));
        draft.intensity = 95;
        assertTrue(BrushLayout.canShuffle(draft));
        draft.intensity = 100;
        draft.mode = "gradient";
        draft.pattern = "horizontal";
        assertFalse(BrushLayout.canShuffle(draft));
        draft.mix.add("minecraft:white_wool");
        assertTrue(BrushLayout.canShuffle(draft));
        draft.intensity = 0;
        assertFalse(BrushLayout.canShuffle(draft));
        draft.preset(35, 7);
        assertTrue(BrushLayout.canShuffle(draft));
        draft.mode = "depth";
        draft.mask = 0;
        assertFalse(BrushLayout.canShuffle(draft));
    }
}
