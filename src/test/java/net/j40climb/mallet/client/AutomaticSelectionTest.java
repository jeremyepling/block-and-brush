package net.j40climb.mallet.client;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AutomaticSelectionTest {
    private static final String STONE = "minecraft:stone", DEVICE = "minecraft:dispenser";
    private final Pigments.Faces faces = new Pigments.Faces() {
        @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
            return List.of(STONE, DEVICE, "minecraft:infested_stone");
        }
        @Override public boolean allowAutomatic(String id, Style style) {
            return id.equals(STONE) || id.equals(DEVICE) && style == Style.NATURAL;
        }
        @Override public Pigments.Tone tone(String id) {
            return Pigments.Tone.of(id.equals(DEVICE) ? 0x777777 : 0x787878);
        }
    };

    @Test void oneSwatchAndInventoryFallbackHonorStyleWhileManualChoicesStayAvailable() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(STONE), 13));
        var palette = new BrushPalette(draft);
        palette.inventory = true;
        var stock = Set.of(DEVICE);
        assertFalse(palette.prepareMatches(stock, false, faces));
        assertFalse(palette.shuffle(draft, stock, false, faces));
        assertEquals(List.of(STONE), draft.mix);
        palette.style = Style.NATURAL;
        assertTrue(palette.prepareMatches(stock, false, faces));
        assertTrue(palette.shuffle(draft, stock, false, faces));
        assertEquals(List.of(DEVICE), draft.mix);
        assertTrue(Pigments.suggestions(STONE, Set.of(), BrushSettings.Shape.FULL, true, faces)
                .containsAll(List.of(DEVICE, "minecraft:infested_stone")));
    }

    @Test void creativeShuffleCannotOfferInfestedStoneEvenAtTheExactSameColor() {
        for (var style : Style.values()) {
            var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(STONE), 13));
            var palette = new BrushPalette(draft);
            palette.style = style;
            assertFalse(palette.shuffle(draft, Set.of("minecraft:infested_stone"), true, faces));
        }
    }
}
