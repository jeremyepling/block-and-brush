package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletGhostTest {
    @Test void extrusionArrowFollowsTheFaceBeyondPlacementsAndStaysOnTheSourceForCarving() {
        var source = new BlockPos(-3,64,5);
        for (var normal : Direction.values()) {
            var outer = source.relative(normal,3);
            for (int distance : new int[]{0,3,-2}) {
                var lines = new ArrayList<WorkshopTarget.Line>();
                MalletGhost.extrusionArrow(lines,source,normal,distance,Set.of(outer));
                var shaft = lines.getFirst();
                var face = distance > 0 ? outer : source;
                assertEquals(face.getX() + .5 + .51 * normal.getStepX(),shaft.x1(),1e-6);
                assertEquals(face.getY() + .5 + .51 * normal.getStepY(),shaft.y1(),1e-6);
                assertEquals(face.getZ() + .5 + .51 * normal.getStepZ(),shaft.z1(),1e-6);
                assertEquals(normal.getStepX(),shaft.x2()-shaft.x1(),1e-6);
                assertEquals(normal.getStepY(),shaft.y2()-shaft.y1(),1e-6);
                assertEquals(normal.getStepZ(),shaft.z2()-shaft.z1(),1e-6);
                assertEquals(5,lines.stream().distinct().count());
                assertEquals(distance < 0 ? WheelPalette.HONEY : 0xff38f5ff,shaft.color());
            }
        }
    }

    @Test void crossesCoverOnlyExposedFaces() {
        var lines = new ArrayList<WorkshopTarget.Line>();
        MalletGhost.crosses(lines, Set.of(BlockPos.ZERO, BlockPos.ZERO.above()));
        assertEquals(20, lines.size());
        for (var line : lines) {
            assertEquals(0xffff3030, line.color());
            assertFalse(line.y1() == line.y2() && Math.abs(line.y1() - 1) < .01);
            assertEquals(2, (line.x1() != line.x2() ? 1 : 0)
                    + (line.y1() != line.y2() ? 1 : 0) + (line.z1() != line.z2() ? 1 : 0));
        }
        assertEquals(20, lines.stream().distinct().count());
    }
}
