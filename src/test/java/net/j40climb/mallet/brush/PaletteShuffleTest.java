package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments.Tone;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Exercise the real roll with repeatable, nonzero seeds. Seed zero is the deterministic first suggestion. */
class PaletteShuffleTest {
    private static final int DRAWS = 16_384;

    @Test void everyEligibleShadeAndTiedVariantHasItsPredictedShare() {
        // More shades than either historical shortlist, plus a second face at the same RGB.
        var shades = new LinkedHashMap<String, Integer>();
        for (int i = 1; i <= 28; i++) shades.put("shade" + i, i);
        shades.put("alias", 1);
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.copyOf(shades.keySet());
            }
            @Override public Tone tone(String id) {
                int index = shades.getOrDefault(id, 0);
                return new Tone(index, .50 + .003 * index, 0, 0);
            }
        };
        for (var style : Style.values()) {
            var pool = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, style);
            var counts = new HashMap<String, Integer>();
            for (int seed = 1; seed <= DRAWS; seed++) counts.merge(pool.nextCompanion(seed), 1, Integer::sum);
            assertEquals(shades.keySet(), counts.keySet(), style.name());

            // These neutral faces have identical texture. Subtle halves the lightness cost.
            // Equal RGB variants split a single draw instead of doubling that shade's odds.
            double step = style == Style.NATURAL ? .003 / .045 : .0015 / .025;
            double total = shades.values().stream().distinct().mapToDouble(i -> Math.exp(-step * i)).sum();
            shades.forEach((face, index) -> {
                double probability = Math.exp(-step * index) / total / (index == 1 ? 2 : 1);
                checkShare(style + " " + face, counts.get(face), DRAWS, probability);
            });
        }
    }

    @Test void stoneDrawsCoverTheDirectShadesInTheServerCatalog() {
        var faces = Pigments.CATALOG_FACES;
        String stone = "minecraft:stone";
        var base = new PaletteAffinity(faces.tone(stone), faces.texture(stone));
        var weights = new HashMap<Integer, Double>();
        // Use the catalog directly. Asking the generator for its own pool would
        // hide a regression that silently dropped a reachable shade.
        for (var id : Pigments.candidates(stone, Set.of(), Pigments.paletteShape(stone), true, faces, true)) {
            var other = new PaletteAffinity(faces.averageTone(id), faces.texture(id));
            if (other.tone().rgb() == base.tone().rgb() || faces.textureKey(id).equals(faces.textureKey(stone))
                    || !base.withinSpan(other, false) || !base.adjacent(other)) continue;
            weights.put(other.tone().rgb(), Math.exp(-base.distance(other, false) / .025));
        }
        assertTrue(weights.containsKey(faces.tone("minecraft:andesite").rgb()));
        var blend = PaletteBuilder.blend(stone, Map.of(), Set.of(), true, faces, Style.SUBTLE);
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        var counts = new HashMap<Integer, Integer>();
        for (int seed = 1; seed <= DRAWS; seed++) {
            int shade = faces.averageTone(blend.nextCompanion(seed)).rgb();
            counts.merge(shade, 1, Integer::sum);
        }
        assertEquals(weights.keySet(), counts.keySet(), "Every direct Stone shade should appear");
        weights.forEach((shade, weight) -> {
            double probability = weight / total;
            if (probability * DRAWS >= 30)
                checkShare("stone to " + Integer.toHexString(shade), counts.getOrDefault(shade, 0), DRAWS, probability);
        });
    }

    @Test void connectingToBothPinsCanOutweighOneCloserNeighbor() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("edge", "middle");
            }
            @Override public Tone tone(String id) {
                return switch (id) {
                    case "base" -> new Tone(1, .50, 0, 0);
                    case "other" -> new Tone(2, .58, 0, 0);
                    case "edge" -> new Tone(3, .48, 0, 0);
                    case "middle" -> new Tone(4, .54, 0, 0);
                    default -> throw new AssertionError(id);
                };
            }
        };
        var single = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, Style.SUBTLE);
        assertEquals("edge", single.nextCompanion(0));
        var pair = PaletteBuilder.blend("base", Map.of(1, "other"), Set.of(), true, faces, Style.SUBTLE);
        assertEquals("middle", pair.nextCompanion(0));
        // The edge has distances .01 and .05, and connects to only the base.
        // The midpoint has distance .02 to each pin and connects to both.
        double edgeCost = (.40 * .01 + .35 * .03 + .25 * .09 / 2) / .75;
        double chance = 1 / (1 + Math.exp((edgeCost - .02) / .025));
        int count = 0;
        for (int seed = 1; seed <= DRAWS; seed++) {
            if (pair.nextCompanion(seed).equals("edge")) count++;
        }
        checkShare("edge with one of two links", count, DRAWS, chance);
    }

    @Test void aDistantShadeHasOddsOnlyAfterItsBridgeWasChosen() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("dark", "bridge", "far");
            }
            @Override public Tone tone(String id) {
                return switch (id) {
                    case "base" -> new Tone(1, .50, 0, 0);
                    case "dark" -> new Tone(2, .47, 0, 0);
                    case "bridge" -> new Tone(3, .58, 0, 0);
                    case "far" -> new Tone(4, .66, 0, 0);
                    default -> throw new AssertionError(id);
                };
            }
        };
        var blend = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, Style.SUBTLE);
        int bridge = 0, far = 0;
        for (int seed = 1; seed <= DRAWS; seed++) {
            var row = blend.roll(3, seed);
            if (row.get(1).equals("bridge")) {
                bridge++;
                if (row.get(2).equals("far")) far++;
                else assertEquals("dark", row.get(2));
            } else {
                assertEquals(List.of("base", "dark", "bridge"), row);
            }
        }
        // First-step costs are .015 and .040. With the bridge, the nearest
        // and mean distances both still differ by .025, one temperature unit.
        double probability = 1 / (1 + Math.exp(1));
        checkShare("bridge first", bridge, DRAWS, probability);
        checkShare("far after bridge", far, bridge, probability);
    }

    private static void checkShare(String name, int actual, int draws, double probability) {
        double expected = draws * probability;
        assertTrue(expected >= 30, "Increase the sample for " + name);
        double deviation = Math.sqrt(expected * (1 - probability));
        assertEquals(expected, actual, 6 * deviation, name + " out of " + draws);
    }
}
