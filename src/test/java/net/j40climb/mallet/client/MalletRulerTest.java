package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.client.MalletMeasure.Run;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletRulerTest {
    @Test void centerMarkersAreIndependentOfTheOfferAndKeepTheEvenSeam() {
        var ruler = new MalletRuler();
        var start = new BlockPos(10, 64, -3);
        var row = List.of(new Run(Axis.X, start, start.east(5)));
        ruler.aim(row);
        var alone = ruler.overlay(List.of());
        assertEquals(24, alone.size());
        assertTrue(alone.stream().allMatch(line -> line.color() == 0xffffeb35));
        assertTrue(alone.stream().allMatch(line -> line.x1() >= 12 - OutlineEdges.PAD
                && line.x2() <= 14 + OutlineEdges.PAD));
        assertTrue(alone.stream().anyMatch(line -> line.x1() == line.x2() && Math.abs(line.x1() - 13) < .01));

        var cut = List.of(new Line(10, 64, -3, 11, 65, -3, MalletGhost.CUT));
        var combined = ruler.overlay(cut);
        assertEquals(cut.getFirst(), combined.getFirst());
        assertEquals(alone, combined.subList(1, combined.size()));
        ruler.aim(row);
        assertSame(combined, ruler.overlay(cut));
        ruler.aim(List.of());
        assertSame(cut, ruler.overlay(cut));
        assertEquals(MalletMeasure.NONE, ruler.measure());
    }

    @Test void crossingRunsDrawTheirSharedMiddleOnlyOnceAndExpireTogether() {
        var ruler = new MalletRuler();
        var pos = BlockPos.ZERO;
        ruler.aim(List.of(new Run(Axis.X, pos.west(), pos.east()), new Run(Axis.Z, pos.north(2), pos.south(2))));
        assertEquals(2, ruler.measure().runs().size());
        assertEquals(12, ruler.overlay(List.of()).size());
        ruler.clear();
        assertEquals(MalletMeasure.NONE, ruler.measure());
        assertTrue(ruler.overlay(List.of()).isEmpty());
    }
}
