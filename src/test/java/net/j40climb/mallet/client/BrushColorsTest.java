package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushColorsTest {
    private static final Pigments.Faces FACES = new Pigments.Faces() {};
    private static final String STONE = "minecraft:stone";

    private static BrushColors.Block[] tiles(BrushAtlas atlas) {
        var result = new BrushColors.Block[atlas.rows() * BrushAtlas.COLUMNS];
        Arrays.setAll(result, atlas::tile);
        return result;
    }

    @Test void atlasGroupsNearDuplicatesButSeparatesMutedAndSaturatedGreens() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) blocks.add(new BrushColors.Block("red" + i, Pigments.Tone.of(0xeb2121)));
        blocks.add(new BrushColors.Block("nearly red", Pigments.Tone.of(0xeb2221)));
        blocks.add(new BrushColors.Block("green", Pigments.Tone.of(0x14b628)));
        blocks.add(new BrushColors.Block("sage", Pigments.Tone.of(0x89ac88)));
        blocks.add(new BrushColors.Block("pine", Pigments.Tone.of(0x08581a)));
        var map = tiles(new BrushAtlas(blocks));
        var visible = Arrays.stream(map).filter(Objects::nonNull).toList();
        assertEquals(4, visible.size());
        assertEquals(3, visible.stream().filter(b -> b.tone().a() < 0).count());
        assertTrue(blocks.containsAll(visible));
        Collections.reverse(blocks);
        assertArrayEquals(map, tiles(new BrushAtlas(blocks)));
    }

    @Test void independentHueBandsLeaveShortColumnsEmptyAndKeepNeutralsTogether() {
        var blocks = List.of(0xffffff, 0x757575, 0x161616, 0xde0000, 0x660000, 0x00ff00, 0x0000ff)
                .stream().map(rgb -> new BrushColors.Block(rgb.toString(), Pigments.Tone.of(rgb))).toList();
        var map = tiles(new BrushAtlas(blocks));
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
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) snapshot.add(browser.atlas(i));
        var populated = snapshot.stream().filter(Objects::nonNull).toList();
        assertTrue(populated.size() > 15);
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
        assertEquals(0, new BrushAtlas(List.of()).rows());
    }

    @Test void neutralAndBrownFamiliesStayBroadWithoutMixingBlackAndWhite() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) {
            blocks.add(new BrushColors.Block("neutral" + i, new Pigments.Tone(i, .15 + .017 * i, .02, -.016)));
            blocks.add(new BrushColors.Block("brown" + i, new Pigments.Tone(50 + i, .35 + .005 * i, .05, .07)));
        }
        var atlas = new BrushAtlas(blocks);
        assertEquals(5, atlas.rows());
        assertEquals(50, atlas.members(atlas.group("brown0")).size());
        assertNotEquals(atlas.group("neutral0"), atlas.group("neutral49"));
        assertEquals(5, blocks.stream().filter(b -> b.id().startsWith("neutral"))
                .map(b -> atlas.group(b.id())).distinct().count());
    }

    @Test void tallBandsAndIdenticalTexturesKeepEveryFaceAccessible() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 160; i++) blocks.add(new BrushColors.Block("red" + i, Pigments.Tone.of(0xeb2121)));
        for (int i = 0; i < 75 * 13; i++) blocks.add(
                new BrushColors.Block("gray" + i, Pigments.Tone.of(0x888888)));
        var atlas = new BrushAtlas(blocks);
        assertEquals(13, atlas.rows());
        for (var block : blocks) {
            int index = atlas.group(block.id());
            assertTrue(atlas.members(index).contains(block));
            assertTrue(atlas.members(index).size() <= BrushColors.CAPACITY);
        }
    }

    @Test void eachFaceIsInOneCompleteGroupAndOnlyOtherGroupsAppearAtTheEdge() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var all = Pigments.suggestions(STONE, Set.of(), Pigments.shape(STONE), true, Pigments.Group.ALL, FACES);
        var seen = new HashSet<String>();
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) {
            var tile = browser.atlas(i);
            if (tile == null) continue;
            browser.center(tile.id());
            var neighbors = new HashSet<Integer>();
            var matches = new HashSet<String>();
            for (int slot = 0; slot < 81; slot++) {
                String id = browser.block(slot);
                if (id == null) continue;
                if (browser.nearby(slot)) {
                    assertTrue(slot < 9 || slot >= 72);
                    int group = browser.group(id);
                    assertNotEquals(i, group);
                    assertTrue(neighbors.add(group));
                    assertEquals(id, browser.atlas(group).id());
                } else {
                    assertTrue(matches.add(id));
                    assertTrue(seen.add(id), id);
                    assertEquals(i, browser.group(id));
                    int column = BrushAtlas.column(FACES.tone(id));
                    assertEquals(i % 16, column);
                    double radius = column == 0 ? .35 : column == 2 || column == 3 ? .155 : .125;
                    assertTrue(tile.distance(FACES.tone(id)) <= radius * radius);
                }
            }
            assertEquals(6, neighbors.size());
            for (String id : matches) {
                browser.center(id);
                assertEquals(i, browser.highlighted());
                assertEquals(id, browser.block(40));
                var recentered = new HashSet<String>();
                for (int slot = 0; slot < 81; slot++)
                    if (browser.block(slot) != null && !browser.nearby(slot)) recentered.add(browser.block(slot));
                assertEquals(matches, recentered);
            }
        }
        assertEquals(Set.copyOf(all), seen);
    }

    @Test void nearbySlotsChooseTheSixClosestOtherGroupsInOklab() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        for (String base : List.of(STONE, "minecraft:pink_wool", "minecraft:cyan_concrete")) {
            browser.center(base);
            assertEquals(base, browser.block(40));
            assertEquals(base, browser.shade(3));
            var distances = new ArrayList<Double>();
            var displayed = new ArrayList<Double>();
            for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) {
                var tile = browser.atlas(i);
                if (tile != null && i != browser.highlighted()) distances.add(tile.distance(FACES.tone(base)));
            }
            for (int slot = 0; slot < 81; slot++)
                if (browser.nearby(slot)) displayed.add(browser.atlas(browser.group(browser.block(slot))).distance(FACES.tone(base)));
            assertEquals(distances.stream().sorted().limit(6).toList(), displayed.stream().sorted().toList());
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

    @Test void aSavedRotationCanReplaceAnAliasWithoutLosingItsGroup() {
        String pillar = "minecraft:quartz_pillar", rotated = pillar + "[axis=x]";
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, net.j40climb.mallet.brush.BrushSettings.Shape filter) {
                return List.of(STONE, pillar);
            }
            @Override public List<String> variants(String item, String sample) {
                return List.of(item.equals(pillar) && rotated.equals(sample) ? rotated : item);
            }
        };
        var browser = new BrushColors(STONE, Set.of(), true, faces);
        assertTrue(browser.canCenter(pillar));
        assertFalse(browser.canCenter(rotated));
        var restored = new BrushColors(rotated, Set.of(), true, faces);
        assertTrue(restored.canCenter(rotated));
        assertTrue(restored.highlighted() >= 0);
        assertEquals(rotated, restored.block(BrushColors.CENTER));
        assertFalse(restored.canCenter(pillar));
        var restricted = new BrushColors(rotated, Set.of(STONE), false, faces);
        assertTrue(restricted.canCenter(rotated), "Do not rebuild on every frame for an out-of-stock base");
    }

    @Test void inventoryRestrictsShadesAndMatchesWithoutDuplicatingScarceBlocks() {
        var stock = Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool", "minecraft:oak_fence");
        var browser = new BrushColors(STONE, stock, false, FACES);
        var tiles = new HashSet<String>();
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) {
            if (browser.atlas(i) != null) tiles.add(browser.atlas(i).id());
        }
        assertEquals(Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool"), tiles);
        assertEquals("minecraft:black_wool", browser.shade(2));
        assertEquals("minecraft:white_wool", browser.shade(4));
        assertNull(browser.shade(5));
        var visible = new ArrayList<String>();
        for (int i = 0; i < 81; i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(3, visible.size());
        assertEquals(2, java.util.stream.IntStream.range(0, 81).filter(browser::nearby).count());
        assertNull(browser.block(39));
        assertTrue(stock.containsAll(visible));
    }
}
