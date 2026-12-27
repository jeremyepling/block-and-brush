package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments.Texture;
import net.j40climb.mallet.brush.Pigments.Tone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PaletteAffinityTest {
    @Test void distinctGrainCanReplaceOneRedundantShadeButNeverARequiredBridge() {
        var base = new PaletteAffinity(new Tone(1, .5, 0, 0), Texture.NONE);
        var same = new PaletteAffinity(new Tone(2, .504, 0, 0), Texture.NONE);
        var far = new PaletteAffinity(new Tone(3, .628, 0, 0), Texture.NONE);
        var grain = new PaletteAffinity(new Tone(4, .53, 0, 0), new Texture(.04, .01, .05, -.6, .54));
        var flat = new PaletteAffinity(grain.tone(), Texture.NONE);
        assertEquals(1, SurfacePalette.repeatedShade(List.of(base, same, grain)));
        assertTrue(far.adjacent(same));
        assertFalse(far.adjacent(base));
        assertEquals(-1, SurfacePalette.repeatedShade(List.of(base, same, far)));
        assertEquals(-1, SurfacePalette.repeatedShade(List.of(base, grain)));
        assertTrue(SurfacePalette.grainScore(grain, List.of(base)) > SurfacePalette.grainScore(flat, List.of(base)));
    }

    private static final Pigments.Faces FACES = new Pigments.Faces() {
        @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
            return List.of("gray", "warm", "step", "far", "drift", "cool", "light", "dark", "middle");
        }

        @Override public Tone tone(String id) {
            return switch (id) {
                case "gray" -> new Tone(1, .50, 0, 0);
                case "warm" -> new Tone(2, .51, .032, 0);
                case "step" -> new Tone(3, .58, 0, 0);
                case "far" -> new Tone(4, .66, 0, 0);
                case "drift" -> new Tone(5, .74, 0, 0);
                case "cool" -> new Tone(6, .49, -.032, 0);
                case "light" -> new Tone(7, .54, 0, 0);
                case "dark" -> new Tone(8, .47, 0, 0);
                case "middle" -> new Tone(9, .52, 0, 0);
                default -> throw new AssertionError(id);
            };
        }
    };

    @Test void aDistinctGrainCanImproveAnOtherwiseRepetitiveRow() {
        var grain = new Texture(.05, .01, .06, .8, .6);
        var other = new Texture(.05, .01, .06, -.8, .6);
        var first = new PaletteAffinity(FACES.tone("gray"), grain);
        var second = new PaletteAffinity(FACES.tone("middle"), grain);
        var third = new PaletteAffinity(FACES.tone("light"), grain);
        var varied = new PaletteAffinity(third.tone(), other);
        assertTrue(SurfacePalette.cost(List.of(first, second, varied), false)
                < SurfacePalette.cost(List.of(first, second, third), false));
        assertEquals(Style.SUBTLE, Style.DEFAULT);
    }

    @Test void closeCompanionsCannotOutvoteTheSampledWall() {
        var wall = new PaletteAffinity(FACES.tone("gray"), Texture.NONE);
        var near = new PaletteAffinity(FACES.tone("middle"), Texture.NONE);
        var far = new PaletteAffinity(FACES.tone("step"), Texture.NONE);
        var last = new PaletteAffinity(new Tone(10, .50, .001, 0), Texture.NONE);
        // Nearly identical transition lengths, different second swatch.
        assertTrue(SurfacePalette.cost(List.of(wall, near, far, last), false)
                < SurfacePalette.cost(List.of(wall, far, near, last), false));
    }

    @Test void pairScoresAndBoundariesAreIndependentOfDirection() {
        for (var a : FACES.materials(true, null)) for (var b : FACES.materials(true, null)) {
            var x = new PaletteAffinity(FACES.tone(a), new Texture(.03, .005, .07));
            var y = new PaletteAffinity(FACES.tone(b), new Texture(.07, .01, .09));
            for (boolean natural : List.of(true, false)) {
                assertEquals(x.withinSpan(y, natural), y.withinSpan(x, natural));
                assertEquals(x.distance(y, natural), y.distance(x, natural), 1e-12);
            }
            assertEquals(x.adjacent(y), y.adjacent(x));
            assertEquals(x.accent(y), y.accent(x));
            assertEquals(x.accentCost(y), y.accentCost(x), 1e-12);
        }
        for (var style : Style.values()) {
            var stock = Set.of("gray", "warm");
            for (String pin : stock)
                assertEquals(stock, Set.copyOf(PaletteBuilder.blend(pin, Map.of(), stock, false, FACES, style).roll(2, 0)));
        }
    }

    @Test void tintAllowanceFadesWithBrightnessDifferenceAndDoesNotRelaxTheSpan() {
        var start = new PaletteAffinity(new Tone(1, .6, .08, 0), Texture.NONE);
        var near = new PaletteAffinity(new Tone(2, .62, .08, .064), Texture.NONE);
        var distant = new PaletteAffinity(new Tone(3, .66, .08, .064), Texture.NONE);
        var outside = new PaletteAffinity(new Tone(4, .6, .1, .07), Texture.NONE);
        assertTrue(start.adjacent(near) && near.adjacent(start));
        assertFalse(start.adjacent(distant) || distant.adjacent(start));
        assertFalse(start.withinSpan(outside, false));
        assertFalse(start.withinSpan(new PaletteAffinity(FACES.tone("gray"), Texture.NONE), false));
    }

    @Test void quietPrefersAMutedVersionOfAHueOverAnEqualDistanceHueShift() {
        var base = new PaletteAffinity(new Tone(1, .62, .10, 0), Texture.NONE);
        var muted = new PaletteAffinity(new Tone(2, .62, .06, 0), Texture.NONE);
        var shifted = new PaletteAffinity(new Tone(3, .62, .10, .04), Texture.NONE);
        assertEquals(base.distance(muted, true), base.distance(shifted, true), 1e-9);
        assertTrue(base.distance(muted, false) < base.distance(shifted, false));
        assertEquals(base.quietTint(muted), muted.quietTint(base), 1e-9);
    }

    @Test void autoFiltersApplyToCompanionsAndGradientsButPreserveExplicitFaces() {
        var source = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("wall", "utility", "duplicate", "other");
            }
            @Override public Tone tone(String id) {
                int index = materials(true, null).indexOf(id);
                return new Tone(1 + index, .50 + index * .01, 0, 0);
            }
            @Override public boolean allowAutomatic(String item, Style style) {
                return !item.equals("duplicate") && (style == Style.NATURAL || !item.equals("utility"));
            }
        };
        var faces = BrushColor.MAIN.forPalette(source, "wall");
        var pins = Map.of(0, "wall", 3, "other");
        for (var style : List.of(Style.SUBTLE, Style.VALUE)) {
            var roll = PaletteBuilder.anchored(5, Map.of(0, "wall"), Set.of(), true, faces, style);
            var gradient = PaletteBuilder.anchored(4, pins, Set.of(), true, faces, style);
            for (int seed = 0; seed < 8; seed++) {
                assertEquals(List.of("wall", "other"), roll.apply(seed));
                assertEquals(List.of("wall", "other"), gradient.apply(seed));
            }
            var pinned = PaletteBuilder.anchored(4, Map.of(0, "utility", 3, "duplicate"), Set.of(), true, faces, style).apply(0);
            assertEquals("utility", pinned.getFirst());
            assertEquals("duplicate", pinned.getLast());
        }
        assertEquals(List.of("wall", "utility", "other"),
                PaletteBuilder.anchored(4, pins, Set.of(), true, faces, Style.NATURAL).apply(0));
        assertEquals(4, Pigments.suggestions("wall", Set.of(), BrushSettings.Shape.ALL, true, faces).size());
    }

    @Test void intermediateShadeConnectsBothWaysAndCapsTheWholeSpan() {
        for (String start : List.of("gray", "far")) {
            var pair = Set.of("gray", "far");
            var without = PaletteBuilder.blend(start, Map.of(), pair, false, FACES, Style.SUBTLE);
            assertEquals(List.of(start), without.roll(4, 0));
            var stock = Set.of("gray", "step", "far");
            var linked = PaletteBuilder.blend(start, Map.of(), stock, false, FACES, Style.SUBTLE);
            for (int seed = 0; seed < 32; seed++) {
                var row = linked.roll(4, seed);
                assertEquals(stock, Set.copyOf(row));
                assertEquals("step", row.get(1));
            }
        }
        var longer = PaletteBuilder.blend("gray", Map.of(), Set.of("gray", "step", "far", "drift"), false, FACES, Style.SUBTLE);
        assertEquals(List.of("gray", "step", "far"), longer.roll(5, 0));
    }

    @Test void theFirstCompanionCanChangeWhichShadeComesNext() {
        var stock = Set.of("gray", "middle", "light", "dark");
        var blend = PaletteBuilder.blend("gray", Map.of(), stock, false, FACES, Style.SUBTLE);
        assertEquals(List.of("gray", "middle", "light"), blend.roll(3, 0));
        var noBridge = PaletteBuilder.blend("gray", Map.of(), Set.of("gray", "light", "dark"), false, FACES, Style.SUBTLE);
        assertEquals(List.of("gray", "dark"), noBridge.roll(2, 0));
    }

    @Test void aCloseMatchDoesNotMakeAWiderEligibleMatchUnreachableOnShuffle() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("base", "near", "edge");
            }
            @Override public Tone tone(String id) {
                return switch (id) {
                    case "base" -> new Tone(1, .5, 0, 0);
                    case "near" -> new Tone(2, .501, 0, 0);
                    default -> new Tone(3, .58, .033, 0);
                };
            }
            @Override public Texture texture(String id) {
                return id.equals("edge") ? new Texture(.065, .01, .065) : Texture.NONE;
            }
        };
        var blend = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, Style.SUBTLE);
        assertEquals("near", blend.nextCompanion(0));
        assertTrue(java.util.stream.IntStream.rangeClosed(1, 2048)
                .anyMatch(seed -> blend.nextCompanion(seed).equals("edge")));
    }

    @Test void copperLikeGrainCanPassWhileEachTypeOfExcessVariationFailsAlone() {
        var neutral = FACES.tone("gray");
        var colored = new Tone(10, .65, -.067, .044);
        assertTrue(new Texture(.055, .029, .058).quiet(colored));
        assertTrue(new Texture(.099, .001, .121).quiet(neutral));
        assertFalse(new Texture(.01, .022, .01).quiet(neutral));
        assertFalse(new Texture(.01, .04, .01).quiet(colored));
        assertFalse(new Texture(.101, .001, .01).quiet(colored));
        assertFalse(new Texture(.01, .001, .126).quiet(colored));
    }
}
