package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushColorsTest {
    private static final Pigments.Faces FACES = new Pigments.Faces() {};
    private static final String STONE = "minecraft:stone";

    @Test void hslUsesTheWholeHueCircleAndPreservesGrayAndEndpoints() {
        for (int rgb : new int[]{0, 0xffffff, 0x777777, 0x917c41, 0xff00a0, 0x2443bc, 0x17bf30})
            assertEquals(rgb, BrushColors.Hsl.from(rgb).rgb());
        assertEquals(0xff0000, new BrushColors.Hsl(1, 1, .5).rgb());
        assertEquals(0x00ff00, new BrushColors.Hsl(1./3, 1, .5).rgb());
        assertEquals(0x808080, new BrushColors.Hsl(.5, 0, .5).rgb());
    }

    @Test void centerIsTheExactBlockAndTheNearestEightAreAdjacent() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        for (String base : List.of(STONE, "minecraft:pink_wool", "minecraft:cyan_concrete")) {
            browser.center(base);
            assertEquals(base, browser.block(40));
            assertEquals(base, browser.shade(3));
            var ids = new HashSet<String>();
            double farthestInner = 0, nearestOuter = Double.POSITIVE_INFINITY;
            for (int i = 0; i < 81; i++) {
                String id = browser.block(i);
                assertNotNull(id);
                assertTrue(ids.add(id));
                double d = Pigments.distance(id, base);
                if (Math.max(Math.abs(i % 9 - 4), Math.abs(i / 9 - 4)) == 1)
                    farthestInner = Math.max(farthestInner, d);
                else if (i != 40) nearestOuter = Math.min(nearestOuter, d);
            }
            assertTrue(farthestInner <= nearestOuter + 1e-10);
            double previous = -1;
            for (int i = 0; i < 7; i++) {
                String shade = browser.shade(i);
                if (shade == null) continue;
                double light = Pigments.lightness(shade);
                assertTrue(light - previous >= .055);
                previous = light;
            }
        }
    }

    @Test void inventoryRestrictsShadesAndMatchesWithoutDuplicatingScarceBlocks() {
        var stock = Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool", "minecraft:oak_fence");
        var browser = new BrushColors(STONE, stock, false, FACES);
        assertEquals("minecraft:white_wool", browser.nearest(new BrushColors.Hsl(0, 0, 1)));
        assertEquals("minecraft:black_wool", browser.shade(2));
        assertEquals("minecraft:white_wool", browser.shade(4));
        assertNull(browser.shade(5));
        var visible = new ArrayList<String>();
        for (int i = 0; i < 81; i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(3, visible.size());
        assertTrue(stock.containsAll(visible));
    }
}
