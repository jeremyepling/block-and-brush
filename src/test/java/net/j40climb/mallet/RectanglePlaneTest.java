package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.BrushPackets.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RectanglePlaneTest {
    private static final BlockPos FIRST = new BlockPos(-3,70,8);

    @Test void airFacesThePlayerAlongTheDominantAxis() {
        assertEquals(Direction.UP,RectanglePlane.towardEye(new Vec3(.2,-.9,.1)));
        assertEquals(Direction.DOWN,RectanglePlane.towardEye(new Vec3(0,.8,-.6)));
        assertEquals(Direction.WEST,RectanglePlane.towardEye(new Vec3(.7,.2,-.6)));
        assertEquals(Direction.NORTH,RectanglePlane.towardEye(new Vec3(.1,-.6,.8)));
    }

    @Test void extendingInAnyDirectionKeepsTheFirstFaceEvenPastTheSupportingEdge() {
        for (Direction face : Direction.values()) {
            var plane = new RectanglePlane(FIRST,face);
            var eye = Vec3.atCenterOf(FIRST.relative(face,14));
            for (int x = -9; x <= 9; x++) {
                var end = FIRST.relative(plane.u(),x).relative(plane.v(),x/3);
                var look = Vec3.atCenterOf(end).subtract(eye);
                var point = plane.project(eye,look);
                assertEquals(end,BlockPos.containing(point));
                assertEquals(0,point.subtract(eye).cross(look).length(),1e-6);
            }
        }
    }

    @Test void lookingAwayParallelOrBeyondReachDoesNotSwitchPlanes() {
        var plane = new RectanglePlane(FIRST,Direction.SOUTH);
        var eye = Vec3.atCenterOf(FIRST).add(2,-.49,20);
        assertNull(plane.project(eye,new Vec3(0,.49,8)));
        assertNull(plane.project(eye,new Vec3(1,0,0)));
        assertNull(plane.project(eye,new Vec3(4,0,-1)));
        assertEquals(FIRST.offset(2,1,0),BlockPos.containing(plane.project(eye,new Vec3(0,.49,-8))));
    }

    @Test void snapOnlyCatchesAnOpenCellOnTheNearSideOfAnObstruction() {
        var plane = new RectanglePlane(FIRST,Direction.NORTH);
        for (int sign : new int[]{-1,1}) {
            var obstacle = FIRST.offset(4*sign,0,0);
            var open = obstacle.offset(-sign,0,0);
            var center = Vec3.atCenterOf(obstacle);
            var seam = center.add(-sign*.31,0,0);
            assertEquals(open,plane.snap(seam,open::equals));
            assertEquals(obstacle,plane.snap(center,open::equals));
            assertEquals(obstacle,plane.snap(seam,p -> false));
            assertEquals(obstacle,plane.snap(seam,p -> true));
            assertEquals(obstacle,plane.snap(center.add(sign*.31,0,0),open::equals));
        }
    }

    @Test void offsetsAreAbsoluteAndLimitedToThePinnedFrame() {
        var original = RectangleFrame.between(new RectanglePlane(FIRST,Direction.NORTH),FIRST.offset(-2,4,0));
        var changed = original.resize(-1,1,-1,2,1).resize(1,-1,1,1,0);
        assertEquals(FIRST.offset(-3,1,-1),changed.corner(false,false));
        assertEquals(FIRST.offset(1,6,-1),changed.corner(true,true));
        assertEquals(changed,original.adjusted(changed.offsets(original)));
        assertEquals(original,original.adjusted(List.of()));
        assertThrows(IllegalArgumentException.class,() -> original.adjusted(List.of(new Step("fill",1))));
        assertThrows(IllegalArgumentException.class,() -> original.adjusted(List.of(new Step("u1",-4))));
        assertThrows(IllegalArgumentException.class,() -> original.adjusted(List.of(new Step("depth",31))));
        assertThrows(IllegalArgumentException.class,() -> RectangleFrame.between(original.plane(),FIRST.north()));
    }
}
