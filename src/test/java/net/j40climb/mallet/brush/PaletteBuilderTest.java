package net.j40climb.mallet.brush;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaletteBuilderTest {
    private static final String START = "minecraft:calcite", END = "minecraft:tuff";

    private static List<String> ramp(String first, String last, int size, int seed, boolean creative) {
        return PaletteBuilder.anchored(size, Map.of(0, first, size - 1, last), Set.of(), creative,
                Pigments.CATALOG_FACES).apply(seed);
    }

    @Test void blendKeepsRelatedColorsAndExplicitPinsWithLimitedStock() {
        String anchor = "minecraft:stone";
        var start = Pigments.CATALOG_FACES.tone(anchor);
        var choices = PaletteBuilder.anchored(7, Map.of(0, anchor), Set.of(), true, Pigments.CATALOG_FACES).apply(1);
        assertEquals(anchor, choices.getFirst());
        assertEquals(7, Set.copyOf(choices).size());
        for (String id : choices) {
            var tone = Pigments.CATALOG_FACES.tone(id);
            assertTrue(Math.abs(start.l() - tone.l()) <= .15);
            assertTrue(Math.hypot(start.a() - tone.a(), start.b() - tone.b()) <= .045);
        }
        var pinned = PaletteBuilder.anchored(7, Map.of(0, anchor, 2, START), Set.of(anchor), false,
                Pigments.CATALOG_FACES).apply(2);
        assertEquals(List.of(anchor, START), pinned);
        assertEquals(Set.of(START, anchor), Set.copyOf(pinned));
    }

    @Test void widerAutomaticChoicesStayRelatedAndKeepTheClosestFirst() {
        var colors = Map.of(
                "gray", new Pigments.Tone(1, .5, 0, 0),
                "near", new Pigments.Tone(2, .51, 0, 0),
                "warm", new Pigments.Tone(3, .64, .03, .02),
                "dark", new Pigments.Tone(4, .34, 0, 0),
                "red", new Pigments.Tone(5, .5, .14, 0),
                "rose", new Pigments.Tone(6, .68, .12, -.09),
                "purple", new Pigments.Tone(7, .5, .1, -.11));
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.copyOf(colors.keySet());
            }
            @Override public Pigments.Tone tone(String id) { return colors.get(id); }
        };
        assertEquals(List.of("gray","near","warm"), PaletteBuilder.blend("gray", Map.of(), Set.of(), true, faces).roll(5, 0));
        assertEquals(List.of("red","rose"), PaletteBuilder.blend("red", Map.of(), Set.of(), true, faces).roll(5, 0));
    }

    @Test void tonalRampIsReversibleAndCanBeRerolled() {
        for (boolean creative : List.of(false, true)) {
            var expected = ramp(START, END, 7, 0, creative);
            assertEquals(7, expected.stream().map(Pigments::rgb).distinct().count());
            assertEquals(START, expected.getFirst());
            assertEquals(END, expected.getLast());
            assertEquals(expected.reversed(), ramp(END, START, 7, 0, creative));
            var variation = ramp(START, END, 7, 1, creative);
            assertNotEquals(expected, variation);
            assertEquals(variation, ramp(START, END, 7, 1, creative));
        }
    }

    @Test void coloredRampsSpendEveryAvailableSlotOnADistinctShade() {
        String first = "minecraft:light_blue_concrete", last = "minecraft:dark_prismarine";
        for (int steps = 2; steps <= 9; steps++) {
            var ramp = ramp(first, last, steps, 0, true);
            assertEquals(first, ramp.getFirst());
            assertEquals(last, ramp.getLast());
            assertEquals(steps, ramp.size());
            assertEquals(steps, ramp.stream().map(Pigments::rgb).distinct().count());
        }
        assertThrows(IllegalArgumentException.class, () -> ramp(first, last, 1, 0, true));
        assertThrows(IllegalArgumentException.class, () -> ramp(first, last, 10, 0, true));
    }

    @Test void lockedSwatchesKeepTheirExactOrientationAndConstrainBothSides() {
        String pillar = "minecraft:quartz_pillar[axis=z]", middle = "minecraft:basalt[axis=x]";
        var locks = Map.of(0, pillar, 3, middle, 6, START);
        for (int seed : List.of(0, 1, 2)) {
            var ramp = PaletteBuilder.anchored(7, locks, Set.of(), true, Pigments.CATALOG_FACES).apply(seed);
            assertEquals(pillar, ramp.getFirst());
            assertEquals(middle, ramp.get(3));
            assertEquals(START, ramp.getLast());
            assertTrue(Pigments.lightness(ramp.get(1)) > Pigments.lightness(ramp.get(2)));
            assertTrue(Pigments.lightness(ramp.get(4)) < Pigments.lightness(ramp.get(5)));
        }
    }

    @Test void stockLimitsOnlySuggestedMaterialsAndShortagesKeepLocksInPlace() {
        var stock = Set.of("minecraft:stone", "minecraft:diamond_block", "minecraft:smithing_table");
        var ramp = PaletteBuilder.anchored(7, Map.of(0, START, 3, "minecraft:diorite", 6, END),
                stock, false, Pigments.CATALOG_FACES).apply(0);
        assertEquals(6, ramp.size());
        assertEquals("minecraft:diorite", ramp.get(3));
        assertEquals(Set.of(START, END, "minecraft:diorite", "minecraft:stone", "minecraft:diamond_block", "minecraft:smithing_table"), Set.copyOf(ramp));
        assertEquals(ramp, PaletteBuilder.anchored(7, Map.of(0, START, 3, "minecraft:diorite", 6, END),
                stock, true, Pigments.CATALOG_FACES).apply(0));
        var stairs = PaletteBuilder.anchored(9, Map.of(0, "minecraft:oak_stairs"), Set.of(), false, Pigments.CATALOG_FACES).apply(0);
        assertTrue(stairs.stream().allMatch(id -> Pigments.shape(id) == BrushSettings.Shape.STAIRS));
    }

    @Test void measuredFacesOverrideCatalogColorsForEveryCandidate() {
        String tile = "mod:tile", end = "minecraft:quartz_pillar[axis=x]";
        var faces = new Pigments.Faces() {
            @Override public Pigments.Tone tone(String id) {
                if (id.equals(tile)) return Pigments.Tone.of(Pigments.rgb(START));
                if (id.equals(end)) return Pigments.Tone.of(Pigments.rgb(END));
                if (id.equals(START)) return Pigments.Tone.of(0x123456);
                return Pigments.Faces.super.tone(id);
            }
        };
        assertEquals(Pigments.lightness(START), faces.tone(tile).l());
        assertEquals(Pigments.lightness(END), faces.tone(end).l());
        assertEquals(Pigments.Tone.of(0x123456).l(), faces.tone(START).l());
        var fallback = PaletteBuilder.anchored(7, Map.of(0, tile, 6, end), Set.of(), true, faces).apply(0);
        var reference = PaletteBuilder.anchored(7, Map.of(0, tile, 6, END), Set.of(), true, faces).apply(0);
        assertEquals(reference.subList(1, 6), fallback.subList(1, 6));
        assertEquals(tile, fallback.getFirst());
        assertEquals(end, fallback.getLast());
    }

    @Test void repeatedPinsLeaveAutomaticSpaceOnBothSides() {
        var generate = PaletteBuilder.anchored(5, Map.of(1, "minecraft:stone", 2, "minecraft:stone"),
                Set.of(), true, Pigments.CATALOG_FACES, PaletteBuilder.Style.SUBTLE);
        for (int seed = 0; seed < 32; seed++) {
            var result = generate.apply(seed);
            assertEquals(5, result.size());
            assertEquals(List.of("minecraft:stone", "minecraft:stone"), result.subList(1, 3));
            assertEquals(4, Set.copyOf(result).size());
        }
    }

    @Test void smoothRampsPreserveMonotonicLightness() {
        var stone = ramp("minecraft:smooth_stone", "minecraft:deepslate", 7, 0, true);
        for (int i = 1; i < stone.size(); i++)
            assertTrue(Pigments.lightness(stone.get(i - 1)) >= Pigments.lightness(stone.get(i)), stone.toString());
    }

    @Test void stylesDistinguishEdgesQuietShadesAndSimilarValuesWithoutIgnoringStock() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("base", "busy", "grain", "smooth", "moss", "dark", "vivid", "flecks", "spots", "gray");
            }
            @Override public Pigments.Tone tone(String id) {
                return switch (id) {
                    case "busy" -> new Pigments.Tone(1, .501, 0, 0);
                    case "grain" -> new Pigments.Tone(2, .508, 0, 0);
                    case "smooth" -> new Pigments.Tone(3, .516, 0, 0);
                    case "moss" -> new Pigments.Tone(4, .51, -.06, .03);
                    case "flecks" -> new Pigments.Tone(8, .501, .001, 0);
                    case "spots" -> new Pigments.Tone(9, .501, .002, 0);
                    case "gray" -> new Pigments.Tone(10, .537, .001, 0);
                    case "vivid" -> new Pigments.Tone(7, .5, -.17, .08);
                    case "dark" -> new Pigments.Tone(6, .42, -.04, .03);
                    default -> new Pigments.Tone(5, .5, 0, 0);
                };
            }
            @Override public Pigments.Texture texture(String id) {
                return switch (id) {
                    case "base", "grain" -> new Pigments.Texture(.05, .01, .055);
                    case "flecks" -> new Pigments.Texture(.04, .024, .05);
                    case "spots" -> new Pigments.Texture(.11, .002, .05);
                    case "gray" -> new Pigments.Texture(.05, .006, .075);
                    case "busy" -> new Pigments.Texture(.05, .01, .26);
                    default -> Pigments.Texture.NONE;
                };
            }
        };
        var natural = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces);
        assertEquals(List.of("base", "grain"), natural.roll(2, 0));
        var subtle = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, PaletteBuilder.Style.SUBTLE);
        assertEquals(Set.of("base", "smooth", "grain", "gray"), Set.copyOf(subtle.roll(9, 0)));
        var value = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, PaletteBuilder.Style.VALUE);
        assertEquals(List.of("base", "moss"), value.roll(2, 0));
        for (int seed = 0; seed < 20; seed++) {
            var quiet = subtle.roll(4, seed);
            var accented = value.roll(4, seed);
            assertEquals(quiet.subList(0, 3), accented.subList(0, 3));
            assertEquals("moss", accented.getLast());
            assertEquals(5, value.roll(9, seed).size());
        }
        var stock = PaletteBuilder.blend("base", Map.of(), Set.of("grain", "moss"), false, faces, PaletteBuilder.Style.VALUE);
        assertEquals(List.of("base", "grain", "moss"), stock.roll(5, 0));
        assertEquals("moss", stock.nextCompanion(0));
        var occupied = PaletteBuilder.blend("base", Map.of(1, "moss"), Set.of(), true, faces, PaletteBuilder.Style.VALUE);
        assertTrue(Set.of("smooth", "grain", "gray").contains(occupied.nextCompanion(0)));
        for (var style : List.of(PaletteBuilder.Style.VALUE, PaletteBuilder.Style.SUBTLE)) {
            var gradient = PaletteBuilder.anchored(4, Map.of(0, "base", 3, "gray"), Set.of(), true, faces, style);
            assertEquals(Set.of("base", "grain", "smooth", "gray"), Set.copyOf(gradient.apply(0)));
        }
    }

    @Test void differentFacesCanShareTheRowButRotationsOfTheSameTextureCannot() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("base", "tile", "grain");
            }
            @Override public List<String> variants(String item, String sample) {
                return item.equals("tile") ? List.of(item, "tile[axis=z]", "tile[axis=x]") : List.of(item);
            }
            @Override public Object textureKey(String id) {
                return id.equals("tile[axis=x]") ? "tile" : id;
            }
            @Override public Pigments.Tone tone(String id) {
                int step = List.of("base", "tile", "tile[axis=z]", "grain", "tile[axis=x]").indexOf(id);
                return new Pigments.Tone(step, .5 + .005 * step, 0, 0);
            }
        };
        for (var style : PaletteBuilder.Style.values()) {
            var blend = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, style);
            var seen = new HashSet<String>();
            for (int seed = 0; seed < 24; seed++) {
                var row = blend.roll(5, seed);
                assertEquals(4, row.size());
                assertEquals(4, row.stream().map(faces::textureKey).distinct().count());
                assertEquals(3, row.stream().map(Pigments::swatch).distinct().count());
                row.stream().map(id -> faces.textureKey(id).toString()).forEach(seen::add);
            }
            assertEquals(Set.of("base", "tile", "tile[axis=z]", "grain"), seen);
        }
    }

    @Test void shuffleCanReachEveryBlockWithTheSameColorWithoutRepeatingTheShade() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("base", "copper", "waxed_copper");
            }
            @Override public Pigments.Tone tone(String id) {
                return Pigments.Tone.of(id.equals("base") ? 0x888888 : 0x898989);
            }
        };
        for (var style : PaletteBuilder.Style.values()) {
            var blend = PaletteBuilder.blend("base", Map.of(), Set.of(), true, faces, style);
            var seen = new HashSet<String>();
            for (int seed = 1; seed <= 24; seed++) {
                var row = blend.roll(5, seed);
                assertEquals(2, row.size());
                assertEquals(row, blend.roll(5, seed));
                seen.add(row.getLast());
            }
            assertEquals(Set.of("copper", "waxed_copper"), seen);
            var pinned = PaletteBuilder.blend("base", Map.of(1, "waxed_copper"), Set.of(), true, faces, style);
            assertEquals(List.of("base", "waxed_copper"), pinned.roll(5, 1));
        }
    }

    @Test void equallyRankedFacesCanBothAppearInGradients() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                return List.of("first", "second");
            }
            @Override public Pigments.Tone tone(String id) {
                return Pigments.Tone.of(id.equals(START) ? 0xeeeeee : id.equals(END) ? 0x111111 : 0x888888);
            }
        };
        for (var style : PaletteBuilder.Style.values()) {
            var gradients = new HashSet<String>();
            for (int seed = 1; seed <= 32; seed++) {
                gradients.add(PaletteBuilder.anchored(3, Map.of(0, START, 2, END),
                        Set.of(), true, faces, style).apply(seed).get(1));
            }
            assertEquals(Set.of("first", "second"), gradients);
        }
    }

    @Test void automaticSideGrainUsesLogStockAndManualRingsStayAvailable() {
        for (String species : List.of("oak", "stripped_oak", "warped", "stripped_crimson")) {
            boolean nether = species.contains("warped") || species.contains("crimson");
            String log = "minecraft:" + species + (nether ? "_stem" : "_log");
            String wood = "minecraft:" + species + (nether ? "_hyphae" : "_wood");
            var faces = Pigments.CATALOG_FACES;
            var available = Set.of(log);
            assertEquals(List.of(log), Pigments.suggestions(START, available, BrushSettings.Shape.FULL, false, faces));
            String side = log + "[axis=y]";
            assertEquals(List.of(side), PaletteBuilder.neighbors(START, available, false, faces));
            assertEquals(log, Pigments.swatch(side));
            assertEquals(faces.tone(wood), faces.tone(side));
            assertEquals(faces.textureKey(wood), faces.textureKey(side));
            assertNotEquals(faces.textureKey(log), faces.textureKey(side));
            assertNotEquals(faces.tone(log), faces.tone(side));
        }
    }

    @Test void theClosestVisibleColorWinsRegardlessOfMaterialName() {
        for (String path : List.of("stripped_oak_log", "stripped_oak_wood", "gravel", "smithing_table",
                "bookshelf", "fletching_table", "white_glazed_terracotta", "dead_brain_coral_block", "diorite")) {
            String exact = "minecraft:" + path;
            var faces = new Pigments.Faces() {
                @Override public List<String> materials(boolean creative, BrushSettings.Shape shape) {
                    return List.of("minecraft:stone", exact);
                }
                @Override public Pigments.Tone tone(String id) {
                    if (id.equals(START)) return new Pigments.Tone(1, .8, 0, 0);
                    if (id.equals(END)) return new Pigments.Tone(2, .2, 0, 0);
                    if (id.equals(exact)) return new Pigments.Tone(3, .5, 0, 0);
                    return new Pigments.Tone(4, .51, 0, 0);
                }
            };
            assertEquals(exact, PaletteBuilder.anchored(3, Map.of(0, START, 2, END),
                    Set.of(), true, faces).apply(0).get(1));
        }
        String log = "minecraft:stripped_oak_log", wood = "minecraft:stripped_oak_wood";
        assertEquals(Set.of(log + "[axis=y]", wood), Set.copyOf(PaletteBuilder.neighbors(START, Set.of(log, wood),
                true, Pigments.CATALOG_FACES)));
    }
}
