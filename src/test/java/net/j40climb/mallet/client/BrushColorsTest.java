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

    @Test void rotationsAndOverflowRemainInOneGridWithNoLostChoices() {
        for (int count : List.of(9, 81, 82, 160, 975)) {
            var blocks = new ArrayList<>(copies("stone", 0x777777, count));
            blocks.add(new BrushColors.Block("stone0[axis=x]", Pigments.Tone.of(0x787878)));
            var atlas = new BrushAtlas(blocks);
            assertEquals(1, atlas.rows());
            assertEquals(count + 1, atlas.members(0).size());
            var column = new BrushColumn(blocks);
            var visible = new HashSet<String>();
            for (int slot = 0; slot < column.size(); slot++)
                if (column.id(slot) != null) assertTrue(visible.add(column.id(slot)));
            assertEquals(count + 1, visible.size());
            assertTrue(visible.contains("stone0[axis=x]"));
        }
    }

    @Test void atlasUsesRealShadeTilesAndIsIndependentOfInputOrder() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) blocks.add(new BrushColors.Block("red" + i, Pigments.Tone.of(0xeb2121)));
        blocks.add(new BrushColors.Block("nearly red", Pigments.Tone.of(0xeb2221)));
        blocks.addAll(copies("green", 0x14b628, 9));
        blocks.addAll(copies("sage", 0x89ac88, 9));
        blocks.addAll(copies("pine", 0x08581a, 9));
        var map = tiles(new BrushAtlas(blocks));
        var visible = Arrays.stream(map).filter(Objects::nonNull).toList();
        assertEquals(1, visible.stream().filter(b -> b.id().contains("red")).count());
        assertTrue(visible.stream().filter(b -> b.tone().a() < 0).count() >= 2);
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
        var items = Pigments.suggestions(STONE, Set.of(), Pigments.shape(STONE), true, FACES);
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

    @Test void filteringNeighborsCannotMoveAnIndividualFaceAcrossFamilies() {
        var blocks = new ArrayList<BrushColors.Block>();
        int[] rgb = {0x4a080a, 0xee90ad, 0xe59bb6, 0x652d2b, 0x0d1d24, 0xc26d52, 0xbe46b5, 0x16161b};
        int[] expected = {1, 6, 6, 1, 0, 2, 6, 0};
        for (int i = 0; i < rgb.length; i++) {
            var face = new BrushColors.Block("example" + i, Pigments.Tone.of(rgb[i]));
            blocks.add(face);
            assertEquals(expected[i], new BrushAtlas(List.of(face)).group(face.id()));
        }
        blocks.addAll(copies("copper", 0xca7757, 90));
        var atlas = new BrushAtlas(blocks);
        for (int i = 0; i < rgb.length; i++)
            assertEquals(expected[i], atlas.group("example" + i) % BrushAtlas.COLUMNS);
        assertEquals(atlas.group("example4"), atlas.group("example7"));
        assertTrue(atlas.group("example0") > atlas.group("example3"));
    }

    @Test void fiveShadesShareAColumnWithNoPageLimit() {
        var blocks = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 50; i++) {
            blocks.add(new BrushColors.Block("neutral" + i, new Pigments.Tone(i, .16 + .017 * i, .018, -.012)));
            blocks.add(new BrushColors.Block("brown" + i, new Pigments.Tone(50 + i, .35 + .004 * i, .05, .07)));
        }
        var atlas = new BrushAtlas(blocks);
        assertEquals(5, atlas.rows());
        assertEquals(5, blocks.stream().filter(b -> b.id().startsWith("neutral"))
                .map(b -> atlas.group(b.id())).distinct().count());
        assertEquals(1, blocks.stream().filter(b -> b.id().startsWith("brown"))
                .map(b -> atlas.group(b.id()) % BrushAtlas.COLUMNS).distinct().count());
    }

    @Test void selectingAnyFaceKeepsEverySlotInTheActiveGroupFixed() {
        var browser = new BrushColors(STONE, Set.of(), true, FACES);
        var all = Pigments.suggestions(STONE, Set.of(), Pigments.shape(STONE), true, FACES);
        var seen = new HashSet<String>();
        for (int i = 0; i < BrushAtlas.COLUMNS; i++) {
            var tile = browser.atlas(i);
            if (tile == null) continue;
            browser.select(tile.id());
            var matches = new HashSet<String>();
            for (int slot = 0; slot < browser.column().size(); slot++) {
                String id = browser.block(slot);
                if (id == null) continue;
                assertTrue(matches.add(id));
                if (browser.group(id) % BrushAtlas.COLUMNS == i) assertTrue(seen.add(id), id);
                else assertEquals(i, browser.secondaryColumn(id));
            }
            assertFalse(matches.isEmpty());
            var layout = new String[browser.column().size()];
            Arrays.setAll(layout, browser::block);
            for (int slot = 0; slot < layout.length; slot++) {
                if (layout[slot] == null) continue;
                browser.selectVisible(layout[slot]);
                assertEquals(i, browser.highlighted() % BrushAtlas.COLUMNS);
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
        for (int i = 0; i < browser.column().size(); i++) if (browser.block(i) != null) visible.add(browser.block(i));
        assertEquals(List.of("minecraft:white_wool", STONE, "minecraft:black_wool"), visible);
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
        for (int i = 0; i < browser.column().size(); i++) assertNotEquals(STONE, browser.block(i));
        browser.select(red);
        assertTrue(java.util.stream.IntStream.range(0, browser.column().size()).anyMatch(i -> STONE.equals(browser.block(i))));
        var redLayout = new String[browser.column().size()];
        Arrays.setAll(redLayout, browser::block);
        browser.select(STONE);
        assertEquals(browser.group(red), browser.highlighted());
        assertEquals(STONE, redLayout[browser.selectedSlot()]);
        browser.select(yellow);
        browser.select(STONE);
        for (int j = 0; j < redLayout.length; j++) assertEquals(redLayout[j], browser.block(j));
        browser.select(STONE);
        assertEquals(browser.group(STONE), browser.highlighted());
        assertEquals(faces.tone(red), browser.tone(browser.selectedSlot()));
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
        blocks.addAll(copies("more", 0x9a2323, 72));
        var full = new BrushAtlas(blocks, id -> id.equals("stone0")
                ? List.of(Pigments.Tone.of(0x9a2323), Pigments.Tone.of(0x9a2323)) : List.of());
        assertEquals(82, full.members(full.group("red0")).size());
        assertTrue(full.members(full.group("red0")).stream().anyMatch(b -> b.id().equals("stone0")));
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

    @Test void aSmallShadeNeverChangesAnAdjacentShadeAssignment() {
        var blocks = new ArrayList<>(copies("gray", 0x555555, 3));
        blocks.addAll(copies("pale", 0xaaaaaa, 2));
        var atlas = new BrushAtlas(blocks);
        assertNotEquals(atlas.group("gray0"), atlas.group("pale0"));
        assertEquals(2, atlas.members(atlas.group("pale0")).size());
    }

    @Test void neutralToleranceRisesSmoothlyWithLightnessAcrossEveryHue() {
        for (double l : List.of(.1, .25, .5, .8249, .825, .8251, .95)) {
            double limit = Math.max(.027, .02 + .02 * l);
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

    @Test void scrollingAWholeColumnKeepsTheChosenFaceAndClickingPreservesOffset() {
        var ids = new ArrayList<String>();
        for (int i = 0; i < 180; i++) ids.add("demo:gray_" + i);
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, net.j40climb.mallet.brush.BrushSettings.Shape filter) {
                return ids;
            }
            @Override public Pigments.Tone tone(String id) {
                return Pigments.Tone.of(0x010101 * (40 + ids.indexOf(id)));
            }
        };
        var browser = new BrushColors(ids.getFirst(), Set.of(), true, faces);
        var column = browser.column();
        int selected = browser.selectedSlot();
        browser.reveal();
        assertTrue(column.view.maximum() > 0);
        assertEquals(column.view.maximum(), column.view.offset());
        column.view.scrollBy(-2);
        int offset = column.view.offset();
        assertEquals(selected, browser.selectedSlot());
        browser.select(ids.get(100));
        assertSame(column, browser.column());
        assertEquals(offset, column.view.offset());
        assertEquals(ids.get(100), browser.block(browser.selectedSlot()));
        browser.select(ids.getLast());
        browser.reveal();
        assertEquals(0, column.view.offset());
    }

    @Test void shortColumnsStartJustBelowTheAtlasAtAnyPanelHeight() {
        var faces = new ArrayList<>(copies("white", 0xffffff, 2));
        faces.addAll(copies("black", 0x222222, 2));
        var column = new BrushColumn(faces);
        assertEquals(0, column.view.maximum());
        assertEquals(2 * BrushLayout.TILE, column.view.content());
        for (int height : List.of(360, 540, 800)) {
            for (int rows = 1; rows <= 5; rows++) {
                column.view.resize(height, rows);
                int gap = column.y(0) - (BrushLayout.ATLAS_TOP + rows * Math.min(12, 48 / rows));
                assertTrue(gap >= 4 && gap <= 7);
                assertEquals(BrushLayout.divider(height), column.y(0) + column.view.height());
            }
        }
        assertEquals(BrushLayout.TILE, column.y(9) - column.y(0));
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

    @Test void blueShadesStayInTheirOwnHueColumn() {
        var faces = new ArrayList<BrushColors.Block>();
        faces.addAll(copies("ice", 0x75a8fd, 4));
        faces.addAll(copies("sky", 0x4bb5d6, 4));
        faces.addAll(copies("blue", 0x324d99, 9));
        faces.addAll(copies("green", 0x556e1c, 12));
        var atlas = new BrushAtlas(faces);
        assertEquals(atlas.group("blue0") % BrushAtlas.COLUMNS, atlas.group("ice0") % BrushAtlas.COLUMNS);
        assertEquals(atlas.group("ice0") % BrushAtlas.COLUMNS, atlas.group("sky0") % BrushAtlas.COLUMNS);
        assertNotEquals(atlas.group("ice0"), atlas.group("blue0"));
        assertNotEquals(atlas.group("blue0"), atlas.group("green0"));
    }

    @Test void hueBoundariesAndPinkLightnessAreIndependentOfMaterial() {
        for (int rgb : new int[]{0x71eee5, 0x75a8fd, 0x324d99})
            assertEquals(5, BrushAtlas.column(Pigments.Tone.of(rgb)));
        for (int rgb : new int[]{0x8c68c2, 0xee90ad, 0xc154b9})
            assertEquals(6, BrushAtlas.column(Pigments.Tone.of(rgb)));
        assertEquals(1, BrushAtlas.column(new Pigments.Tone(0, .649, .09, 0)));
        assertEquals(6, BrushAtlas.column(new Pigments.Tone(0, .65, .09, 0)));
    }

    @Test void sharingUsesDistinctNeighborColorsAndKeepsOnlyOneSearchEntry() {
        var sample = new ArrayList<>(copies("sample", 0xa08a52, 1));
        sample.addAll(copies("same", 0xa38351, 8));
        assertEquals(-1, new BrushAtlas(sample).secondaryGroup("sample0"));
        sample.addAll(copies("different", 0xac8555, 1));
        var atlas = new BrushAtlas(sample);
        assertEquals(3, atlas.group("sample0") % BrushAtlas.COLUMNS);
        assertEquals(2, atlas.secondaryGroup("sample0") % BrushAtlas.COLUMNS);
        assertFalse(atlas.members(atlas.secondaryGroup("sample0")).contains(sample.getFirst()));
    }

    @Test void neighboringHuesCanShareACommonTintEvenAcrossDifferentBrightnessRows() {
        var sample = new ArrayList<BrushColors.Block>();
        for (int rgb : new int[]{0xb29157, 0xa2834f, 0xa58651, 0x9d7e4c, 0x715834,
                0xa38351, 0xac8555, 0x57451a, 0x554429})
            sample.add(new BrushColors.Block("example" + sample.size(), Pigments.Tone.of(rgb)));
        var atlas = new BrushAtlas(sample);
        for (int i = 0; i < 5; i++) {
            String id = "example" + i;
            assertEquals(Set.of(2, 3), Set.of(atlas.group(id) % BrushAtlas.COLUMNS,
                    atlas.secondaryGroup(id) % BrushAtlas.COLUMNS), id);
        }
        Collections.reverse(sample);
        var reversed = new BrushAtlas(sample);
        for (var block : sample) assertEquals(atlas.secondaryGroup(block.id()), reversed.secondaryGroup(block.id()));
    }

    @Test void shadeRowsAreStableCompleteAndLightToDarkAtEveryGridSize() {
        for (int n = 1; n <= 200; n++) {
            var choices = new ArrayList<BrushColors.Block>();
            for (int i = 0; i < n; i++) {
                double l = .85 - .09 * (i % 7);
                choices.add(new BrushColors.Block("face" + i, new Pigments.Tone(i, l, 0, .005 * (i % 5 - 2))));
            }
            var tile = Pigments.Tone.of(0x888888);
            var grid = BrushGrid.arrange(choices, tile);
            assertEquals(Set.copyOf(choices), Arrays.stream(grid).filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet()));
            double min = 1;
            for (int row = 0; row < grid.length / BrushColors.SIDE; row++) {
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
            var reversed = BrushGrid.arrange(choices, tile);
            assertArrayEquals(grid, reversed);
        }
    }

    @Test void largeTintChangesNeverInsertHolesOrLeaveShortRowsInTheMiddle() {
        var faces = new ArrayList<BrushColors.Block>();
        for (int n = 1; n <= 109; n++) {
            faces.add(new BrushColors.Block("face" + n,
                    new Pigments.Tone(n, .75 - .09 * (n % 4), n % 2 == 0 ? .04 : .18, 0)));
            var grid = BrushGrid.arrange(faces, faces.getFirst().tone());
            int rows = grid.length / BrushColors.SIDE;
            int remaining = n;
            for (int row = 0; row < rows; row++) {
                int width = Math.ceilDiv(remaining, rows - row);
                int start = (BrushColors.SIDE - width) / 2;
                for (int x = 0; x < BrushColors.SIDE; x++)
                    assertEquals(x >= start && x < start + width, grid[row * BrushColors.SIDE + x] != null);
                remaining -= width;
            }
            assertEquals(0, remaining);
        }
    }

    @Test void centeredShortRowSharesBothOfItsUpperNeighbors() {
        double[] lightness = {.660, .655, .680, .640, .645};
        var faces = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < lightness.length; i++)
            faces.add(new BrushColors.Block("face" + i, new Pigments.Tone(i, lightness[i], i < 3 ? .06 : .14, 0)));
        var grid = BrushGrid.arrange(faces, faces.getFirst().tone());
        // The two vivid tiles share a full edge on the shorter row. Swapping one
        // into the middle above would split the muted run for only half an edge.
        for (int i = 3; i <= 5; i++) assertEquals(.06, grid[i].tone().a());
        assertEquals(.14, grid[9 + 3].tone().a());
        assertEquals(.14, grid[9 + 4].tone().a());
    }

    @Test void closeShadesShareAConsistentChromaAxisAcrossRowBoundaries() {
        var choices = new ArrayList<BrushColors.Block>();
        for (int i = 0; i < 9; i++) {
            // Strict lightness sorting would produce a muted row, a mid row and a vivid row.
            int band = i / 3;
            choices.add(new BrushColors.Block("face" + i,
                    new Pigments.Tone(band, .7 - .005 * band, .04 + .06 * band, 0)));
        }
        var grid = BrushGrid.arrange(choices, choices.getFirst().tone());
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++)
                assertEquals(col, grid[9 * row + 3 + col].tone().rgb());
        }
        Collections.reverse(choices);
        assertArrayEquals(grid, BrushGrid.arrange(choices, choices.getFirst().tone()));
    }

    @Test void hueRowsWrapAroundRedAndKeepWarmAndCoolFacesInOrder() {
        var choices = new ArrayList<BrushColors.Block>();
        for (double b : List.of(.02, -.02, .0))
            for (int i = 0; i < 3; i++)
                choices.add(new BrushColors.Block(i + "-" + b, new Pigments.Tone(i, .8 - .1 * i, .1, b)));
        var grid = BrushGrid.arrange(choices, new Pigments.Tone(0, .7, .1, 0));
        for (int row = 0; row < 3; row++) {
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
        index.view.resize(540, 5);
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
