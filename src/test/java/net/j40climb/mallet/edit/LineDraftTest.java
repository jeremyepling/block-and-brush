package net.j40climb.mallet.edit;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.edit.Plan.Point;
import static net.j40climb.mallet.edit.Plan.MAX_CELLS;
import static net.j40climb.mallet.Tool.Tier.BASIC;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LineDraftTest {
    private final Point a = new Point(0,10,0), b = a.offset(3,0,0), c = b.offset(0,0,3);
    private final LineDraft draft = LineDraft.EMPTY.add(a,BASIC).add(b,BASIC).add(c,BASIC);

    @Test void liveSegmentCountsBothEndsAndRestartsAtEachCorner() {
        assertEquals(0,LineDraft.EMPTY.segmentBlocks(a));
        var first = LineDraft.EMPTY.add(a,BASIC);
        assertEquals(1,first.segmentBlocks(a));
        assertEquals(4,first.segmentBlocks(b));
        assertEquals(2,first.segmentBlocks(a.offset(1,0,0)));
        var turn = first.add(b,BASIC);
        assertEquals(1,turn.segmentBlocks(b));
        assertEquals(4,turn.segmentBlocks(c));
        assertEquals(7,turn.base(c,BASIC).size());
        assertEquals(6,turn.segmentBlocks(b.offset(-2,-5,3)));
    }

    @Test void retracingAndClosingCountEveryBlockOnTheCurrentSegment() {
        assertEquals(4,draft.segmentBlocks(b));
        assertEquals(7,draft.base(b,BASIC).size());
        assertEquals(4,draft.segmentBlocks(a));
        assertEquals(9,draft.base(a,BASIC).size());
    }

    @Test void liveEndpointIsPartOfThePlanButDoesNotMutateTheDraft() {
        var d = c.offset(-3,0,0);
        assertFalse(draft.closes(d));
        assertEquals(10, draft.base(d,BASIC).size());
        assertTrue(draft.base(d,BASIC).containsAll(Set.of(a,b,c,d,c.offset(-1,0,0))));
        assertEquals(7, draft.base(c,BASIC).size());
        assertEquals(Set.of(a), LineDraft.EMPTY.add(a,BASIC).base(a,BASIC));
        assertEquals(Set.of(a,a.offset(1,0,0),a.offset(2,0,0),b), LineDraft.EMPTY.add(a,BASIC).base(b,BASIC));
        assertTrue(draft.closes(a));
        assertEquals(9,draft.base(a,BASIC).size());
        assertFalse(draft.closes(c));
        assertEquals(List.of(a,b,c),draft.vertices());
        assertThrows(IllegalStateException.class, () -> draft.add(b,BASIC));
    }

    @Test void closeToAnIntermediatePointPreservesEarlierSegments() {
        var path = draft.add(c.offset(-3,0,0),BASIC);
        assertTrue(path.closes(b));
        assertEquals(12,path.base(b,BASIC).size());
        assertTrue(path.base(b,BASIC).containsAll(Set.of(a,b,c)));
        assertTrue(path.base(b,BASIC).contains(b.offset(-1,0,1)));
    }

    @Test void rejectOverlongSegmentWithoutChangingTheDraft() {
        assertThrows(IllegalStateException.class, () -> draft.add(c.offset(MAX_CELLS,0,0),BASIC));
        assertEquals(207,draft.add(c.offset(200,0,0),BASIC).base(c.offset(200,0,0),BASIC).size());
        assertEquals(List.of(a,b,c),draft.vertices());
    }

    @Test void cornerDragReconnectsBothNeighborsAndDropsTheLiveEndpointUntilAnotherClick() {
        var corner = draft.pick(b);
        assertTrue(corner.vertex());
        var next = a.offset(2,0,1);
        var moved = draft.drag(corner,next);
        assertEquals(List.of(a,next,c),moved.vertices());
        var far = c.offset(8,0,2);
        assertEquals(Set.of(a,a.offset(1,0,1),next,a.offset(3,0,2),c),moved.base(far,BASIC));
        assertFalse(moved.closes(a));
        assertEquals(3,moved.segmentBlocks(far));
        assertEquals(List.of(a,b,c),draft.vertices());
        var extended = moved.add(far,BASIC);
        assertFalse(extended.settled());
        assertTrue(extended.base(far.offset(0,0,1),BASIC).contains(far.offset(0,0,1)));
    }

    @Test void grabbingTheInteriorMovesExactlyTwoEndpointsByTheSameDelta() {
        var from = a.offset(1,0,0);
        var edge = draft.pick(from);
        assertFalse(edge.vertex());
        var moved = draft.drag(edge,from.offset(0,0,1));
        assertEquals(List.of(a.offset(0,0,1),b.offset(0,0,1),c),moved.vertices());
        assertEquals(Set.of(a.offset(0,0,1),a.offset(1,0,1),a.offset(2,0,1),
                b.offset(0,0,1),b.offset(0,0,2),c),moved.base(a,BASIC));
        assertThrows(IllegalStateException.class,() -> draft.drag(edge,from.offset(0,0,3)));
        assertThrows(IllegalStateException.class,() -> draft.drag(draft.pick(c),b));
        assertNull(draft.pick(a.offset(0,0,2)));
    }

    @Test void handlePickingAgreesWithRasterizationInBothDirectionsAndPrefersVerticesAtCrossings() {
        var end = a.offset(-4,-2,1);
        for (var path : List.of(new LineDraft(List.of(a,end)),new LineDraft(List.of(end,a)))) {
            var cells = path.base(path.vertices().getLast(),BASIC);
            for (int x=-4; x<=0; x++) for (int y=-2; y<=0; y++) for (int z=0; z<=1; z++) {
                var p = a.offset(x,y,z);
                assertEquals(cells.contains(p),path.pick(p) != null,p.toString());
            }
        }
        var center = a.offset(1,0,0);
        var crossing = new LineDraft(List.of(a,b,center.offset(0,0,-1),center.offset(0,0,1)));
        assertEquals(2,crossing.pick(center).first());
        assertTrue(crossing.add(center,BASIC).pick(center).vertex());
    }
}
