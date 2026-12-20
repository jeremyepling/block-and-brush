package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
//? if >=26.1 {
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
//?}
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushLayoutTest {
    @Test
    void hidingShapesKeepsFullBlocksAndLeavesInTheirOriginalOrder() {
        var matches = List.of("minecraft:oak_stairs", "minecraft:oak_leaves", "minecraft:oak_slab",
                "minecraft:stone_brick_wall", "minecraft:oak_fence", "minecraft:oak_planks");
        assertEquals(List.of("minecraft:oak_leaves", "minecraft:oak_planks"),
                BrushLayout.visibleBlocks(matches, false));
        assertEquals(matches, BrushLayout.visibleBlocks(matches, true));
        assertTrue(BrushLayout.visibleBlocks(List.of("minecraft:stone_slab"), false).isEmpty());
    }

    @Test
    void differentMaterialsKeepSeparateChoicesWhenTheyShareASideTexture() {
        var bark = List.of("minecraft:birch_log", "minecraft:birch_wood");
        assertEquals(bark, BrushLayout.visibleBlocks(bark, false));
    }

    @Test
    void sidebarOpensOnTheControlsForTheCurrentBrushMode() {
        for (var mode : BrushSettings.MODES)
            assertEquals(mode.equals("depth") ? "depth" : "paint", BrushLayout.initialTab(mode));
    }

    @Test
    void sidebarAcceptsOnlyMinecraftLeftClickOutsideComparison() {
        assertTrue(sidebarClick(InputConstants.MOUSE_BUTTON_LEFT, false));
        assertFalse(sidebarClick(InputConstants.MOUSE_BUTTON_RIGHT, false));
        assertFalse(sidebarClick(InputConstants.MOUSE_BUTTON_MIDDLE, false));
        assertFalse(sidebarClick(InputConstants.MOUSE_BUTTON_LEFT, true));
    }

    private static boolean sidebarClick(int button, boolean comparing) {
        //? if >=26.1 {
        var event = new MouseButtonEvent(20, 59, new MouseButtonInfo(button, 0));
        return BrushLayout.acceptsClick(event.button(), comparing);
        //?} else {
        /*return BrushLayout.acceptsClick(button, comparing);
        *///?}
    }

    @Test
    void graySwatchesTrackPerceivedLightnessWithoutTint() {
        assertEquals(0xff000000, BrushLayout.gray(0));
        assertEquals(0xff636363, BrushLayout.gray(.5));
        assertEquals(0xffffffff, BrushLayout.gray(1));
    }

    @Test
    void largestPaintMixAndAddButtonFitOneRow() {
        for (int size = 1; size <= BrushSettings.MAX_MIX; size++) {
            int count = Math.min(size + 1, BrushSettings.MAX_MIX);
            int stride = BrushLayout.paintStride(count);
            assertTrue(stride >= 18);
            assertTrue(count * stride <= BrushLayout.WIDTH - 12);
        }
    }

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
    void pickerAndMaterialsFitAbovePaginationAtEveryRowBoundary() {
        for (int height = 240; height <= 600; height++) {
            int pager = height - BrushLayout.PAGER;
            int footer = height - BrushLayout.FOOTER;
            assertTrue(footer >= 166); // Longest Paint view includes weather reach and the shape filter.
            assertTrue(pager + 16 <= footer);
            int shades = BrushLayout.pickerRows(height);
            assertTrue(shades >= 2 && BrushLayout.PICKER_TOP + shades * 23 <= pager);
            int all = BrushLayout.pickerRows(height, BrushLayout.ALL_TOP);
            assertTrue(all >= 1 && BrushLayout.ALL_TOP + all * 23 <= pager);
            int materials = BrushLayout.costRows(height, 0, true);
            assertTrue(materials >= 1 && 80 + materials * 18 <= pager);
            for (int end : new int[] {113, 131, 135, 148, 165, 166}) {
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
        draft.depth = 35;
        draft.mask = 7;
        assertTrue(BrushLayout.canShuffle(draft));
        draft.mode = "depth";
        draft.mask = 0;
        assertFalse(BrushLayout.canShuffle(draft));
    }
}
