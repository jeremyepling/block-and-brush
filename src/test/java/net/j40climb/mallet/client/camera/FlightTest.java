package net.j40climb.mallet.client.camera;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlightTest {
    @Test
    void movementUsesCreativeAxesAndNormalizesDiagonals() {
        assertEquals(1, Flight.direction(0, 1, 0, 0).z, 1e-6);
        assertEquals(-1, Flight.direction(0, 0, 1, 0).x, 1e-6);
        assertEquals(-1, Flight.direction(90, 1, 0, 0).x, 1e-6);
        assertEquals(1, Flight.direction(90, 1, 1, 1).length(), 1e-6);
        assertEquals(-1, Flight.direction(-90, 0, 0, -1).y, 1e-6);
    }

    @Test
    void turnAndZoomOnlyChangeTheDetachedPose() {
        var start = new CameraBook.Pose(2, 4, 8, 0, 85, 17);
        var turned = Flight.rotate(start, 100, 100);
        assertEquals(15, turned.yaw(), 1e-5);
        assertEquals(90, turned.pitch());
        assertEquals(15, Flight.zoom(turned, 1).fov());
        assertEquals(21, Flight.zoom(turned, -1).fov());
        assertEquals(start.position(), turned.position());
        assertEquals(17, start.fov());
    }

    @Test
    void fastFlightStopsAtThinWallAndSlidesAlongIt() {
        AABB wall = new AABB(0.65, -2, -2, 0.66, 2, 2);
        Vec3 stopped = Flight.sweep(Vec3.ZERO, new Vec3(1.2, 0, 0.9), box -> !box.intersects(wall));
        assertTrue(stopped.x > 0.35 && stopped.x <= 0.48);
        assertEquals(0.9, stopped.z, 1e-6);
        assertEquals(0.0, Flight.sweep(stopped, new Vec3(-stopped.x, 0, 0), box -> !box.intersects(wall)).x, 1e-6);
    }

    @Test
    void unreceivedChunkRejectsTheLeadingEdgeEvenBeforeCenterCrosses() {
        var stopped = Flight.sweep(new Vec3(-15.8, 2, 0), new Vec3(-1, 0, 0), box -> box.minX >= -16);
        assertEquals(-15.8, stopped.x, 1e-6);
    }
}
