package net.j40climb.mallet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RectanglePlaneTest {
    private static final BlockPos FIRST = new BlockPos(-3,70,8);

    @Test void blockTargetsKeepBothLongSpansAndUseFirstFaceForTies() {
        var plane = new RectanglePlane(FIRST,Axis.Z);
        assertEquals(FIRST.offset(-5,4,0),plane.flatten(FIRST.offset(-5,4,1)));
        assertEquals(FIRST.offset(0,5,-2),plane.flatten(FIRST.offset(-1,5,-2)));
        assertEquals(FIRST.offset(5,0,-2),plane.flatten(FIRST.offset(5,1,-2)));
        assertEquals(FIRST.offset(2,-2,0),plane.flatten(FIRST.offset(2,-2,2)));
        assertEquals(FIRST,plane.flatten(FIRST));
    }

    @Test void extendingAnAirRowAcrossAWallStaysAtTheWallDepth() {
        var plane = new RectanglePlane(FIRST,Axis.Z);
        var eye = Vec3.atCenterOf(FIRST).add(0,0,-14);
        for (int x = -9; x <= 9; x++) {
            var end = FIRST.offset(x,0,0);
            var look = Vec3.atCenterOf(end).subtract(eye).normalize();
            assertEquals(end,BlockPos.containing(plane.project(eye,look)));
        }
    }

    @Test void grazingIntersectionIsUsableButDoesNotPullAWallTowardThePlayer() {
        var plane = new RectanglePlane(FIRST,Axis.Z);
        var eye = Vec3.atCenterOf(FIRST).add(2,-.49,20);
        var onlyFloor = plane.project(eye,new Vec3(0,.49,8));
        assertEquals(FIRST.offset(2,0,28),BlockPos.containing(onlyFloor));
        var wall = plane.project(eye,new Vec3(0,.49,-8));
        assertEquals(FIRST.offset(2,1,0),BlockPos.containing(wall));
    }

    @Test void lookingAwayOrBeyondReachCannotInventAnOffRayCorner() {
        var plane = new RectanglePlane(FIRST,Axis.Y);
        var eye = Vec3.atCenterOf(FIRST).add(20,20,20);
        assertNull(plane.project(eye,new Vec3(1,0,0)));
        assertNull(plane.project(eye,new Vec3(-1,-1,-1)));
        assertNull(plane.project(Vec3.atCenterOf(FIRST).add(-31,5,5),new Vec3(1,0,0)));
        var parallel = Vec3.atCenterOf(FIRST).add(5,0,5);
        var point = plane.project(parallel,new Vec3(1,0,0));
        assertTrue(point.x > parallel.x);
        assertEquals(parallel.y,point.y);
        assertEquals(parallel.z,point.z);
    }

    @Test void airCanTurnFromFloorToEitherWallAndStillUsesTheCrosshair() {
        var plane = new RectanglePlane(FIRST,Axis.Y);
        var eye = Vec3.atCenterOf(FIRST).add(-5,-5,-5);
        for (var end : new BlockPos[]{FIRST.offset(3,0,-2),FIRST.offset(0,-3,2),FIRST.offset(2,-3,0)}) {
            var look = Vec3.atCenterOf(end).subtract(eye).normalize();
            var point = plane.project(eye,look);
            assertEquals(end,BlockPos.containing(point));
            assertEquals(0,point.subtract(eye).cross(look).length(),1e-6);
        }
    }
}
