package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.client.MalletMeasure.Run;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletRulerTest {
    @Test void anEvenRunHasOneTickOnTheSeamOfEachSideIndependentOfTheOffer() {
        var ruler = new MalletRuler();
        var start = new BlockPos(10, 64, -3);
        var row = List.of(new Run(Axis.X, start, start.east(5)));
        ruler.aim(row);
        var alone = ruler.overlay(List.of());
        assertEquals(4, alone.size());
        assertEquals(0xff56ffc2, MalletRuler.CENTER);
        assertTrue(alone.stream().allMatch(line -> line.color() == 0x8256ffc2));
        assertTrue(alone.stream().allMatch(line -> line.x1() == 13 && line.x2() == 13));
        for (var tick : alone) {
            assertEquals(1, Math.abs(tick.y2() - tick.y1()) + Math.abs(tick.z2() - tick.z1()), 1e-9);
            if (tick.z1() == tick.z2()) {
                assertEquals(64.5, (tick.y1() + tick.y2()) / 2);
                assertEquals(.5 + OutlineEdges.PAD, Math.abs(tick.z1() + 2.5), 1e-9);
            } else {
                assertEquals(-2.5, (tick.z1() + tick.z2()) / 2);
                assertEquals(.5 + OutlineEdges.PAD, Math.abs(tick.y1() - 64.5), 1e-9);
            }
        }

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

    @Test void aimingAtACornerSpansBothWallsAndTheFloorThroughTheirCenters() {
        var ruler = new MalletRuler();
        var pos = BlockPos.ZERO;
        ruler.aim(List.of(new Run(Axis.X, pos, pos.east(10)), new Run(Axis.Y, pos, pos.above(5)),
                new Run(Axis.Z, pos, pos.south(6))));
        assertEquals(3, ruler.measure().runs().size());
        var guides = ruler.overlay(List.of());
        assertEquals(12, guides.size());
        for (double face : List.of(.5 - (.5 + OutlineEdges.PAD), .5 + (.5 + OutlineEdges.PAD))) {
            assertGuide(guides, 0, 3, face, 11, 3, face);
            assertGuide(guides, 5.5, 0, face, 5.5, 6, face);
            assertGuide(guides, face, 3, 0, face, 3, 7);
            assertGuide(guides, face, 0, 3.5, face, 6, 3.5);
            assertGuide(guides, 0, face, 3.5, 11, face, 3.5);
            assertGuide(guides, 5.5, face, 0, 5.5, face, 7);
        }
        ruler.clear();
        assertEquals(MalletMeasure.NONE, ruler.measure());
        assertTrue(ruler.overlay(List.of()).isEmpty());
    }

    private static void assertGuide(List<Line> guides, double x, double y, double z, double u, double v, double w) {
        var expected = new Line(x, y, z, u, v, w, 0x8256ffc2);
        var reverse = new Line(u, v, w, x, y, z, 0x8256ffc2);
        assertTrue(guides.contains(expected) || guides.contains(reverse), expected::toString);
    }
}
