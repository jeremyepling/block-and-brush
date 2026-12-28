package net.j40climb.mallet.brush;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaintInsightsV1Test {
    private static final String STONE = "minecraft:stone";
    private static final String BRICKS = "minecraft:stone_bricks";

    @Test void preserveInputOrderAndSeparateUnrelatedColorsAndShapes() {
        var row = List.of(STONE, "minecraft:gold_block", BRICKS, "minecraft:stone_brick_stairs");
        var study = PaintInsightsV1.analyze(row, "patches", 19);
        assertTrue(study.catalogOnly());
        assertEquals(row, study.shades().stream().map(PaintInsightsV1.Shade::id).toList());
        assertFalse(study.shades().getFirst().textureKnown());
        assertEquals(6, study.pairs().size());
        assertFalse(study.pairs().getFirst().subtleNeighbor());
        assertTrue(study.pairs().get(1).subtleNeighbor());
        assertTrue(study.pairs().get(1).lightnessChange() < 0);
        assertTrue(study.pairs().getLast().sameShade());
        assertFalse(study.pairs().getLast().sameShape());
        assertTrue(study.subtleGroups().contains(List.of(2, 0)));
        assertEquals(3, study.subtleGroups().size());
        assertThrows(UnsupportedOperationException.class, () -> study.subtleGroups().getFirst().clear());
    }

    @Test void everyPatternUsesRealStyleChoicesAndSeededBrushResults() {
        assertEquals(BrushSettings.PATTERNS, Set.copyOf(PaintInsightsV1.patterns()));
        for (String pattern : PaintInsightsV1.patterns()) {
            var study = PaintInsightsV1.analyze(List.of(STONE), pattern, 42);
            var styles = PaletteBuilder.Style.options(pattern);
            assertEquals(styles.size(), study.alternatives().size());
            for (int i = 0; i < styles.size(); i++) {
                var alternative = study.alternatives().get(i);
                assertEquals(styles.get(i).name(), alternative.style());
                assertEquals(PaletteBuilder.anchored(BrushSettings.DEFAULT_MIX_SIZE, Map.of(0, STONE),
                        Set.of(), true, Pigments.CATALOG_FACES, styles.get(i)).apply(42), alternative.row());
                assertThrows(UnsupportedOperationException.class, () -> alternative.row().clear());
            }
            assertEquals(study, PaintInsightsV1.analyze(List.of(STONE), pattern, 42));
        }
    }

    @Test void separateRingFromBarkAndRecognizeSharedTexture() {
        var study = PaintInsightsV1.analyze(List.of("minecraft:oak_log", "minecraft:oak_log[axis=y]",
                "minecraft:oak_wood"), "blend", 0);
        assertFalse(study.pairs().getFirst().sameShade());
        assertTrue(study.pairs().getLast().sameTexture());
        assertTrue(study.pairs().getLast().sameShade());
    }

    @Test void reportOwnsTheFinishAndCountsAllSharedEdgesExceptTheOpening() {
        var row = List.of("minecraft:cut_sandstone", "minecraft:brown_terracotta", "minecraft:dripstone_block",
                "minecraft:sandstone", "minecraft:smooth_sandstone");
        var report = PaintInsightsV1.describe(row, 42, 4);
        assertEquals(new PaintInsightsV1.Finish(row.get(3), row.get(3), row.get(0), row.get(4)), report.subtle());
        assertEquals(row.get(2), report.largestStep().darker());
        assertEquals(row.get(3), report.largestStep().lighter());
        assertEquals(8, report.patterns().size());
        for (var score : report.patterns()) {
            assertEquals(272, score.cells());
            assertEquals(500, score.sharedEdges());
            assertEquals(272, score.counts().stream().mapToInt(Integer::intValue).sum());
            if (score.pattern().equals("random")) assertEquals(103, score.isolated());
            if (score.pattern().equals("patches")) assertEquals(13, score.isolated());
        }
        assertNull(PaintInsightsV1.describe(List.of(STONE), 42, 4).largestStep());
    }

    @Test void nearbyStepsCannotBridgeAWholeRowAndBusyTextureSplitsAGroup() {
        var row = List.of(STONE, BRICKS, "minecraft:tuff", "minecraft:andesite", "minecraft:diorite");
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) { return row; }
            @Override public Pigments.Tone tone(String id) {
                int i = row.indexOf(id);
                return new Pigments.Tone(i, .4 + .07 * Math.min(3, i), 0, 0);
            }
            @Override public Pigments.Texture texture(String id) {
                return new Pigments.Texture(0, 0, id.equals(row.getLast()) ? .20 : .01);
            }
        };
        var study = PaintInsightsV1.analyze(row, "blend", 0, faces);
        var report = PaintInsightsV1.describe(row, 42, 4, faces);
        assertEquals(.20, report.textures().getLast().edges());
        assertNotEquals(row.getLast(), report.subtle().light());
        assertFalse(study.catalogOnly());
        assertTrue(study.shades().getLast().textureKnown());
        assertFalse(study.shades().getLast().passesQuietFilter());
        assertTrue(study.pairs().getLast().textureDistance() > .1);
        assertEquals(List.of(List.of(0,1,2), List.of(3), List.of(4)), study.subtleGroups());
    }

    @Test void realPatternComparisonsPreserveTheWindowAndRevealClustering() {
        var row = List.of(STONE, "minecraft:deepslate_tiles", "minecraft:diorite");
        for (String pattern : PaintInsightsV1.patterns()) {
            var sample = PaintInsightsV1.sample(row, pattern, 42, 4);
            assertEquals(sample, PaintInsightsV1.sample(row, pattern, 42, 4));
            assertEquals(16, sample.slots().stream().filter(i -> i == -1).count());
            assertTrue(sample.slots().stream().allMatch(i -> i >= -1 && i < row.size()));
            assertEquals(-1, sample.slots().get(2 * sample.width() + 10));
        }
        var shadow = PaintInsightsV1.sample(row, "shadow", 42, 4);
        assertTrue(shadow.slots().subList(0, 24).stream().anyMatch(slot -> slot > 0));
        assertTrue(shadow.slots().subList(264, 288).stream().allMatch(slot -> slot == 0));
        var runoff = PaintInsightsV1.sample(row, "runoff", 42, 4);
        assertTrue(runoff.slots().subList(6 * 24 + 10, 6 * 24 + 14).stream().anyMatch(slot -> slot > 0));
        var random = PaintInsightsV1.sample(row, "random", 42, 4);
        var patches = PaintInsightsV1.sample(row, "patches", 42, 4);
        assertTrue(edges(patches) > 0 && edges(patches) < edges(random));
        assertNotEquals(patches, PaintInsightsV1.sample(row, "patches", 17, 4));
        assertNotEquals(patches, PaintInsightsV1.sample(row, "patches", 42, 2));
    }

    private static int edges(PaintInsightsV1.Panel panel) {
        int changes = 0;
        for (int i = 1; i < panel.slots().size(); i++) {
            if (i % panel.width() == 0) continue;
            int a = panel.slots().get(i - 1), b = panel.slots().get(i);
            if (a >= 0 && b >= 0 && a != b) changes++;
        }
        return changes;
    }

    @Test void measuredProviderCanStudyEligibleFacesOutsideTheOfflineCatalog() {
        String lamp = "minecraft:sea_lantern";
        var row = List.of(lamp, STONE);
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) { return row; }
            @Override public Pigments.Tone tone(String id) { return Pigments.Tone.of(0xb7d6cd); }
        };
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.describe(row, 42, 4));
        var report = PaintInsightsV1.describe(row, 42, 4, faces);
        assertEquals(lamp, report.subtle().base());
        assertEquals(8, report.patterns().size());
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.describe(List.of("test:missing"), 42, 4, faces));
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.describe(List.of(lamp + "[axis=x]"), 42, 4, faces));
    }

    @Test void measuredFacesCanRoundTripTheirOwnRotations() {
        String pillar = "minecraft:quartz_pillar";
        String face = pillar + "[axis=x]";
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
                return List.of(pillar, "minecraft:quartz_block");
            }
            @Override public List<String> variants(String item, String sample) {
                return item.equals(pillar) ? List.of(face) : List.of(item);
            }
        };
        var study = PaintInsightsV1.analyze(List.of("minecraft:quartz_block"), "blend", 0, faces);
        var row = study.alternatives().getFirst().row();
        assertTrue(row.contains(face));
        assertEquals(row, PaintInsightsV1.analyze(row, "blend", 0, faces).shades().stream()
                .map(PaintInsightsV1.Shade::id).toList());
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(row, "blend", 0));
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(List.of(STONE + "[axis=x]"), "blend", 0, faces));
    }

    @Test void unknownColorsNeverGetFallbackGray() {
        for (String invalid : List.of("minecraft:stone[axis=x]", "minecraft:stone[facing=north]")) {
            assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(List.of(invalid), "blend", 0));
            assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.sample(List.of(invalid), "blend", 0, 3));
        }
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(List.of("missing:block"), "blend", 0));
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(List.of(STONE), "unknown", 0));
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(List.of(), "shadow", 0));
        assertThrows(IllegalArgumentException.class, () -> PaintInsightsV1.analyze(java.util.Collections.nCopies(10, STONE), "blend", 0));
    }
}
