package net.j40climb.mallet.client;

import net.j40climb.mallet.CubeFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CubeDragTest {
    private static final CubeFrame BOX = new CubeFrame(new BlockPos(7,162,11),new BlockPos(9,164,13));
    private static final Vec3 EYE = new Vec3(7.5,162.62,6.5);
    private static final Vec3 RIGHT = new Vec3(-1,0,0), UP = new Vec3(0,1,0);

    @Test void nearestFaceAndEachOfItsEdgesAreSelectableFromAllSixDirections() {
        var center = new Vec3(8.5,163.5,12.5);
        for (var side : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(side.getNormal());
            var eye = center.add(normal.scale(6));
            var face = CubeDrag.pick(BOX,eye,center.subtract(eye));
            assertEquals(new CubeFrame.Handle(side,null),face.handle());
            assertEquals(BOX.boundary(side),face.point().get(side.getAxis()),1e-6);
            for (var adjacent : Direction.values()) {
                if (adjacent.getAxis() == side.getAxis()) continue;
                var edge = face.point().add(Vec3.atLowerCornerOf(adjacent.getNormal()).scale(1.4));
                var pick = CubeDrag.pick(BOX,eye,edge.subtract(eye));
                assertEquals(new CubeFrame.Handle(side,adjacent),pick.handle());
                assertEquals(RectangleCursor.BOTH,pick.direction(eye,RIGHT,UP));
            }
            assertNull(CubeDrag.pick(BOX,eye,normal));
            assertNull(CubeDrag.pick(BOX,eye.add(normal.scale(40)),normal.scale(-1)));
        }
    }

    @Test void northFaceUsesVerticalMotionAndEdgeControlsTwoSidesFromOneFixedOrigin() {
        var face = CubeDrag.pick(BOX,EYE,new Vec3(8.5,163.5,11).subtract(EYE));
        assertEquals(2,face.direction(EYE,RIGHT,UP));
        var first = face.resize(BOX,EYE,EYE,new Vec3(8.5,164.5,11).subtract(EYE),RIGHT,UP);
        assertEquals(new CubeFrame(BOX.low().north(),BOX.high()),first);
        var edge = CubeDrag.pick(first,EYE,new Vec3(9.95,163.5,10).subtract(EYE));
        assertEquals(new CubeFrame.Handle(Direction.NORTH,Direction.EAST),edge.handle());
        var look = new Vec3(10.95,164.5,10).subtract(EYE);
        assertEquals(new CubeFrame(BOX.low().north(2),BOX.high().east()),edge.resize(first,EYE,EYE,look,RIGHT,UP));
        assertEquals(first,edge.resize(first,EYE,EYE,edge.point().subtract(EYE),RIGHT,UP));
        assertNull(edge.resize(first,EYE,EYE,RIGHT,RIGHT,UP));
    }

    @Test void aSingleCellSupportsBothFaceAndEdgeNudgesWithoutInvertingBounds() {
        var editor = new CubeEditor(null);
        var one = new CubeFrame(BOX.low(),BOX.low());
        editor.lock(one);
        var edge = new CubeFrame.Handle(Direction.DOWN,Direction.EAST);
        assertEquals(one,editor.nudge(edge,-1));
        assertEquals(new CubeFrame(one.low().below(),one.high().east()),editor.nudge(edge,1));
        assertEquals(new CubeFrame(one.low(),one.high().south()),editor.nudge(new CubeFrame.Handle(Direction.SOUTH,null),1));
    }
}
