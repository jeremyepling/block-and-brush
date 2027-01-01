package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CubeFrameTest {
    private static final CubeFrame ORIGINAL = new CubeFrame(new BlockPos(7,162,11),new BlockPos(9,164,13));

    @Test void replayPreservesBoundsFillAndReversedClickOrder() {
        var first = new BlockPos(9,162,13);
        var end = new BlockPos(7,164,11);
        var base = CubeFrame.between(first,end);
        assertEquals(ORIGINAL,base);
        var expanded = new CubeFrame(new BlockPos(6,161,10),new BlockPos(10,165,14));
        for (boolean solid : new boolean[]{true,false}) {
            var offsets = expanded.offsets(base,solid);
            var draft = base.adjusted(offsets);
            assertEquals(new CubeFrame.Draft(expanded,solid),draft);
            assertEquals(draft,base.adjusted(offsets));
            assertEquals(new BlockPos(10,161,14),draft.frame().corner(first,end,false));
            assertEquals(new BlockPos(6,165,10),draft.frame().corner(first,end,true));
        }
        assertEquals(new CubeFrame.Draft(base,false),base.adjusted(List.of()));
    }

    @Test void bothSidesCanMovePastTheOriginalLocationTogether() {
        var shifted = ORIGINAL.move(Direction.EAST,5).move(Direction.WEST,5);
        assertEquals(shifted,ORIGINAL.adjusted(shifted.offsets(ORIGINAL,false)).frame());
        assertEquals(shifted.low().getX(),shifted.move(Direction.EAST,-20).high().getX());
    }

    @Test void invalidOrExcessiveDraftsAreRejected() {
        for (var steps : List.of(List.of(new Step("north",1),new Step("north",2)),
                List.of(new Step("solid",1),new Step("solid",1)),List.of(new Step("solid",-1)),
                List.of(new Step("fill",1)),List.of(new Step("up",31)),List.of(new Step("west",3)),
                List.of(new Step("east",30),new Step("up",30),new Step("north",-30)))) {
            assertThrows(IllegalArgumentException.class,() -> ORIGINAL.adjusted(steps));
        }
    }
}
