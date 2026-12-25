package net.j40climb.mallet.brush;

import java.util.*;
import static net.j40climb.mallet.brush.PaletteBuilder.Scheme;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.brush.PaletteBuilder.generate;
import static org.junit.jupiter.api.Assertions.*;

class PaletteBuilderTest {
    private static final String START = "minecraft:calcite", END = "minecraft:tuff";

    @Test void blendKeepsRelatedColorsAndExplicitPinsWithLimitedStock() {
        String anchor = "minecraft:stone";
        var start = Pigments.CATALOG_FACES.tone(anchor);
        var choices = generate(anchor, END, 7, 1, Map.of(), Set.of(), true, 1, 1,
                Pigments.CATALOG_FACES, Scheme.BLEND);
        assertEquals(anchor, choices.getFirst());
        assertEquals(7, Set.copyOf(choices).size());
        for (String id : choices) {
            var tone = Pigments.CATALOG_FACES.tone(id);
            assertTrue(Math.abs(start.l() - tone.l()) <= .08);
            assertTrue(Math.hypot(start.a() - tone.a(), start.b() - tone.b()) <= .03);
        }
        var pinned = generate(anchor, null, 7, 2, Map.of(2, START), Set.of(anchor), false,
                1, 1, Pigments.CATALOG_FACES, Scheme.BLEND);
        assertEquals(START, pinned.get(2));
        assertEquals(Set.of(START, anchor), Set.copyOf(pinned));
    }

    @Test void texturedRampBalancesDetailedAccentsWithNaturalStoneAndCanBeRerolled() {
        var expected = List.of(START, "minecraft:birch_wood", "minecraft:diorite", "minecraft:andesite",
                "minecraft:stone", "minecraft:mossy_cobblestone", END);
        for (boolean creative : List.of(false, true)) {
            assertEquals(expected, generate(START, END, 7, 0, Map.of(), Set.of(), creative));
            assertEquals(expected.reversed(), generate(END, START, 7, 0, Map.of(), Set.of(), creative));
            var variation = generate(START, END, 7, 1, Map.of(), Set.of(), creative);
            assertNotEquals(expected, variation);
            assertEquals(variation, generate(START, END, 7, 1, Map.of(), Set.of(), creative));
        }
    }

    @Test void coloredRampsSpendEveryAvailableSlotOnADistinctShade() {
        String first = "minecraft:light_blue_concrete", last = "minecraft:dark_prismarine";
        for (int steps = 2; steps <= 9; steps++) {
            var ramp = generate(first, last, steps, 0, Map.of(), Set.of(), true);
            assertEquals(first, ramp.getFirst());
            assertEquals(last, ramp.getLast());
            assertEquals(steps, ramp.size());
            assertEquals(steps, ramp.stream().map(Pigments::rgb).distinct().count());
        }
        assertThrows(IllegalArgumentException.class, () -> generate(first, last, 1, 0, Map.of(), Set.of(), true));
        assertThrows(IllegalArgumentException.class, () -> generate(first, last, 10, 0, Map.of(), Set.of(), true));
    }

    @Test void lockedSwatchesKeepTheirExactOrientationAndConstrainBothSides() {
        String pillar = "minecraft:quartz_pillar[axis=z]", middle = "minecraft:basalt[axis=x]";
        var locks = Map.of(3, middle, 6, START);
        for (int seed : List.of(0, 1, 2)) {
            var ramp = generate(pillar, null, 7, seed, locks, Set.of(), true);
            assertEquals(pillar, ramp.getFirst());
            assertEquals(middle, ramp.get(3));
            assertEquals(START, ramp.getLast());
            assertTrue(Pigments.lightness(ramp.get(1)) > Pigments.lightness(ramp.get(2)));
            assertTrue(Pigments.lightness(ramp.get(4)) < Pigments.lightness(ramp.get(5)));
        }
    }

    @Test void survivalAndStockLimitOnlySuggestedMaterialsAndShortagesKeepLocksInPlace() {
        var stock = Set.of("minecraft:stone", "minecraft:diamond_block", "minecraft:smithing_table");
        var ramp = generate(START, END, 7, 0, Map.of(3, "minecraft:diorite"), stock, false);
        assertEquals("minecraft:diorite", ramp.get(3));
        assertEquals(Set.of(START, END, "minecraft:diorite", "minecraft:stone"), Set.copyOf(ramp));
        assertTrue(generate(START, END, 4, 0, Map.of(), stock, true).contains("minecraft:diamond_block"));
        var stairs = generate("minecraft:oak_stairs", null, 9, 0, Map.of(), Set.of(), false);
        assertTrue(stairs.stream().allMatch(id -> Pigments.shape(id) == BrushSettings.Shape.STAIRS));
    }

    @Test void onlyUnmeasuredAndOrientedAnchorsUseTheVisibleSprite() {
        String tile = "mod:tile", end = "minecraft:quartz_pillar[axis=x]";
        var faces = new Pigments.Faces() {
            @Override public Pigments.Tone tone(String id) {
                if (id.equals(tile)) return Pigments.Tone.of(Pigments.rgb(START));
                if (id.equals(end)) return Pigments.Tone.of(Pigments.rgb(END));
                throw new AssertionError("Unexpected sprite request " + id);
            }
        };
        assertEquals(Pigments.lightness(START), PaletteBuilder.lightness(tile, faces));
        assertEquals(Pigments.lightness(END), PaletteBuilder.lightness(end, faces));
        assertEquals(Pigments.lightness(START), PaletteBuilder.lightness(START, faces));
        var fallback = generate(tile, end, 7, 0, Map.of(), Set.of(), true, 1, 1, faces, Scheme.GRADIENT);
        var reference = generate(START, END, 7, 0, Map.of(), Set.of(), true);
        assertEquals(reference.subList(1, 6), fallback.subList(1, 6));
        assertEquals(tile, fallback.getFirst());
        assertEquals(end, fallback.getLast());
    }

    @Test void automaticEndUsesRangeAndColorShiftChangesIntermediateChoices() {
        var narrow = generate(START, null, 7, 0, Map.of(), Set.of(), true, 0, 1, Pigments.CATALOG_FACES, Scheme.GRADIENT);
        var wide = generate(START, null, 7, 0, Map.of(), Set.of(), true, 2, 1, Pigments.CATALOG_FACES, Scheme.GRADIENT);
        assertTrue(Pigments.lightness(narrow.getLast()) > Pigments.lightness(wide.getLast()) + .15);
        var base = generate(START, END, 7, 0, Map.of(), Set.of(), true);
        assertNotEquals(base, generate(START, END, 7, 0, Map.of(), Set.of(), true, 1, 2, Pigments.CATALOG_FACES, Scheme.GRADIENT));
    }
}
