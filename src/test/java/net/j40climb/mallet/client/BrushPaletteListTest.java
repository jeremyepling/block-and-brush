package net.j40climb.mallet.client;

import java.util.List;
import java.util.stream.IntStream;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.BrushPreset;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushPaletteListTest {
    private final BrushPaletteList list = new BrushPaletteList();
    private final List<BrushPreset> entries = IntStream.range(0, 12)
            .mapToObj(i -> BrushSettings.defaults("paint", List.of("minecraft:stone"), i)).map(BrushPreset::new).toList();

    @Test
    void wheelMovesWindowAndNeverSelectsAnotherPalette() {
        list.update(entries);
        list.select(2);
        list.confirming = true;
        list.scroll(-0.5);
        assertEquals(0, list.first());
        list.scroll(-0.5);
        assertEquals(1, list.first());
        assertEquals(6, list.end());
        assertFalse(list.confirming);
        assertSame(entries.get(2), list.visibleSelection());
        list.scroll(-2);
        assertNull(list.visibleSelection());
        list.scroll(1);
        assertSame(entries.get(2), list.visibleSelection());
        list.open();
        assertSame(entries.getFirst(), list.visibleSelection());
    }

    @Test
    void draggingStopsAtBothEndsAndDeletionKeepsTheLastPageFull() {
        list.update(entries);
        list.drag(1000);
        assertEquals(7, list.first());
        assertEquals(12, list.end());
        assertEquals(BrushPaletteList.TOP + BrushPaletteList.HEIGHT, list.thumbTop() + list.thumbHeight());
        list.select(11);
        list.update(entries.subList(0, 11));
        assertEquals(6, list.first());
        assertSame(entries.get(10), list.visibleSelection());
        list.drag(-100);
        assertEquals(0, list.first());
        list.update(List.of());
        assertNull(list.visibleSelection());
        list.drag(100);
        assertEquals(0, list.first());
    }

    @Test
    void savesSelectNewestAndDuplicateCheckIncludesSettingsAndPins() {
        list.update(entries.subList(1, 12));
        list.select(4);
        list.scroll(-3);
        list.update(entries);
        assertSame(entries.getFirst(), list.visibleSelection());
        assertEquals(0, list.first());
        var entry = entries.getFirst();
        var palette = BrushPalette.restore(entry, false);
        assertTrue(list.contains(new BrushPreset(entry.settings(),palette.controls())));
        palette.toggle(0);
        assertFalse(list.contains(new BrushPreset(entry.settings(),palette.controls())));
    }
}
