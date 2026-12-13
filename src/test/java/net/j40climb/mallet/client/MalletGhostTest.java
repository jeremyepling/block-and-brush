package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletGhostTest {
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
