package net.j40climb.mallet.brush;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PigmentsTest {
    @Test void everyMaterialCanAnchorDistinctAdaptiveMixes() {
        for (String sample : Pigments.catalog()) {
            var small = Pigments.mix(sample, Set.of(), 64);
            var medium = Pigments.mix(sample, Set.of(), 120);
            var large = Pigments.mix(sample, Set.of(), 144);
            assertEquals(sample, large.getFirst());
            assertEquals(5, new HashSet<>(large).size(), sample);
            assertEquals(small, large.subList(0, 3));
            assertEquals(medium, large.subList(0, 4));
            for (int i = 1; i < large.size(); i++) {
                assertTrue(Pigments.distance(sample, large.get(i - 1)) <= Pigments.distance(sample, large.get(i)));
            }
        }
    }

    @Test void swatchesUseMeasuredLightnessAndFilterToRelatedStock() {
        String brick = "minecraft:stone_bricks", light = "minecraft:diorite";
        String dark = "minecraft:cobbled_deepslate", red = "minecraft:red_wool";
        var stock = Set.of(brick, dark, red, light);
        assertEquals(List.of(light, dark), Pigments.suggest(brick, stock));
        assertEquals(List.of(brick), Pigments.mix(brick, Set.of(red)));
        assertTrue(Pigments.suggest("minecraft:blue_wool", Set.of()).contains("minecraft:lapis_block"));
        assertTrue(Pigments.suggest(red, Set.of()).contains("minecraft:red_terracotta"));
        assertFalse(Pigments.similar(red, "minecraft:blue_wool"));
        assertEquals(Pigments.rgb(brick), Pigments.rgb("minecraft:stone_brick_stairs[facing=east]"));
        assertFalse(Pigments.supports("minecraft:air"));
    }
}
