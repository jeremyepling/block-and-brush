package net.j40climb.mallet.client;

import net.j40climb.mallet.RectangleFrame;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.client.RectangleEditor.Handle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RectangleEditorTest {
    @Test void renderedHandlesSelectTheSameControlEvenOnThinStrips() {
        for (var face : Direction.values()) {
            var plane = new RectanglePlane(new BlockPos(-10,65,-7),face);
            for (int w : new int[]{1,2,3,10}) for (int h : new int[]{1,2,3,10}) {
                var end = plane.first().relative(plane.u(),w-1).relative(plane.v(),h-1);
                var frame = RectangleFrame.between(plane,end);
                for (var handle : Handle.values()) {
                    var hit = plane.point(handle.x(frame),handle.y(frame),frame.depth());
                    assertEquals(handle,Handle.at(frame,hit));
                }
            }
        }
    }

    @Test void edgesCornersAndCenterMoveDistinctPartsOfTheFrame() {
        var p = new RectanglePlane(new BlockPos(7,162,11),Direction.NORTH);
        var f = RectangleFrame.between(p,new BlockPos(9,164,11));
        assertEquals(new RectangleFrame(p,7,10,162,164,11),Handle.E.nudge(f,1));
        assertEquals(new RectangleFrame(p,7,10,162,165,11),Handle.NE.nudge(f,1));
        assertEquals(new RectangleFrame(p,7,9,162,164,10),Handle.CENTER.nudge(f,1));
        assertEquals(new RectangleFrame(p,7,7,162,162,11),Handle.NE.nudge(f,-5));
        assertNull(Handle.at(f,p.point(11,163.5,11)));
    }
}
