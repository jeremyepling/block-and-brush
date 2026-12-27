package net.j40climb.mallet.brush;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WeatherPaletteTest {
    private static final String STONE = "minecraft:stone";

    @Test void userFacingStyleCyclesArePatternSpecific() {
        assertEquals(List.of(Style.DARK, Style.DEEP), Style.options("shadow"));
        assertEquals(List.of(Style.MOSS, Style.EARTH), Style.options("ground"));
        assertEquals(List.of(Style.DARK, Style.LIGHT, Style.MOSS), Style.options("runoff"));
        assertEquals(List.of(Style.DARK, Style.LIGHT, Style.VALUE), Style.options("vertical"));
        assertEquals(Style.options("vertical"), Style.options("horizontal"));
        for (String pattern : BrushSettings.PATTERNS) {
            Style current = Style.initial(pattern);
            for (Style expected : Style.options(pattern)) {
                assertEquals(expected, current);
                current = current.next(pattern);
            }
            assertEquals(Style.initial(pattern), current);
        }
    }

    @Test void highlightsAndShadowsProgressInOrderAcrossShuffles() {
        for (var style : List.of(Style.DARK, Style.DEEP, Style.LIGHT)) {
            var roll = PaletteBuilder.anchored(5, Map.of(0, STONE), Set.of(), true, Pigments.CATALOG_FACES, style);
            for (int seed = 0; seed < 20; seed++) {
                var colors = roll.apply(seed);
                assertEquals(STONE, colors.getFirst());
                assertEquals(5, colors.size());
                for (int i = 1; i < colors.size(); i++) {
                    double step = Pigments.lightness(colors.get(i)) - Pigments.lightness(colors.get(i - 1));
                    assertTrue(style == Style.LIGHT ? step > 0 : step < 0, colors.toString());
                }
            }
        }
    }

    @Test void scarceStockCannotReverseAShadowOrMoveAnExplicitStop() {
        var available = Set.of("minecraft:white_wool", "minecraft:calcite");
        var roll = PaletteBuilder.anchored(5, Map.of(0, STONE), available, false, Pigments.CATALOG_FACES, Style.DARK);
        assertEquals(List.of(STONE), roll.apply(0));
        for (var style : Style.values()) {
            var pinned = PaletteBuilder.anchored(5, Map.of(0, STONE, 4, "minecraft:calcite"), Set.of(),
                    true, Pigments.CATALOG_FACES, style).apply(0);
            assertEquals(STONE, pinned.getFirst());
            assertEquals("minecraft:calcite", pinned.getLast());
        }
    }

    @Test void explicitEndpointsOverrideEveryAutomaticWeatherTarget() {
        var pins = Map.of(0, "minecraft:birch_planks", 6, "minecraft:dark_oak_wood");
        var normal = PaletteBuilder.anchored(7, pins, Set.of(), true, Pigments.CATALOG_FACES, Style.SUBTLE);
        for (Style style : Style.values()) {
            if (!style.directional()) continue;
            var weather = PaletteBuilder.anchored(7, pins, Set.of(), true, Pigments.CATALOG_FACES, style);
            for (int seed = 0; seed <= 16; seed++) assertEquals(normal.apply(seed), weather.apply(seed));
        }
    }

    @Test void earthPrefersScatteredGrainAtTheSameColor() {
        var faces = new Pigments.Faces() {
            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
                return List.of("flat", "striped", "grain");
            }
            @Override public Pigments.Tone tone(String id) {
                return id.equals(STONE) ? Pigments.Tone.of(0x808080) : Pigments.Tone.of(0x83583a);
            }
            @Override public Pigments.Texture texture(String id) {
                return switch (id) {
                    case "grain" -> new Pigments.Texture(.06, .01, .09, .02, .5);
                    case "striped" -> new Pigments.Texture(.06, .01, .09, .9, .5);
                    default -> Pigments.Texture.NONE;
                };
            }
        };
        var earth = PaletteBuilder.anchored(2, Map.of(0, STONE), Set.of(), true, faces, Style.EARTH);
        assertEquals(List.of(STONE, "grain"), earth.apply(0));
    }

    @Test void mushroomExteriorsAreOrdinarySwatches() {
        for (String name : List.of("brown_mushroom_block", "red_mushroom_block", "mushroom_stem")) {
            String id = "minecraft:" + name;
            assertTrue(Pigments.paintable(id, false));
            assertFalse(Pigments.log(id));
            assertEquals(List.of(id), Pigments.CATALOG_FACES.automaticVariants(id, STONE));
        }
    }
}
