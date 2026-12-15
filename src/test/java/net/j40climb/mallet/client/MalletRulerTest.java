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
        assertEquals(8, alone.size());
        assertTrue(alone.subList(0, 4).stream().allMatch(line -> line.color() == MalletRuler.TICK_BORDER));
        var ticks = alone.subList(4, 8);
        assertTrue(ticks.stream().allMatch(line -> line.color() == 0xff56ffc2));
        assertTrue(alone.stream().allMatch(line -> line.x1() == 13 && line.x2() == 13));
        for (var tick : ticks) {
            assertEquals(1.0 / 3, Math.abs(tick.y2() - tick.y1()) + Math.abs(tick.z2() - tick.z1()), 1e-9);
            if (tick.z1() == tick.z2()) {
                assertEquals(64.5, (tick.y1() + tick.y2()) / 2);
                assertEquals(.5 + 2 * OutlineEdges.PAD, Math.abs(tick.z1() + 2.5), 1e-9);
            } else {
                assertEquals(-2.5, (tick.z1() + tick.z2()) / 2);
                assertEquals(.5 + 2 * OutlineEdges.PAD, Math.abs(tick.y1() - 64.5), 1e-9);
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

    @Test void oddRunsCrossAtTheFaceCenterAndExpireTogether() {
        var ruler = new MalletRuler();
        var pos = BlockPos.ZERO;
        ruler.aim(List.of(new Run(Axis.X, pos.west(), pos.east()), new Run(Axis.Y, pos.below(), pos.above()),
                new Run(Axis.Z, pos.north(2), pos.south(2))));
        assertEquals(3, ruler.measure().runs().size());
        var lines = ruler.overlay(List.of());
        assertEquals(24, lines.size());
        assertTrue(lines.subList(0, 12).stream().allMatch(line -> line.color() == MalletRuler.TICK_BORDER));
        var ticks = lines.subList(12, 24);
        assertTrue(ticks.stream().allMatch(line -> line.color() == MalletRuler.CENTER));
        for (var axis : Axis.values()) {
            for (int sign : List.of(-1, 1)) {
                var face = ticks.stream().filter(line ->
                        sign * (axis.choose(line.x1(), line.y1(), line.z1()) - .5) > .5).toList();
                assertEquals(2, face.size());
                for (var tangent : Axis.values()) {
                    if (tangent == axis) continue;
                    assertEquals(1, face.stream().filter(line ->
                            tangent.choose(line.x1(), line.y1(), line.z1()) != tangent.choose(line.x2(), line.y2(), line.z2())).count());
                    for (var line : face)
                        assertEquals(.5, tangent.choose(line.x1() + line.x2(), line.y1() + line.y2(), line.z1() + line.z2()) / 2, 1e-9);
                }
            }
        }
        ruler.clear();
        assertEquals(MalletMeasure.NONE, ruler.measure());
        assertTrue(ruler.overlay(List.of()).isEmpty());
    }
}
