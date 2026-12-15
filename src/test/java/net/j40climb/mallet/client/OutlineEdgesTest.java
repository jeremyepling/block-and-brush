package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OutlineEdgesTest {
    @Test void compactGridAndSparseTracerAgreeOnIrregularShapesInEveryAxis() {
        var random = new Random(1234);
        for (int pass = 0; pass < 24; pass++) {
            var cells = new ArrayList<Point>();
            for (int x = -4; x < 4; x++) for (int y = 60; y < 66; y++) for (int z = 3; z < 8; z++)
                if (random.nextBoolean()) cells.add(new Point(x,y,z));
            cells.add(cells.getFirst());
            var expected = OutlineEdges.sparse(cells);
            var actual = OutlineEdges.trace(cells);
            assertEquals(expected.size(),actual.size());
            assertEquals(new HashSet<>(expected),new HashSet<>(actual));
        }
        var distant = List.of(new Point(-29_000_000,0,0),new Point(29_000_000,0,0));
        assertEquals(24,OutlineEdges.trace(distant).size());
    }

    @Test void solidWallHasNoGridLinesAndUsesExteriorOffsets() {
        List<Point> wall = new ArrayList<>();
        for (int x=-2;x<3;x++) for (int y=0;y<4;y++) wall.add(new Point(x,y,-1));
        var edges = OutlineEdges.trace(wall);
        assertEquals(12,edges.size());
        for (var e : edges) {
            assertEquals(new int[]{5,4,1}[e.axis()],e.length());
            assertEquals(1,Math.abs(e.offsetA()));
            assertEquals(1,Math.abs(e.offsetB()));
        }
        assertTrue(edges.contains(new OutlineEdges.Edge(new Point(-2,4,0),0,5,1,1)));
        assertTrue(edges.contains(new OutlineEdges.Edge(new Point(-2,0,-1),1,4,-1,-1)));
    }

    @Test void windowKeepsItsInnerContourAndDepth() {
        List<Point> wall = new ArrayList<>();
        for (int x=0;x<3;x++) for (int y=0;y<3;y++)
            if (x!=1 || y!=1) wall.add(new Point(x,y,0));
        var edges = OutlineEdges.trace(wall);
        assertEquals(24,edges.size());
        assertTrue(edges.contains(new OutlineEdges.Edge(new Point(1,1,1),0,1,1,1)));
        assertTrue(edges.contains(new OutlineEdges.Edge(new Point(1,1,0),2,1,1,1)));
    }

    @Test void touchingOnlyAtACornerDoesNotEraseExternalEdges() {
        var edges = OutlineEdges.trace(List.of(new Point(0,0,0),new Point(1,1,0)));
        assertEquals(23,edges.size());
        assertTrue(edges.contains(new OutlineEdges.Edge(new Point(1,1,0),2,1,0,0)));
        assertTrue(OutlineEdges.trace(List.of()).isEmpty());
    }
}
