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
    void sidebarAcceptsOnlyMinecraftLeftClick() {
        assertTrue(sidebarClick(InputConstants.MOUSE_BUTTON_LEFT));
        assertFalse(sidebarClick(InputConstants.MOUSE_BUTTON_RIGHT));
        assertFalse(sidebarClick(InputConstants.MOUSE_BUTTON_MIDDLE));
    }

    private static boolean sidebarClick(int button) {
        //? if >=26.1 {
        var event = new MouseButtonEvent(20, 59, new MouseButtonInfo(button, 0));
        return BrushLayout.acceptsClick(event.button());
        //?} else {
        /*return BrushLayout.acceptsClick(button);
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
    void accentsStayInOneScrollableColumnAndDoNotCoverTheGridOrFooter() {
        for (int height : new int[] {360, 372, 540}) {
            var plain = BrushLayout.Matches.forPanel(height, 0);
            assertEquals(BrushLayout.WIDTH / 2, plain.x(BrushColors.CENTER, false) + plain.size() / 2);
            for (int count : new int[] {1, 9, 10, 11, 80}) {
                var grid = BrushLayout.Matches.forPanel(height, count);
                int left = grid.x(0, true);
                assertTrue(grid.x(8, false) + grid.size() <= BrushLayout.Matches.DIVIDER);
                assertTrue(BrushLayout.Matches.DIVIDER < left);
                assertTrue(left + grid.size() <= BrushLayout.WIDTH - BrushLayout.EDGE);
                assertTrue(grid.bottom() <= height - BrushLayout.FOOTER);
                for (int i = 0; i < count; i++) {
                    int offset = Math.min(i, grid.maxOffset());
                    int y = grid.y(i, i, offset);
                    assertEquals(left, grid.x(i, true));
                    assertTrue(y >= BrushLayout.Matches.ACCENT_TOP && y + grid.size() <= grid.bottom());
                }
            }
        }
    }

    @Test
    void materialsFitAbovePaginationAtEveryRowBoundary() {
        for (int height = BrushLayout.MIN_HEIGHT; height <= 600; height++) {
            int pager = height - BrushLayout.PAGER;
            int footer = height - BrushLayout.FOOTER;
            assertTrue(footer > 284);
            assertTrue(pager + 16 <= footer);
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
