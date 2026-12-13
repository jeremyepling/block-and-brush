package net.j40climb.mallet.edit;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.edit.Plan.Point;
import static net.j40climb.mallet.Tool.Tier.BASIC;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LineDraftTest {
    private final Point a = new Point(0,10,0), b = a.offset(3,0,0), c = b.offset(0,0,3);
    private final LineDraft draft = LineDraft.EMPTY.add(a,BASIC).add(b,BASIC).add(c,BASIC);

    @Test void onlyClickedPointsCommitAndHoverDoesNotChangeHistory() {
        var d = c.offset(-3,0,0);
        var guide = draft.guide(d,BASIC);
        assertEquals(3,guide.size());
        assertTrue(guide.contains(d));
        assertFalse(draft.closes(d));
        assertEquals(7,draft.base(d,BASIC).size());
        assertTrue(java.util.Collections.disjoint(draft.base(d,BASIC),guide));
        assertTrue(draft.closes(a));
        assertEquals(9,draft.base(a,BASIC).size());
        assertTrue(draft.guide(a,BASIC).isEmpty());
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

    @Test void heightFollowsThePathAndClampsAtBothEnds() {
        assertThrows(IllegalStateException.class, () -> LineDraft.EMPTY.scroll(1,BASIC));
        var full = draft.scroll(99,BASIC);
        assertEquals(BASIC.wallHeight,full.height());
        assertEquals(1,full.scroll(-99,BASIC).height());
        assertEquals(28,PathPlanner.raised(full.base(c,BASIC),full.height(),BASIC).size());
        assertThrows(IllegalStateException.class, () -> full.add(c.offset(16,0,0),BASIC));
        assertEquals(3,full.vertices().size());
    }
}
