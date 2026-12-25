package net.j40climb.mallet.client;

import java.util.List;
import java.util.stream.IntStream;
import net.j40climb.mallet.client.BrushPalette.Suggestion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushRowsTest {
    private static final List<Suggestion> OPTIONS = IntStream.range(0, BrushChoices.COUNT)
            .mapToObj(i -> new Suggestion(i, List.of("color" + i))).toList();

    @Test void aNewSampleUsesFiveEvenAfterEditingOneSwatchOnTheSameSelection() {
        var rows = new BrushRows();
        var palette = new BrushPalette("red");
        palette.steps = 2;
        palette.colors = List.of("red");
        rows.rememberSize(palette);
        assertEquals(2, rows.openingSize(List.of("red")));
        assertEquals(5, rows.openingSize(List.of("blue", "navy", "lapis")));
        assertEquals(7, rows.openingSize(OPTIONS.stream().map(s -> s.colors().getFirst()).toList()));
    }

    @Test void sparseStockAndEmptyInventoryKeepTheExactSlotsAndDoNotDuplicateLockedChoices() {
        var rows = new BrushRows();
        rows.toggle(0, OPTIONS.getFirst());
        rows.toggle(6, OPTIONS.getLast());
        var current = OPTIONS.get(2);
        var sparse = rows.arrange(current, 0, List.of(OPTIONS.getLast(), current, OPTIONS.get(3))).rows();
        assertEquals(OPTIONS.getFirst(), sparse.getFirst());
        assertEquals(current, sparse.get(1));
        assertEquals(OPTIONS.get(3), sparse.get(2));
        assertTrue(sparse.get(3).colors().isEmpty());
        assertEquals(OPTIONS.getLast(), sparse.get(6));
        var empty = rows.arrange(current, 0, List.of()).rows();
        assertEquals(current, empty.get(1));
        assertEquals(OPTIONS.getLast(), empty.get(6));
        assertEquals(6, rows.active(0, OPTIONS.getLast().colors()));
    }

    @Test void lockingAllSevenDisablesShuffleAndUnlockingOneAllowsEditingACopy() {
        var palette = new BrushPalette("red");
        var rows = palette.rows;
        for (int i = 0; i < OPTIONS.size(); i++) rows.toggle(i, OPTIONS.get(i));
        palette.choices = rows.arrange(OPTIONS.getFirst(), 0, List.of());
        assertTrue(rows.full());
        assertEquals(OPTIONS, palette.choices.rows());
        assertFalse(palette.canShuffleRows());
        rows.toggle(4, OPTIONS.get(4));
        assertTrue(palette.canShuffleRows());
        var edit = new Suggestion(8, List.of("pink", "red"));
        var result = rows.arrange(edit, 0, OPTIONS).rows();
        assertEquals(edit, result.get(4));
        for (int i = 0; i < OPTIONS.size(); i++) if (i != 4) assertEquals(OPTIONS.get(i), result.get(i));
    }
}
