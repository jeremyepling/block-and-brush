package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.client.MalletMeasure.Run;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletRulerTest {
    @Test void guideContrastUsesMaterialAndLightAtTheExposedFace() {
        assertEquals(0xad03322f, MalletRuler.guideColor(0xffffff, 15));
        assertEquals(0xad03322f, MalletRuler.guideColor(0x56ffc2, 15));
        assertEquals(0xada4ffdc, MalletRuler.guideColor(0x191919, 15));
        assertEquals(0xada4ffdc, MalletRuler.guideColor(0x167e86, 15));
        assertEquals(0xada4ffdc, MalletRuler.guideColor(0xffffff, 4));
    }

    @Test void aStationaryRunRecolorsOnlyTheGuidesWhenItsBrightnessChanges() {
        var ruler = new MalletRuler();
        var row = List.of(new Run(Axis.X, BlockPos.ZERO, BlockPos.ZERO.east(5)));
        var cut = List.of(new Line(0, 0, 0, 1, 1, 0, MalletGhost.CUT));
        ruler.aim(row, MalletRuler.guideColor(0xffffff, 15));
        var day = ruler.overlay(cut);
        ruler.aim(row, MalletRuler.guideColor(0xffffff, 4));
        var night = ruler.overlay(cut);
        assertSame(cut.getFirst(), day.getFirst());
        assertSame(cut.getFirst(), night.getFirst());
        assertEquals(5, day.size());
        assertEquals(day.size(), night.size());
        for (int i = 1; i < day.size(); i++) {
            var line = day.get(i);
            assertEquals(MalletRuler.DARK_TEAL, line.color());
            assertEquals(new Line(line.x1(), line.y1(), line.z1(), line.x2(), line.y2(), line.z2(),
                    MalletRuler.PALE_MINT), night.get(i));
        }
        ruler.aim(row, MalletRuler.guideColor(0xffffff, 3));
        assertSame(night, ruler.overlay(cut));
    }

    @Test void anEvenRunHasOneTickOnTheSeamOfEachSideIndependentOfTheOffer() {
        var ruler = new MalletRuler();
        var start = new BlockPos(10, 64, -3);
        var row = List.of(new Run(Axis.X, start, start.east(5)));
        ruler.aim(row, MalletRuler.PALE_MINT);
        var alone = ruler.overlay(List.of());
        assertEquals(4, alone.size());
        assertTrue(alone.stream().allMatch(line -> line.color() == MalletRuler.PALE_MINT));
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
        ruler.aim(row, MalletRuler.PALE_MINT);
        assertSame(combined, ruler.overlay(cut));
        ruler.aim(List.of(), MalletRuler.PALE_MINT);
        assertSame(cut, ruler.overlay(cut));
        assertEquals(MalletMeasure.NONE, ruler.measure());
    }

    @Test void aimingAtACornerSpansBothWallsAndTheFloorThroughTheirCenters() {
        var ruler = new MalletRuler();
        var pos = BlockPos.ZERO;
        ruler.aim(List.of(new Run(Axis.X, pos, pos.east(10)), new Run(Axis.Y, pos, pos.above(5)),
                new Run(Axis.Z, pos, pos.south(6))), MalletRuler.DARK_TEAL);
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
        var expected = new Line(x, y, z, u, v, w, MalletRuler.DARK_TEAL);
        var reverse = new Line(u, v, w, x, y, z, MalletRuler.DARK_TEAL);
        assertTrue(guides.contains(expected) || guides.contains(reverse), expected::toString);
    }
}
