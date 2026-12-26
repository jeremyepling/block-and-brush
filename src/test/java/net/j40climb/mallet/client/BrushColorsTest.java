package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.BrushColor;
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

    @Test void mapIsStableAsEachGroupIsSelected() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var snapshot = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) snapshot.add(browser.atlas(i));
        var populated = snapshot.stream().filter(Objects::nonNull).toList();
        assertFalse(populated.isEmpty());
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
            browser.select(block.id());
            assertEquals(i, browser.highlighted());
            assertEquals(block.id(), browser.block(browser.selectedSlot()));
            assertSame(block, browser.atlas(i));
        }
        assertEquals(0, new BrushAtlas(List.of()).rows());
    }

    @Test void nearbyNeutralBandsJoinWithoutCombiningTheDarkestAndLightest() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) {
            blocks.add(new BrushColors.Block("neutral" + i, new Pigments.Tone(i, .16 + .017 * i, .018, -.012)));
            blocks.add(new BrushColors.Block("brown" + i, new Pigments.Tone(50 + i, .35 + .004 * i, .05, .07)));
        }
        var atlas = new BrushAtlas(blocks);
        assertEquals(4, atlas.rows());
        assertEquals(50, atlas.members(atlas.group("brown0")).size());
        assertNotEquals(atlas.group("neutral0"), atlas.group("neutral49"));
        assertEquals(4, blocks.stream().filter(b -> b.id().startsWith("neutral"))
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

    @Test void selectingAnyFaceKeepsEverySlotInTheActiveGroupFixed() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var all = Pigments.suggestions(STONE, Set.of(), Pigments.shape(STONE), true, Pigments.Group.ALL, FACES);
        var seen = new HashSet<String>();
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) {
            var tile = browser.atlas(i);
            if (tile == null) continue;
            browser.select(tile.id());
            var matches = new HashSet<String>();
            for (int slot = 0; slot < BrushColors.CAPACITY; slot++) {
                String id = browser.block(slot);
                if (id == null) continue;
                assertTrue(matches.add(id));
                assertTrue(seen.add(id), id);
                assertEquals(i, browser.group(id));
            }
            assertEquals(Set.copyOf(browser.members(i)), matches);
            var layout = new String[BrushColors.CAPACITY];
            Arrays.setAll(layout, browser::block);
            for (int slot = 0; slot < layout.length; slot++) {
                if (layout[slot] == null) continue;
                browser.select(layout[slot]);
                assertEquals(i, browser.highlighted());
                assertEquals(slot, browser.selectedSlot());
                for (int j = 0; j < layout.length; j++) assertEquals(layout[j], browser.block(j));
            }
        }
        assertEquals(Set.copyOf(all), seen);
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
        assertTrue(browser.canSelect(pillar));
        assertFalse(browser.canSelect(rotated));
        var restored = new BrushColors(rotated, Set.of(), true, faces);
        assertTrue(restored.canSelect(rotated));
        assertTrue(restored.highlighted() >= 0);
        assertEquals(rotated, restored.block(restored.selectedSlot()));
        assertFalse(restored.canSelect(pillar));
        var restricted = new BrushColors(rotated, Set.of(STONE), false, faces);
        assertEquals(rotated, restricted.block(restricted.selectedSlot()));
        assertTrue(restricted.canSelect(rotated), "Do not rebuild on every frame for an out-of-stock base");
    }

    @Test void inventoryRestrictsMatchesWithoutDuplicatingScarceBlocks() {
        var stock = Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool", "minecraft:oak_fence");
        var browser = new BrushColors(STONE, stock, false, FACES);
        var tiles = new HashSet<String>();
        for (int i = 0; i < browser.rows() * BrushAtlas.COLUMNS; i++) {
            if (browser.atlas(i) != null) tiles.add(browser.atlas(i).id());
        }
        assertEquals(Set.of(STONE, "minecraft:white_wool", "minecraft:black_wool"), tiles);
        browser.select(STONE);
        var visible = new ArrayList<String>();
        for (int i = 0; i < BrushColors.CAPACITY; i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(List.of(STONE), visible);
        assertTrue(stock.containsAll(visible));
    }

    @Test void accentRemainsInTheAtlasButIsNeverOfferedAsAMatch() {
        String red = "minecraft:red_wool", yellow = "minecraft:yellow_wool";
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, net.j40climb.mallet.brush.BrushSettings.Shape filter) {
                return List.of(STONE, red, yellow);
            }
            @Override public List<Pigments.Tone> components(String id) {
                return id.equals(STONE) ? List.of(tone(red), tone(yellow)) : List.of();
            }
        };
        var browser = new BrushColors(yellow, Set.of(), true, faces);
        assertEquals(browser.group(yellow), browser.group(STONE, BrushColor.ACCENT));
        assertTrue(browser.members(browser.group(yellow)).contains(STONE));
        for (int i = 0; i < BrushColors.CAPACITY; i++) assertNotEquals(STONE, browser.block(i));
        browser.select(red);
        assertTrue(java.util.stream.IntStream.range(0, BrushColors.CAPACITY).anyMatch(i -> STONE.equals(browser.block(i))));
        var redLayout = new String[BrushColors.CAPACITY];
        Arrays.setAll(redLayout, browser::block);
        browser.select(STONE, BrushColor.MAIN);
        assertEquals(browser.group(red), browser.highlighted());
        assertEquals(STONE, redLayout[browser.selectedSlot()]);
        browser.select(yellow);
        browser.select(STONE, BrushColor.MAIN);
        for (int j = 0; j < redLayout.length; j++) assertEquals(redLayout[j], browser.block(j));
        browser.select(STONE, BrushColor.ACCENT);
        assertEquals(browser.group(STONE), browser.highlighted());
        assertEquals(faces.tone(STONE), browser.tone(browser.selectedSlot()));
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

    @Test void neutralToleranceRisesSmoothlyWithLightnessAcrossEveryHue() {
        for (double l : List.of(.1, .25, .5, .8249, .825, .8251, .95)) {
            double limit = .02 + .02 * l;
            for (double angle : List.of(0., 1., 3., 5.)) {
                double x = Math.cos(angle), y = Math.sin(angle);
                double low = limit - .00001, high = limit + .00001;
                assertEquals(0, BrushAtlas.column(new Pigments.Tone(0, l, low * x, low * y)));
                assertNotEquals(0, BrushAtlas.column(new Pigments.Tone(0, l, high * x, high * y)));
            }
        }
    }

    @Test void darkBrownFacesKeepTheirTintWhileBrightMintFacesReadAsWhite() {
        for (int rgb : List.of(0xb8cdc4, 0xd7ecd5, 0xe7f5e7))
            assertEquals(0, BrushAtlas.column(Pigments.Tone.of(rgb)));
        // Measured Soul Sand, Soul Soil and Dark Oak Wood faces in the 26.3 atlas.
        for (int rgb : List.of(0x544035, 0x4e3b30, 0x3e2f1b))
            assertNotEquals(0, BrushAtlas.column(Pigments.Tone.of(rgb)));
    }

    @Test void scrollingThroughAColumnKeepsTheChosenFaceAndClickingPreservesTheOffset() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var column = browser.column();
        int active = browser.highlighted();
        int selection = browser.selectedSlot();
        assertTrue(column.view.maximum() > 0);
        column.view.scrollBy(-100);
        assertEquals(0, column.view.offset());
        var first = column.clusters().getFirst();
        assertEquals(0, first.top());
        assertTrue(column.visible(first));
        column.view.scrollBy(100);
        assertEquals(column.view.maximum(), column.view.offset());
        assertEquals(active, browser.highlighted());
        assertEquals(selection, browser.selectedSlot());
        var last = column.clusters().getLast();
        assertTrue(column.visible(last));
        assertEquals(column.view.content(), last.top() + last.height());
        var chosen = browser.atlas(last.group());
        int offset = column.view.offset();
        browser.select(chosen.id());
        assertEquals(last.group(), browser.highlighted());
        assertSame(column, browser.column());
        assertEquals(offset, browser.column().view.offset());
        assertEquals(chosen.id(), browser.block(browser.selectedSlot()));
        column.reveal(first.group());
        assertEquals(0, column.view.offset());
    }

    @Test void stackTrimsPaddingAndCentersShortColumnsWithoutScrolling() {
        var column = new BrushColumn(3, 2, group -> {
            var cells = new BrushColors.Block[BrushColors.CAPACITY];
            cells[40] = new BrushColors.Block("block" + group, Pigments.Tone.of(0x888888));
            return cells;
        });
        assertEquals(2, column.clusters().size());
        assertEquals(0, column.view.maximum());
        column.view.scrollBy(1);
        assertEquals(0, column.view.offset());
        int first = column.y(column.cluster(3), 40);
        int last = column.y(column.cluster(19), 40);
        assertEquals(6, last - first - BrushLayout.TILE);
        assertEquals((column.view.height() - column.view.content()) / 2, first - BrushLayout.GRID_TOP);
    }

    @Test void whiteAcceptsLowChromaLightFacesWithoutAbsorbingDioriteOrSaturatedColors() {
        var blocks = new ArrayList<BrushColors.Block>();
        blocks.addAll(copies("white", 0xeaeded, 10));
        blocks.addAll(copies("lantern", 0xb8cdc4, 1));
        blocks.addAll(copies("light", 0xd7ecd5, 1));
        blocks.addAll(copies("diorite", 0xc5c5c6, 10));
        blocks.addAll(copies("sand", 0xe0d6ab, 10));
        var atlas = new BrushAtlas(blocks);
        int white = atlas.group("white0");
        assertEquals(white, atlas.group("lantern0"));
        assertEquals(white, atlas.group("light0"));
        assertNotEquals(white, atlas.group("diorite0"));
        assertNotEquals(white, atlas.group("sand0"));
    }

    @Test void smallBlueGroupsShareOnePageWithoutPullingInUnrelatedHues() {
        var faces = new ArrayList<BrushColors.Block>();
        faces.addAll(copies("ice", 0x75a8fd, 4));
        faces.addAll(copies("sky", 0x4bb5d6, 4));
        faces.addAll(copies("blue", 0x324d99, 9));
        faces.addAll(copies("green", 0x556e1c, 12));
        var atlas = new BrushAtlas(faces);
        assertEquals(atlas.group("blue0"), atlas.group("ice0"));
        assertEquals(atlas.group("ice0"), atlas.group("sky0"));
        assertNotEquals(atlas.group("blue0"), atlas.group("green0"));
    }

    @Test void shadeRowsAreStableCompleteAndLightToDarkAtEveryGridSize() {
        for (int n = 1; n <= BrushColors.CAPACITY; n++) {
            var choices = new ArrayList<BrushColors.Block>();
            for (int i = 0; i < n; i++) {
                double l = .85 - .09 * (i % 7);
                choices.add(new BrushColors.Block("face" + i, new Pigments.Tone(i, l, 0, .005 * (i % 5 - 2))));
            }
            var grid = new BrushColors.Block[BrushColors.CAPACITY];
            var tile = Pigments.Tone.of(0x888888);
            BrushGrid.arrange(grid, choices, tile);
            assertEquals(Set.copyOf(choices), Arrays.stream(grid).filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet()));
            double min = 1;
            for (int row = 0; row < BrushColors.SIDE; row++) {
                double previous = min, tint = -1;
                for (int col = 0; col < BrushColors.SIDE; col++) {
                    var b = grid[row * BrushColors.SIDE + col];
                    if (b == null) continue;
                    assertTrue(b.tone().l() <= previous);
                    assertTrue(b.tone().b() >= tint);
                    tint = b.tone().b();
                    min = Math.min(min, b.tone().l());
                }
            }
            Collections.reverse(choices);
            var reversed = new BrushColors.Block[BrushColors.CAPACITY];
            BrushGrid.arrange(reversed, choices, tile);
            assertArrayEquals(grid, reversed);
        }
    }

    @Test void hueRowsWrapAroundRedAndKeepWarmAndCoolFacesInOrder() {
        var choices = new ArrayList<BrushColors.Block>();
        for (double b : List.of(.02, -.02, .0))
            for (int i = 0; i < 3; i++)
                choices.add(new BrushColors.Block(i + "-" + b, new Pigments.Tone(i, .8 - .1 * i, .1, b)));
        var grid = new BrushColors.Block[BrushColors.CAPACITY];
        BrushGrid.arrange(grid, choices, new Pigments.Tone(0, .7, .1, 0));
        for (int row = 3; row <= 5; row++) {
            assertEquals(-.02, grid[9 * row + 3].tone().b());
            assertEquals(.0, grid[9 * row + 4].tone().b());
            assertEquals(.02, grid[9 * row + 5].tone().b());
        }
    }

    @Test void searchCoversEveryPageLocalizedNamesAndIdsAndResetsOnNewInput() {
        var ids = new ArrayList<String>();
        for (int i = 0; i < 96; i++) ids.add("demo:blue_block_" + i);
        ids.add(STONE);
        var index = new BrushSearch(ids, id -> id.equals(STONE) ? "Pierre" : "Bleu " + id.substring(16));
        index.filter(" blue BLOCK ");
        assertEquals(11, index.rows());
        var seen = new HashSet<String>();
        for (int row = 0; row < index.rows(); row++) {
            for (int i = 0; index.y(i) < BrushLayout.divider(360); i++) {
                if (index.result(i) != null) seen.add(index.result(i));
            }
            index.view.scrollBy(1);
        }
        assertEquals(96, seen.size());
        assertEquals(7, index.view.offset());
        assertEquals(BrushLayout.divider(360), index.y(95) + BrushLayout.TILE);
        index.view.resize(540);
        assertEquals(0, index.view.offset());
        index.filter("PIERRE");
        assertEquals(0, index.view.offset());
        assertEquals(STONE, index.result(0));
        index.filter("minecraft:stone");
        assertEquals(STONE, index.result(0));
        index.filter("no such block");
        assertNull(index.result(0));
    }
}
