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

    private static List<BrushColors.Block> copies(String name, int rgb, int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(i -> new BrushColors.Block(name + i, Pigments.Tone.of(rgb))).toList();
    }

    @Test void smallGroupsNeverJoinUnrelatedHuesToMeetAQuota() {
        var blocks = new ArrayList<BrushColors.Block>();
        blocks.addAll(copies("light", 0xeeeeee, 9));
        blocks.addAll(copies("dark", 0x111111, 9));
        blocks.addAll(copies("lightGray", 0xdadada, 3));
        blocks.addAll(copies("navy", 0x102059, 1));
        var atlas = new BrushAtlas(blocks);
        assertEquals(atlas.group("light0"), atlas.group("lightGray0"));
        assertNotEquals(atlas.group("dark0"), atlas.group("navy0"));
        assertEquals(12, atlas.members(atlas.group("light0")).size());
        assertEquals(9, atlas.members(atlas.group("dark0")).size());
        Collections.reverse(blocks);
        assertArrayEquals(tiles(atlas), tiles(new BrushAtlas(blocks)));
    }

    @Test void twoSparseGroupsCanCombineBeforeJoiningDistantColors() {
        var blocks = new ArrayList<>(copies("red", 0xff0000, 9));
        blocks.addAll(copies("gray", 0x858585, 5));
        blocks.addAll(copies("lightGray", 0x909090, 4));
        var atlas = new BrushAtlas(blocks);
        assertEquals(atlas.group("gray0"), atlas.group("lightGray0"));
        assertNotEquals(atlas.group("red0"), atlas.group("lightGray0"));
    }

    @Test void rotatedFacesDoNotCountAsAdditionalBlocksEvenWhenTheNearestGroupIsFull() {
        for (int count : List.of(9, BrushColors.CAPACITY)) {
            var blocks = new ArrayList<>(copies("stone", 0x777777, count));
            blocks.addAll(copies("gray", 0xababab, 8));
            blocks.add(new BrushColors.Block("gray0[axis=x]", Pigments.Tone.of(0xababab)));
            var atlas = new BrushAtlas(blocks);
            for (var block : blocks) {
                var group = atlas.members(atlas.group(block.id()));
                assertTrue(group.contains(block));
                assertTrue(group.size() <= BrushColors.CAPACITY);
                assertTrue(group.stream().map(b -> Pigments.swatch(b.id())).distinct().count() >= 8);
            }
        }
    }

    @Test void overflowNeverCreatesASparseLastPageOrLosesChoices() {
        for (int extra = 1; extra <= 8; extra++) {
            var blocks = copies("stone", 0x888888, BrushColors.CAPACITY + extra);
            var atlas = new BrushAtlas(blocks);
            assertEquals(2, atlas.rows());
            for (var block : blocks) {
                var group = atlas.members(atlas.group(block.id()));
                assertTrue(group.contains(block));
                assertTrue(group.size() >= 9 && group.size() <= BrushColors.CAPACITY);
            }
        }
    }

    @Test void atlasGroupsNearDuplicatesButSeparatesMutedAndSaturatedGreens() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) blocks.add(new BrushColors.Block("red" + i, Pigments.Tone.of(0xeb2121)));
        blocks.add(new BrushColors.Block("nearly red", Pigments.Tone.of(0xeb2221)));
        blocks.addAll(copies("green", 0x14b628, 9));
        blocks.addAll(copies("sage", 0x89ac88, 9));
        blocks.addAll(copies("pine", 0x08581a, 9));
        var map = tiles(new BrushAtlas(blocks));
        var visible = Arrays.stream(map).filter(Objects::nonNull).toList();
        assertEquals(4, visible.size());
        assertEquals(3, visible.stream().filter(b -> b.tone().a() < 0).count());
        assertTrue(blocks.containsAll(visible));
        Collections.reverse(blocks);
        assertArrayEquals(map, tiles(new BrushAtlas(blocks)));
    }

    @Test void hueBoundariesCannotSeparateCloseCopperOrPullLimeAndOrangeIntoBamboo() {
        var blocks = new ArrayList<BrushColors.Block>();
        int[] rgb = {0xc26d52, 0xbb674c, 0xc16d53, 0xc4af52, 0x71ba1a, 0xf17716, 0x39ce63, 0x70c05d};
        for (int i = 0; i < rgb.length; i++) blocks.add(new BrushColors.Block("face"+i, Pigments.Tone.of(rgb[i])));
        var atlas = new BrushAtlas(blocks);
        assertEquals(atlas.group("face0"), atlas.group("face1"));
        assertEquals(atlas.group("face0"), atlas.group("face2"));
        for (int i = 4; i < rgb.length; i++) assertNotEquals(atlas.group("face3"), atlas.group("face"+i));
    }

    @Test void independentHueBandsLeaveShortColumnsEmptyAndKeepNeutralsTogether() {
        var blocks = List.of(0xffffff, 0x757575, 0x161616, 0xde0000, 0x660000, 0x00ff00, 0x0000ff)
                .stream().flatMap(rgb -> copies(rgb.toString(), rgb, 9).stream()).toList();
        var map = tiles(new BrushAtlas(blocks));
        int red = BrushAtlas.column(Pigments.Tone.of(0xde0000));
        int green = BrushAtlas.column(Pigments.Tone.of(0x00ff00));
        assertNotEquals(red, green);
        assertEquals(blocks.get(18), map[2 * BrushAtlas.COLUMNS]);
        assertEquals(blocks.get(27), map[red]);
        assertEquals(blocks.get(36), map[BrushAtlas.COLUMNS + red]);
        assertEquals(blocks.get(45), map[green]);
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
        // The number of tiles depends on the catalog. Each must offer six
        // other tiles for the Nearby row.
        assertTrue(populated.size() >= 7);
        var items = Pigments.suggestions(STONE, Set.of(), Pigments.shape(STONE), true, Pigments.Group.ALL, FACES);
        var groups = new HashMap<Integer, Set<String>>();
        for (var id : items) groups.computeIfAbsent(browser.group(id), k -> new HashSet<>()).add(Pigments.swatch(id));
        assertEquals(populated.size(), groups.size());
        assertFalse(groups.containsKey(-1));
        groups.values().forEach(ids -> assertFalse(ids.isEmpty()));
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

    @Test void neutralBandsStaySeparateAndTightlyClusteredHuesStayTogether() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) {
            blocks.add(new BrushColors.Block("neutral" + i, new Pigments.Tone(i, .16 + .017 * i, .018, -.012)));
            blocks.add(new BrushColors.Block("brown" + i, new Pigments.Tone(50 + i, .35 + .004 * i, .05, .07)));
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
            for (int slot = 0; slot < 87; slot++) {
                String id = browser.block(slot);
                if (id == null) continue;
                if (browser.nearby(slot)) {
                    assertTrue(slot >= 81);
                    int group = browser.group(id);
                    assertNotEquals(i, group);
                    assertTrue(neighbors.add(group));
                    assertEquals(id, browser.atlas(group).id());
                } else {
                    assertTrue(matches.add(id));
                    assertTrue(seen.add(id), id);
                    assertEquals(i, browser.group(id));
                }
            }
            assertFalse(matches.isEmpty());
            assertTrue(matches.size() <= BrushColors.CAPACITY);
            assertEquals(6, neighbors.size());
            for (String id : matches) {
                browser.center(id);
                assertEquals(i, browser.highlighted());
                assertEquals(id, browser.block(40));
                var recentered = new HashSet<String>();
                for (int slot = 0; slot < 87; slot++)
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
            for (int slot = 0; slot < 87; slot++)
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
        for (int i = 0; i < 87; i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(3, visible.size());
        assertEquals(2, java.util.stream.IntStream.range(81, 87).filter(browser::nearby).count());
        assertEquals(Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool"), Set.copyOf(visible));
        assertTrue(stock.containsAll(visible));
    }

    @Test void extraColorsKeepTheOriginalGroupsAndNeverCrowdOutPrimaryFaces() {
        var blocks = new ArrayList<>(copies("red", 0x9a2323, 9));
        blocks.addAll(copies("gold", 0xfadf5b, 9));
        blocks.addAll(copies("stone", 0x888888, 9));
        var plain = new BrushAtlas(blocks);
        var extras = new BrushAtlas(blocks, id -> id.equals("stone0")
                ? List.of(Pigments.Tone.of(0x9a2323), Pigments.Tone.of(0xfadf5b)) : List.of());
        assertArrayEquals(tiles(plain), tiles(extras));
        for (var block : blocks) assertEquals(plain.group(block.id()), extras.group(block.id()));
        for (String id : List.of("red0", "gold0", "stone0")) {
            int group = extras.group(id);
            assertEquals(1, extras.members(group).stream().filter(b -> b.id().equals("stone0")).count());
            assertTrue(Collections.disjoint(extras.nearby(group, Pigments.Tone.of(0x888888), 6), extras.members(group)));
        }
        blocks.addAll(copies("more", 0x9a2323, BrushColors.CAPACITY - 9));
        var full = new BrushAtlas(blocks, id -> List.of(Pigments.Tone.of(0x9a2323), Pigments.Tone.of(0x9a2323)));
        assertEquals(BrushColors.CAPACITY, full.members(full.group("red0")).size());
        assertFalse(full.members(full.group("red0")).stream().anyMatch(b -> b.id().equals("stone0")));
    }

    @Test void warmAndCoolColorsHaveTheSameSplitRadius() {
        for (int sign : List.of(1, -1)) {
            var items = new ArrayList<BrushColors.Block>();
            for (int i = 0; i < 18; i++) {
                var tone = new Pigments.Tone(i, i < 9 ? .40 : .54, sign * .05, sign * .07);
                items.add(new BrushColors.Block("face" + i, tone));
            }
            var atlas = new BrushAtlas(items);
            assertNotEquals(atlas.group("face0"), atlas.group("face9"));
        }
    }

    @Test void sparseGroupsCanReceiveNeighborsAfterGrowing() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 7; i++) {
            var tone = new Pigments.Tone(i < 3 ? 1 : i < 5 ? 2 : 3, i < 3 ? .50 : .53, i < 5 ? 0 : .026, 0);
            blocks.add(new BrushColors.Block("face" + i, tone));
        }
        var atlas = new BrushAtlas(blocks);
        assertEquals(7, atlas.members(atlas.group("face0")).size());
        Collections.reverse(blocks);
        assertArrayEquals(tiles(atlas), tiles(new BrushAtlas(blocks)));
    }
}
