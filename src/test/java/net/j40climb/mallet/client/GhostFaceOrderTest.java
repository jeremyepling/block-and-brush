package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.j40climb.mallet.client.MalletGhost.Face;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GhostFaceOrderTest {
    private static Face face(int x, int y, int z, int color) {
        return new Face(new BlockPos(x,y,z),null,color);
    }

    @Test void hollowTowerDrawsEachNearWallBeforeItsOppositeFromEitherSide() {
        var faces = new ArrayList<Face>();
        for (int y = 1; y <= 10; y++) for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++)
            if (x == 0 || x == 5 || z == 0 || z == 5) faces.add(face(x,y,z,0xccffffff));
        Collections.shuffle(faces,new Random(42));
        var mesh = new GhostFaceOrder(faces);
        var south = mesh.nearestFirst(new Vec3(2.5,5.5,12.5));
        var north = mesh.nearestFirst(new Vec3(2.5,5.5,-6.5));
        // The first draw can execute after the second one was submitted.
        assertEquals(200,south.size());
        assertEquals(200,north.size());
        for (int y = 1; y <= 10; y++) for (int x = 0; x < 6; x++) {
            var front = face(x,y,5,0xccffffff);
            var back = face(x,y,0,0xccffffff);
            assertTrue(south.indexOf(front) < south.indexOf(back));
            assertTrue(north.indexOf(back) < north.indexOf(front));
        }
        assertEquals(faces,mesh.faces);
        assertThrows(UnsupportedOperationException.class,() -> south.set(0,faces.getFirst()));
    }

    @Test void equalDistanceKeepsBakedQuadOrderAndSubBlockMovementReusesTheSnapshot() {
        var a = face(-1,-1,-1,0xcc00ff00);
        var b = face(-1,-1,-1,0xcc0000ff);
        var side = face(-2,0,-1,0x73ff1717);
        var far = face(-1,-1,2,0xccffffff);
        var mesh = new GhostFaceOrder(List.of(far,side,a,b));
        var first = mesh.nearestFirst(new Vec3(-.1,-.7,-.2));
        assertEquals(List.of(a,b,side,far),first);
        assertSame(first,mesh.nearestFirst(new Vec3(-1,-1,-1)));
        assertEquals(List.of(a,b,far,side),mesh.nearestFirst(new Vec3(-.1,-.7,0)));
    }

    @Test void sparseGroupsNearWorldBordersPreserveAllTintedFacesAndTies() {
        var west = face(-29_999_980,64,0,0xcc0000ff);
        var east = face(29_999_980,64,0,0xcc00ff00);
        var close = face(0,64,0,0x73ff1717);
        var mesh = new GhostFaceOrder(List.of(east,close,west));
        assertEquals(List.of(close,east,west),mesh.nearestFirst(new Vec3(.3,64,.5)));
        assertEquals(List.of(west,close,east),mesh.nearestFirst(new Vec3(-29_999_980,64,0)));
    }
}
