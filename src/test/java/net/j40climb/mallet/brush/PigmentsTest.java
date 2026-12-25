package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import net.j40climb.mallet.brush.BrushSettings.Tuning;
import net.j40climb.mallet.brush.Pigments.Group;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PigmentsTest {
    @Test void exactParentsWinAndUnmappedShapesUseOnlyRegisteredParents() {
        var known = Set.of("minecraft:oak_planks", "minecraft:oak", "minecraft:bamboo_mosaic",
                "minecraft:tuff_bricks", "minecraft:cut_copper", "minecraft:purpur_block");
        assertEquals("minecraft:oak_planks", Pigments.colorSource("minecraft:oak_stairs", known::contains));
        assertEquals("minecraft:bamboo_mosaic", Pigments.colorSource("minecraft:bamboo_mosaic_slab", known::contains));
        assertEquals("minecraft:tuff_bricks", Pigments.colorSource("minecraft:tuff_brick_wall", known::contains));
        assertEquals("minecraft:cut_copper", Pigments.colorSource("minecraft:cut_copper_stairs", known::contains));
        assertEquals("minecraft:purpur_block", Pigments.colorSource("minecraft:purpur_slab", known::contains));
        assertEquals("mod:oak_stairs", Pigments.colorSource("mod:oak_stairs", known::contains));
        String rotated = "minecraft:quartz_pillar[axis=x]";
        assertEquals(rotated, Pigments.colorSource(rotated, known::contains));
    }

    @Test void livePickerAcceptsShortRegistryIdsWithoutAServerColorEntry() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, Shape filter) { return List.of("mod:tile"); }
            @Override public Pigments.Tone tone(String choice) { return Pigments.Tone.of(0x757575); }
        };
        assertEquals(List.of("mod:tile"),Pigments.suggestions("minecraft:stone",Set.of(),Shape.ALL,
                false,Group.ALL,faces));
    }

    @Test void eachVisibleFaceIsRankedByItsOwnColorAndUsesTheSameInventoryItem() {
        String pillar = "minecraft:quartz_pillar", end = pillar + "[axis=z]", edge = pillar + "[axis=x]";
        var faces = new Pigments.Faces() {
            @Override public List<String> variants(String item, String sample) {
                return item.equals(pillar) ? List.of(pillar, end, edge) : List.of(item);
            }
            @Override public Pigments.Tone tone(String choice) {
                return Pigments.Tone.of(choice.equals(end) ? 0xff0000 : choice.equals(edge) ? 0x00ff00 : 0x101010);
            }
        };
        var inventory = Set.of(pillar);
        assertEquals(List.of(end), Pigments.suggestions(end, inventory, Shape.ALL, true, Group.SIMILAR, faces));
        assertEquals(List.of(end), Pigments.suggestions(end, inventory, Shape.ALL, true, Group.SHADES, faces));
        assertEquals(List.of(end), Pigments.suggestions(end, inventory, Shape.ALL, true, Group.VALUE, faces));
        assertEquals(List.of(edge, end, pillar), Pigments.suggestions(end, inventory, Shape.ALL, true, Group.ALL, faces));
        assertEquals(List.of("minecraft:stone"),
                Pigments.suggestions(end, Set.of("minecraft:stone"), Shape.ALL, true, Group.ALL, faces));
    }

    @Test void smithingTablesAreEligibleForAutomaticMixes() {
        String table = "minecraft:smithing_table";
        assertTrue(Pigments.paintable(table, false));
        assertFalse(Pigments.supports(table, true));
        assertEquals(List.of(table), Pigments.suggestions("minecraft:stone", Set.of(table), Shape.ALL, false, Group.ALL));
        assertEquals(List.of("minecraft:stone", table), Pigments.mix("minecraft:stone", Set.of(table)));
    }

    @Test void everyCreativeSampleHasFiveDistinctAutomaticColors() {
        for (String sample : Pigments.catalog(true)) {
            for (Group group : Group.values()) {
                var choices = Pigments.suggestions(sample, Set.of(), Shape.ALL, true, group);
                assertEquals(choices.size(), new HashSet<>(choices).size(), group + " " + sample);
                assertTrue(choices.contains(sample), group + " " + sample);
                if (group == Group.SIMILAR) assertEquals(sample, choices.getFirst());
            }
            var mix = Pigments.mix(sample, Set.of(), true);
            assertEquals(sample, mix.getFirst());
            assertEquals(5, mix.size(), sample);
            assertEquals(5, mix.stream().map(Pigments::rgb).distinct().count(), sample);
            assertTrue(Pigments.catalog(true, Shape.ALL).containsAll(mix), sample);
        }
    }

    @Test void pickerClassifiesValueAndColorDifferencesAcrossMaterialsButRespectsStockAndShape() {
        String red = "minecraft:red_wool", oak = "minecraft:oak_planks", blue = "minecraft:blue_wool";
        String clay = "minecraft:red_terracotta", concrete = "minecraft:red_concrete";
        var stock = Set.of(red, oak, blue, clay, concrete, "minecraft:oak_stairs", "minecraft:diamond_block");
        var similar = Pigments.suggestions(red, stock, Shape.ALL, false, Group.SIMILAR);
        assertEquals(Set.of(clay, concrete, red), Set.copyOf(similar));
        assertEquals(red, similar.getFirst());
        var all = Pigments.suggestions(red, stock, Shape.ALL, true, Group.ALL);
        assertEquals(stock, Set.copyOf(all));
        assertEquals(all, Pigments.suggestions(red, stock, Shape.ALL, false, Group.ALL));
        assertEquals(List.of("minecraft:oak_stairs"),
                Pigments.suggestions(oak, stock, Shape.STAIRS, true, Group.SIMILAR));
        assertEquals(Pigments.mix("minecraft:oak_log", Set.of(), true),
                Pigments.mix("minecraft:oak_log[axis=z]", Set.of(), true));
    }

    @Test void similarUsesEightLightnessPointsOnBothSidesOfTheSample() {
        var values = Map.of("stone", .5, "granite", .58, "andesite", .42, "dirt", .419, "sandstone", .581);
        var faces = new Pigments.Faces() {
            @Override public Pigments.Tone tone(String id) {
                return new Pigments.Tone(0, values.get(id.substring("minecraft:".length())), 0, 0);
            }
        };
        var stock = new HashSet<String>();
        values.keySet().forEach(id -> stock.add("minecraft:" + id));
        var visible = Pigments.suggestions("minecraft:stone", stock, Shape.ALL, true, Group.SIMILAR, faces);
        assertEquals(Set.of("minecraft:stone", "minecraft:granite", "minecraft:andesite"), Set.copyOf(visible));
    }

    @Test void redConcreteShadesCrossTheHueBoundaryAndValueReachesOtherColors() {
        String red = "minecraft:red_concrete";
        var shades = Pigments.suggestions(red, Set.of(), Shape.ALL, true, Group.SHADES);
        assertTrue(shades.containsAll(List.of("minecraft:red_nether_bricks", red, "minecraft:pink_wool",
                "minecraft:red_sandstone")), shades.toString());
        assertFalse(shades.contains("minecraft:stone"));
        assertEquals(shades.stream().sorted(Comparator.comparingDouble(Pigments::lightness)).toList(), shades);
        var neutral = Pigments.suggestions("minecraft:stone", Set.of(), Shape.ALL, true, Group.SHADES);
        assertTrue(neutral.containsAll(List.of("minecraft:white_wool", "minecraft:black_wool")));
        assertFalse(neutral.contains(red));
        var value = Pigments.suggestions(red, Set.of(), Shape.ALL, true, Group.VALUE);
        assertTrue(value.stream().allMatch(id -> Math.abs(Pigments.lightness(red) - Pigments.lightness(id)) <= .05));
        assertTrue(value.stream().anyMatch(id -> !shades.contains(id) && Pigments.distance(id, red) > .13));
        var all = Pigments.suggestions(red, Set.of(), Shape.ALL, true, Group.ALL);
        assertEquals(Pigments.catalog(true, Shape.ALL).stream()
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()).toList(), all);
    }

    @Test void similarRanksByVisibleColorRegardlessOfBlockName() {
        var stock = Set.of("minecraft:cobblestone", "minecraft:andesite");
        var faces = new Pigments.Faces() {
            @Override public Pigments.Tone tone(String id) {
                double light = switch (id) {
                    case "minecraft:cobblestone" -> .501;
                    case "minecraft:andesite" -> .51;
                    default -> .5;
                };
                return new Pigments.Tone(0, light, 0, 0);
            }
        };
        assertEquals(List.of("minecraft:cobblestone", "minecraft:andesite"),
                Pigments.suggestions("minecraft:stone", stock, Shape.FULL, false, Group.SIMILAR, faces));
    }

    @Test void curatedColorReferencesKeepTheirExistingSwatchOrder() {
        for (String id : List.of("minecraft:amethyst_block", "minecraft:purpur_block", "minecraft:tuff_bricks")) {
            assertTrue(Pigments.catalog(true).contains(id));
            assertFalse(Pigments.catalog(false).contains(id));
            assertFalse(Pigments.supports(id));
        }
        for (String id : List.of("minecraft:gravel", "minecraft:chest", "minecraft:diamond_ore", "minecraft:bedrock"))
            assertFalse(Pigments.supports(id, true));
        assertEquals(Pigments.mix("minecraft:stone_brick_stairs", Set.of(), true),
                Pigments.mix("minecraft:stone_brick_stairs[facing=east]", Set.of(), true));
    }

    @Test void curatedShapeReferencesUseExactItems() {
        var all = Pigments.catalog(false, Shape.ALL);
        for (String path : List.of("oak_log", "stripped_birch_wood", "crimson_stem", "warped_hyphae",
                "mangrove_leaves", "flowering_azalea_leaves", "oak_fence", "stone_brick_wall",
                "spruce_stairs", "smooth_stone_slab")) {
            String id = "minecraft:" + path;
            assertTrue(Pigments.paintable(id, false), id);
            assertTrue(all.contains(id));
            assertFalse(Pigments.supports(id));
            assertTrue(Pigments.catalog(false, Pigments.shape(id)).contains(id));
        }
        assertTrue(Pigments.paintable("minecraft:diamond_block", false));
        for (String path : List.of("oak_fence_gate", "fake_leaves", "oak_slab[type=double]", "oak_wall",
                "stone_fence", "cracked_stone_brick_wall", "gold_block_stairs")) {
            assertFalse(Pigments.paintable("minecraft:" + path, true));
        }
    }

    @Test void leavesShareTheFullBlockPaletteInBothDirections() {
        String leaves = "minecraft:oak_leaves", stone = "minecraft:stone";
        var stock = Set.of(leaves, stone, "minecraft:oak_slab");
        for (var anchor : List.of(leaves, stone)) {
            assertEquals(Set.of(leaves, stone), Set.copyOf(Pigments.suggestions(anchor, stock, Shape.FULL, true, Group.ALL)));
            assertEquals(Set.of(leaves, stone), Set.copyOf(Pigments.mix(anchor, stock)));
        }
    }

    @Test void sampledTextureMixAndStockRespectTheExactShape() {
        for (Shape shape : Shape.values()) {
            if (shape == Shape.ALL || shape == Shape.FULL) continue;
            for (String id : Pigments.catalog(false, shape)) {
                var mix = Pigments.mix(id, Set.of());
                assertEquals(id, mix.getFirst());
                assertEquals(5, new HashSet<>(mix).size(), id);
                assertTrue(mix.stream().allMatch(swatch -> Pigments.paletteShape(swatch) == Pigments.paletteShape(id)));
            }
        }
        assertEquals(List.of("minecraft:oak_fence", "minecraft:spruce_fence"),
                Pigments.mix("minecraft:oak_fence[north=true]",
                        Set.of("minecraft:spruce_fence", "minecraft:oak_planks")));
        assertEquals(List.of("minecraft:oak_log", "minecraft:brown_wool"),
                Pigments.mix("minecraft:oak_log[axis=z]", Set.of("minecraft:brown_wool")));
        assertEquals(List.of("minecraft:brown_wool", "minecraft:oak_log"),
                Pigments.mix("minecraft:brown_wool", Set.of("minecraft:oak_log")));
    }

    @Test void remixUsesFiveColorsAndKeepsPatternAndSeed() {
        var sample = List.of("minecraft:amethyst_block");
        var treatment = new BrushSettings("weather", "runoff", sample, true, 60, 4, 5, 8792, Tuning.DEFAULT);
        var remixed = treatment.resample(true);
        assertEquals(sample.getFirst(), remixed.mix().getFirst());
        assertEquals(5, remixed.mix().size());
        assertEquals(treatment.withMix(remixed.mix()), remixed);
        assertEquals(remixed, remixed.resample(true));
    }

    @Test void everySurvivalMaterialCanAnchorFiveDistinctColors() {
        for (String sample : Pigments.catalog()) {
            var mix = Pigments.mix(sample, Set.of());
            assertEquals(sample, mix.getFirst());
            assertEquals(5, mix.size(), sample);
            assertEquals(5, mix.stream().map(Pigments::rgb).distinct().count(), sample);
        }
    }

    @Test void rangeAndVariationChangeAutomaticPalettesIndependently() {
        String base = "minecraft:stone";
        var quiet = Pigments.mix(base, Set.of(), true, new Tuning(70,0,0,false), false);
        var wide = Pigments.mix(base, Set.of(), true, new Tuning(70,2,0,false), false);
        var varied = Pigments.mix(base, Set.of(), true, new Tuning(70,0,2,false), false);
        assertTrue(span(wide) > span(quiet) + .1);
        assertNotEquals(quiet, varied);
        assertEquals(base, varied.getFirst());
    }

    private static double span(List<String> mix) {
        var levels = mix.stream().mapToDouble(Pigments::lightness).summaryStatistics();
        return levels.getMax() - levels.getMin();
    }

    @Test void automaticGradientKeepsAnchorAndEvenLightnessStepsNearBothLimits() {
        for (String sample : List.of("minecraft:stone", "minecraft:white_wool", "minecraft:black_wool")) {
            var mix = Pigments.mix(sample, Set.of(), true, Tuning.DEFAULT, true);
            assertEquals(sample, mix.getFirst());
            var ramp = Pigments.orderedGradient(BrushSettings.defaults("gradient", mix, 11));
            assertEquals(5, ramp.size());
            for (int i = 1; i < ramp.size(); i++)
                assertEquals(.08, Pigments.lightness(ramp.get(i)) - Pigments.lightness(ramp.get(i-1)), .045, sample);
        }
    }

    @Test void variantsUseMeasuredLightnessAndUnsupportedItemsCannotAnchorAMix() {
        String brick = "minecraft:stone_bricks";
        assertTrue(Pigments.mix("minecraft:air", Set.of()).isEmpty());
        assertEquals(Pigments.rgb(brick), Pigments.rgb("minecraft:stone_brick_stairs[facing=east]"));
        assertFalse(Pigments.supports("minecraft:air"));
    }
}
