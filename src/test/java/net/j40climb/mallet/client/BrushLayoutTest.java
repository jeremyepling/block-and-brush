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
            assertEquals(mode.equals("depth") ? "depth" : "home", BrushLayout.initialPage(mode));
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
    void paletteRowsLeaveRoomForTheEditPencil() {
        for (int count = 1; count <= BrushSettings.MAX_MIX; count++) {
            int stride = BrushLayout.swatchStride(count);
            assertTrue(stride >= 16);
            int end = BrushLayout.EDGE + 4 + (count - 1) * stride + 16;
            assertTrue(end <= BrushLayout.WIDTH - BrushLayout.EDGE - BrushIcon.BUTTON);
        }
        assertTrue(BrushLayout.SUGGESTIONS_TOP + BrushChoices.COUNT * BrushLayout.ROW_STEP <= 233);
        assertEquals(8, BrushPattern.STRIP.size());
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
        for (int height = BrushLayout.MIN_HEIGHT; height <= 600; height++) {
            int pager = height - BrushLayout.PAGER;
            int footer = height - BrushLayout.FOOTER;
            assertTrue(footer > 284); // Save and load colors and depth overrides end here.
            assertTrue(pager + 16 <= footer);
            int shades = BrushLayout.pickerRows(height);
            assertTrue(shades >= 2 && BrushLayout.PICKER_TOP + shades * 23 <= pager - BrushLayout.PICKER_CONTROLS);
            int all = BrushLayout.pickerRows(height, BrushLayout.ALL_TOP);
            assertTrue(all >= 1 && BrushLayout.ALL_TOP + all * 23 <= pager - BrushLayout.PICKER_CONTROLS);
            int materials = BrushLayout.costRows(height, 0, true);
            assertTrue(materials >= 1 && 80 + materials * 18 <= pager);
            for (int end : new int[] {149, 150, 155, 183, 199, 247, 259, 284}) {
                int rows = BrushLayout.costRows(height, end, false);
                assertTrue(rows >= 0);
                if (rows > 0) assertTrue(footer - 14 - rows * 18 - 5 > end);
            }
        }
    }

    @Test
    void colorShuffleNeedsAFreeShadeBetweenAnchorsAndPins() {
        var palette = new BrushPalette(new BrushDraft(BrushSettings.defaults("gradient", List.of(
                "minecraft:stone", "minecraft:andesite", "minecraft:diorite"), 1)));
        assertTrue(BrushLayout.canShuffleColors(palette));
        palette.toggle(1);
        assertTrue(BrushLayout.canShuffleColors(palette));
        palette.anchor(false, "minecraft:diorite");
        assertFalse(BrushLayout.canShuffleColors(palette));
        palette.toggle(1);
        assertTrue(BrushLayout.canShuffleColors(palette));
        palette.resize(-1);
        assertFalse(BrushLayout.canShuffleColors(palette));
    }

    @Test
    void shuffleFollowsRunoffAndTheNumberOfContributingPatchColors() {
        var draft = new BrushDraft(BrushSettings.defaults("weather", List.of("minecraft:stone"), 42));
        assertFalse(BrushLayout.canShuffle(draft));
        draft.pattern = "runoff";
        assertTrue(BrushLayout.canShuffle(draft));
        draft.mode = "texture";
        draft.pattern = "patches";
        draft.mix.add("minecraft:andesite");
        assertTrue(BrushLayout.canShuffle(draft));
        draft.weight = 100;
        assertFalse(BrushLayout.canShuffle(draft));
        draft.weight = 0;
        assertFalse(BrushLayout.canShuffle(draft));
        draft.mix.add("minecraft:tuff");
        assertTrue(BrushLayout.canShuffle(draft));
    }

    @Test
    void shuffleRequiresASeedDependentTreatment() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of("minecraft:red_wool"), 1));
        assertFalse(BrushLayout.canShuffle(draft));
        draft.mode = "gradient";
        draft.pattern = "horizontal";
        assertFalse(BrushLayout.canShuffle(draft));
        draft.mix.add("minecraft:white_wool");
        assertTrue(BrushLayout.canShuffle(draft));
        draft.mode = "paint";
        assertFalse(BrushLayout.canShuffle(draft));
        draft.depth = 35;
        draft.mask = 7;
        assertTrue(BrushLayout.canShuffle(draft));
        draft.mode = "depth";
        draft.mask = 0;
        assertFalse(BrushLayout.canShuffle(draft));
    }
}
