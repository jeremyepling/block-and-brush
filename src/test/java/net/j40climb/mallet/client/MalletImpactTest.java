package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MalletImpactTest {
    @Test void creativeOmitsEmptyResourcesButShowsSkippedOccupiedBlocks() {
        var idle = MalletImpact.of("extrude", 0, 0, 0, 0, "");
        assertFalse(idle.visible(true));
        assertTrue(idle.visible(false));
        var extend = MalletImpact.of("extrude", 2, 1, 0, 1, "");
        assertTrue(extend.visible(true));
        assertEquals(new MalletImpact(1, 0, 1, 0, 0), extend);
        assertEquals(2, MalletImpact.of("extrude", 2, 0, 0, 2, "All destinations occupied").skipped());
        assertEquals(4, MalletImpact.of("floor", 4, 0, 0, 4, "All 4 blocks occupied").skipped());
    }

    @Test void removalsAreNotRetainedBlocks() {
        for (String mode : new String[]{"break", "extrude"})
            assertEquals(new MalletImpact(0, 3, 0, 0, 0), MalletImpact.of(mode, 3, 0, 3, 0, ""));
    }

    @Test void movingAPieceCanAddAndRemoveAtZeroCost() {
        assertEquals(new MalletImpact(3, 4, 1, 12, 0), MalletImpact.of("edit", 16, 3, 4, 1, ""));
        assertEquals(new MalletImpact(4, 4, 0, 12, 0), MalletImpact.of("edit", 16, 4, 4, 0, ""));
        assertEquals(new MalletImpact(0, 0, 0, 16, 0), MalletImpact.of("edit", 16, 0, 0, 0, "Nothing to change"));
    }

    @Test void movingASelectionCountsOnlyTheCellsThatChange() {
        assertEquals(new MalletImpact(6, 6, 0, 3, 0), MalletImpact.of("move", 9, 6, 6, 0, ""));
        assertEquals(new MalletImpact(0, 0, 0, 9, 0), MalletImpact.of("move", 9, 0, 0, 0, "Nothing to change"));
        assertEquals(new MalletImpact(0, 0, 0, 0, 2),
                MalletImpact.of("move", 9, 0, 0, 2, "Clear the highlighted blocks"));
    }

    @Test void failedEditsAndUnavailableCellsDoNotPromisePartialChanges() {
        assertEquals(new MalletImpact(0, 0, 0, 0, 2),
                MalletImpact.of("edit", 16, 4, 4, 2, "Clear the highlighted blocks"));
        assertEquals(new MalletImpact(0, 0, 0, 0, 0),
                MalletImpact.of("extrude", 2, 1, 0, 1, "Unloaded chunk"));
    }
}
