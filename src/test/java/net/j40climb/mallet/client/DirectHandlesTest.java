package net.j40climb.mallet.client;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DirectHandlesTest {
    @Test void dragUpPushesAndDragDownPullsTheSelectedNorthFace() {
        var north = new Vec3(0,0,-1);
        var eye = new Vec3(0,3,0);
        var grip = new Vec3(0,3,5);
        var up = new Vec3(0,1,0);
        assertEquals(-2,DirectHandles.travel(north,grip,eye,eye,new Vec3(0,2,5),up),1e-6);
        assertEquals(2,DirectHandles.travel(north,grip,eye,eye,new Vec3(0,-2,5),up),1e-6);
        assertTrue(Double.isNaN(DirectHandles.travel(north,grip,eye,eye,north,up)));
    }

    @Test void sidewaysMotionUsesTheGrabbedPlaneAfterMovingTheCamera() {
        var eye = new Vec3(0,2,0);
        var grip = new Vec3(0,2,6);
        var moved = new Vec3(2,3,-2);
        var target = grip.add(3,0,0);
        assertEquals(3,DirectHandles.travel(new Vec3(1,0,0),grip,eye,moved,target.subtract(moved),
                new Vec3(0,1,0)),1e-6);
    }

    @Test void undoRecordsOnlyActualTravelAtBounds() {
        assertEquals(0,DirectHandles.limit(1,-1,1,100));
        assertEquals(-1,DirectHandles.limit(1,-4,0,100));
        assertEquals(1,DirectHandles.limit(29,6,-30,30));
        assertEquals(0,DirectHandles.limit(-30,-2,-30,30));
    }
}
