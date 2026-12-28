package net.j40climb.mallet.brush;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaintIntentV1Test {
    private static final int[] WALL = IntStream.range(0, 400).flatMap(i ->
            IntStream.of(i % 20, i / 20, 0)).toArray();

    @Test void discoverAndReplayEveryAdvertisedFinish() {
        var catalog = PaintIntentV1.catalog();
        assertEquals(5, catalog.treatments().size());
        assertEquals(3, catalog.materials().size());
        for (var material : catalog.materials()) for (var t : catalog.treatments()) {
            assertFalse(t.purpose().isBlank() || t.avoid().isBlank());
            var layout = PaintIntentV1.plan(material.id(), t.id(), WALL, List.of());
            assertEquals(t.pattern(), layout.pattern());
            assertEquals(400, layout.slots().length());
            assertTrue(material.candidates().containsAll(layout.mix()));
            assertTrue(layout.slots().chars().allMatch(c -> c >= '0' && c - '0' < layout.mix().size()));
            assertEquals(layout, PaintIntentV1.plan(material.id(), t.id(), WALL, layout.mix()));
            if (t.pattern().equals("vertical")) {
                assertEquals('0', layout.slots().charAt(0));
                assertEquals('4', layout.slots().charAt(399));
                double delta = Pigments.lightness(layout.mix().getLast()) - Pigments.lightness(layout.mix().getFirst());
                assertEquals(t.id().equals("lighten_up"), delta > 0);
            }
        }
    }

    @Test void describePatternsSelectOnlyTheEnvelopeAndInferEndpointGradients() {
        var catalog = PaintIntentV1.catalog();
        assertEquals(PaintInsightsV1.patterns(), catalog.patterns().stream().map(PaintIntentV1.Option::id).sorted().toList());
        for (var block : catalog.blocks()) assertNotNull(Pigments.CATALOG_FACES.tone(block),block);
        int[] box = IntStream.range(0,27).flatMap(i -> IntStream.of(i%3,i/3%3,i/9)).toArray();
        var ends = List.of("minecraft:deepslate_tiles","minecraft:moss_block");
        var fade = PaintIntentV1.compose("cool_stone","balanced","","north","",ends,box,List.of(),Pigments.CATALOG_FACES);
        assertEquals("vertical",fade.pattern());
        assertEquals("0".repeat(3),fade.slots().substring(0,3));
        assertEquals(ends.getLast(),fade.mix().get(fade.slots().charAt(8)-'0'));
        assertEquals("-".repeat(18),fade.slots().substring(9));
        for (var face : catalog.surfaces().keySet()) {
            var green = PaintIntentV1.compose("cool_stone","balanced","patches",face,"green",List.of(),box,List.of(),Pigments.CATALOG_FACES);
            assertEquals(face.equals("all") ? 27 : face.equals("outside") ? 24 : 9, green.slots().chars().filter(c -> c!='-').count());
            assertNotEquals("minecraft:stone_bricks",green.mix().getFirst());
        }
        for (var pattern : PaintInsightsV1.patterns()) {
            var plan = PaintIntentV1.compose("cool_stone","expressive",pattern,"all","",List.of(),WALL,List.of(),Pigments.CATALOG_FACES);
            assertEquals(pattern,plan.pattern());
            assertEquals(400,plan.slots().length());
        }
        assertThrows(IllegalArgumentException.class, () -> PaintIntentV1.compose("red_brick","quiet","","top","",
                List.of("minecraft:chest","minecraft:stone"),box,List.of(),Pigments.CATALOG_FACES));
    }

    @Test void occludedLipStillCastsShadowButCannotBePainted() {
        var layout = PaintIntentV1.compose("cool_stone","expressive","shadow","north","",List.of(),
                new int[]{0,0,0, 0,1,0, 0,2,0, 0,3,0, 0,4,-1, 0,4,-2},List.of(),Pigments.CATALOG_FACES);
        assertNotEquals('-',layout.slots().charAt(3));
        assertEquals('-',layout.slots().charAt(4));
    }

    @Test void pinPriorChoicesAndRejectMismatchedOrUnsafeInput() {
        var anchor = List.of("minecraft:cut_sandstone");
        assertEquals("0".repeat(400), PaintIntentV1.plan("warm_limestone", "quiet", WALL, anchor).slots());
        assertThrows(IllegalArgumentException.class, () -> PaintIntentV1.plan("cool_stone", "quiet", WALL, anchor));
        assertThrows(IllegalArgumentException.class, () -> PaintIntentV1.plan("cool_stone", "surprise", WALL, List.of()));
        for (var invalid : List.of(new int[0], new int[4], new int[6], new int[49155], new int[]{0,129,0}))
            assertThrows(IllegalArgumentException.class, () -> PaintIntentV1.plan("red_brick", "quiet", invalid, List.of()));
        assertThrows(IllegalArgumentException.class, () -> PaintIntentV1.plan("red_brick", "darken_up", new int[3], List.of()));
    }
}
