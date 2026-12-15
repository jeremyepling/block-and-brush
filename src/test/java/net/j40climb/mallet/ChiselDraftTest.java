package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.ChiselSettings.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class ChiselDraftTest {
    @Test void onlyTheDisplayedRevisionCanBeTakenAndItRetiresInflightRefreshes() {
        var draft = new ChiselDraft<String>();
        draft.offer(1,"branch");
        assertNull(draft.take(1));
        draft.display(1);
        draft.offer(2,"refresh");
        assertNull(draft.take(2));
        assertEquals("branch",draft.take(1));
        draft.display(2);
        assertNull(draft.take(2));
        assertNull(draft.take(1));
    }

    @Test void withdrawingAnAimRevokesBothOffersAndAllowsAFreshConfirmation() {
        var draft = new ChiselDraft<String>();
        draft.offer(1,"stone");
        draft.display(1);
        draft.offer(2,"andesite");
        draft.display(0);
        draft.display(2);
        assertNull(draft.take(1));
        assertNull(draft.take(2));
        draft.offer(3,"dirt");
        draft.display(3);
        assertEquals("dirt",draft.take(3));
    }

    @Test void onlyNewlyDisplayedRoutesCanSupplyAnEndpointForSkyPreviews() {
        var draft = new ChiselDraft<Point>();
        var stale = new Point(1,2,3);
        var ground = new Point(4,5,6);
        draft.offer(1,stale);
        draft.offer(2,ground);
        assertNull(draft.display(1));
        assertEquals(ground,draft.display(2));
        assertNull(draft.display(2));
        assertNull(draft.display(0));
        assertNull(draft.take(2));
    }

    @Test void trailWithoutAGroundEndpointKeepsOnlyExistingPins() {
        assertEquals(List.of(),ChiselDraft.controls(TRAIL,List.of(),null));
        var pins = List.of(new Point(1,2,3),new Point(4,5,6));
        assertEquals(pins,ChiselDraft.controls(TRAIL,pins,null));
    }

    @Test void onlyPinnedVolumesCanBuildWithoutACursor() {
        var pins = List.of(new Point(1,2,3));
        for (var mode : List.of(FORM,FOLIAGE)) {
            assertFalse(ChiselDraft.fixed(mode,List.of()));
            assertTrue(ChiselDraft.fixed(mode,pins));
            assertEquals(pins,ChiselDraft.controls(mode,pins,null));
        }
        for (var mode : List.of(BRANCH,TRAIL)) assertFalse(ChiselDraft.fixed(mode,pins));
    }

    @Test void pathsHaveOneTemporaryEndpointAndPinnedVolumesIgnoreHover() {
        var start = new Point(1,2,3);
        var bend = new Point(3,4,5);
        var end = new Point(6,7,8);
        var points = List.of(start,bend);
        for (var mode : List.of(BRANCH,TRAIL)) {
            assertEquals(List.of(start,bend,end),ChiselDraft.controls(mode,points,end));
            assertEquals(points,ChiselDraft.controls(mode,points,bend));
        }
        assertEquals(List.of(start),ChiselDraft.controls(FORM,List.of(start),end));
        assertEquals(points,ChiselDraft.controls(FOLIAGE,points,end));
        assertEquals(List.of(end),ChiselDraft.controls(FOLIAGE,List.of(),end));
    }
}
