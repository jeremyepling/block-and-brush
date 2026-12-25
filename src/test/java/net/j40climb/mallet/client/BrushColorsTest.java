package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushColorsTest {
    private static final Pigments.Faces FACES = new Pigments.Faces() {};
    private static final String STONE = "minecraft:stone";

    @Test void atlasGroupsNearDuplicatesButSeparatesMutedAndSaturatedGreens() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) blocks.add(new BrushColors.Block("red" + i, Pigments.Tone.of(0xeb2121)));
        blocks.add(new BrushColors.Block("nearly red", Pigments.Tone.of(0xeb2221)));
        blocks.add(new BrushColors.Block("green", Pigments.Tone.of(0x14b628)));
        blocks.add(new BrushColors.Block("sage", Pigments.Tone.of(0x89ac88)));
        blocks.add(new BrushColors.Block("pine", Pigments.Tone.of(0x08581a)));
        var map = BrushAtlas.build(blocks);
        var visible = Arrays.stream(map).filter(Objects::nonNull).toList();
        assertEquals(4, visible.size());
        assertEquals(3, visible.stream().filter(b -> b.tone().a() < 0).count());
        assertTrue(blocks.containsAll(visible));
        Collections.reverse(blocks);
        assertArrayEquals(map, BrushAtlas.build(blocks));
    }

    @Test void independentHueBandsLeaveShortColumnsEmptyAndKeepNeutralsTogether() {
        var blocks = List.of(0xffffff, 0x757575, 0x161616, 0xde0000, 0x660000, 0x00ff00, 0x0000ff)
                .stream().map(rgb -> new BrushColors.Block(rgb.toString(), Pigments.Tone.of(rgb))).toList();
        var map = BrushAtlas.build(blocks);
        int red = BrushAtlas.column(Pigments.Tone.of(0xde0000));
        int green = BrushAtlas.column(Pigments.Tone.of(0x00ff00));
        assertNotEquals(red, green);
        assertEquals(blocks.get(2), map[2 * BrushAtlas.COLUMNS]);
        assertEquals(blocks.get(3), map[red]);
        assertEquals(blocks.get(4), map[BrushAtlas.COLUMNS + red]);
        assertEquals(blocks.get(5), map[green]);
        assertNull(map[BrushAtlas.COLUMNS + green]);
        assertNull(map[2 * BrushAtlas.COLUMNS + red]);
        assertEquals(BrushAtlas.column(new Pigments.Tone(0, .5, .1, -.001)),
                BrushAtlas.column(new Pigments.Tone(0, .5, .1, .001)));
    }

    @Test void mapIsStableAsTheBlockGridRecentersAndHighlightsTheClosestTile() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var snapshot = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < BrushAtlas.SIZE; i++) snapshot.add(browser.atlas(i));
        var populated = snapshot.stream().filter(Objects::nonNull).toList();
        assertTrue(populated.size() > 50);
        assertEquals(populated.size(), populated.stream().map(b -> b.tone().rgb()).distinct().count());
        for (int i = 0; i < snapshot.size(); i++) {
            var block = snapshot.get(i);
            if (block == null) continue;
            assertEquals(i % BrushAtlas.COLUMNS, BrushAtlas.column(block.tone()));
            if (i >= BrushAtlas.COLUMNS)
                assertTrue(snapshot.get(i - BrushAtlas.COLUMNS).tone().l() >= block.tone().l());
            browser.center(block.id());
            assertEquals(i, browser.highlighted());
            assertEquals(block.id(), browser.block(BrushColors.CENTER));
            assertSame(block, browser.atlas(i));
        }
        assertTrue(Arrays.stream(BrushAtlas.build(List.of())).allMatch(Objects::isNull));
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
        var tiles = new HashSet<String>();
        for (int i = 0; i < BrushAtlas.SIZE; i++) {
            if (browser.atlas(i) != null) tiles.add(browser.atlas(i).id());
        }
        assertEquals(Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool"), tiles);
        assertEquals("minecraft:black_wool", browser.shade(2));
        assertEquals("minecraft:white_wool", browser.shade(4));
        assertNull(browser.shade(5));
        var visible = new ArrayList<String>();
        for (int i = 0; i < 81; i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(3, visible.size());
        assertTrue(stock.containsAll(visible));
    }
}
