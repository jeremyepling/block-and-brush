package net.j40climb.mallet.brush;

import java.util.List;
import java.util.stream.IntStream;
import net.j40climb.mallet.brush.Pigments.Tone;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorMatchTest {
    private static final Tone BASE = new Tone(0, .5, 0, 0);

    @Test void denseNeighborhoodKeepsAllNearTiesAndExcludesTheDistantTail() {
        var ids = IntStream.range(0, 42).mapToObj(Integer::toString).toList();
        var pool = ColorMatch.neighborhood(ids, BASE, id -> {
            int i = Integer.parseInt(id);
            return new Tone(i, .5 + (i < 41 ? i / 1100.0 : .2), 0, 0);
        }, 8);
        assertEquals(ids.subList(0, 41), pool);
    }

    @Test void duplicateFacesCannotShrinkASparseNeighborhood() {
        var ids = List.of("a", "b", "c", "d", "far");
        var pool = ColorMatch.neighborhood(ids, BASE, id -> switch (id) {
            case "a", "b" -> new Tone(1, .51, 0, 0);
            case "c", "d" -> new Tone(2, .59, 0, 0);
            default -> new Tone(3, .72, 0, 0);
        }, 2);
        assertEquals(ids.subList(0, 4), pool);
    }
}
