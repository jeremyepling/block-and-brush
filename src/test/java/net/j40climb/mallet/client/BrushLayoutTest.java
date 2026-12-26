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
    void paletteRowsLeaveRoomForTheirControls() {
        for (int count = 1; count <= BrushSettings.MAX_MIX; count++) {
            int stride = BrushLayout.swatchStride(count, BrushLayout.STRIP_WIDTH);
            assertTrue(stride >= 14);
            assertTrue(BrushLayout.STRIP_LEFT + count * stride < BrushLayout.EDIT_LEFT);
            int locked = BrushLayout.swatchStride(count, BrushLayout.LOCKED_STRIP_WIDTH);
            assertTrue(locked >= 11);
            assertTrue(BrushLayout.STRIP_LEFT + count * locked < BrushLayout.PATTERN_LEFT);
        }
        assertTrue(BrushLayout.PATTERN_LEFT + BrushIcon.BUTTON < BrushLayout.EDIT_LEFT);
        assertTrue(BrushLayout.EDIT_LEFT + 2 * BrushIcon.BUTTON < BrushLayout.WIDTH - BrushLayout.EDGE);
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
            assertTrue(footer > 284);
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
        palette.toggle(2);
        assertFalse(BrushLayout.canShuffleColors(palette));
        palette.toggle(1);
        assertTrue(BrushLayout.canShuffleColors(palette));
        palette.toggle(2);
        palette.resize(-1);
        palette.toggle(1);
        assertFalse(BrushLayout.canShuffleColors(palette));
    }
}
