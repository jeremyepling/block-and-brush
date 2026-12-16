package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CameraHudStateTest {
    @Test void emptyBookOffersCreationAndOnlyUsableLenses() {
        var empty = new CameraHudState(false, false, 0, true, false, false);
        assertEquals("camera_enter", empty.action());
        assertFalse(empty.cycle());
        assertTrue(empty.wheel().isEmpty());
        assertTrue(empty.status().isEmpty());
        assertEquals("camera_lens", new CameraHudState(false, false, 0, true, false, true).wheel());
    }

    @Test void fullBookPreservesEditingAndBlockedViewDeletion() {
        var full = new CameraHudState(false, false, 0, false, true, false);
        assertTrue(full.action().isEmpty());
        assertTrue(full.cycle());
        assertEquals("camera_views", full.wheel());
        var blocked = new CameraHudState(false, false, 3, false, true, false);
        assertEquals("camera_exit", blocked.status());
        assertEquals("camera_views", blocked.wheel());
        assertTrue(blocked.action().isEmpty());
        var viewing = new CameraHudState(true, false, 3, false, true, true);
        assertEquals("camera_edit", viewing.action());
        assertEquals("camera_wheel", viewing.wheel());
    }

    @Test void flyingAllowsSaveAndCancelButNeverCycles() {
        var flying = new CameraHudState(true, true, 3, false, true, true);
        assertEquals("camera_save", flying.action());
        assertEquals("cancel", flying.status());
        assertFalse(flying.cycle());
        assertEquals("camera_lens", flying.wheel());
        assertTrue(new CameraHudState(true, true, 0, true, true, false).wheel().isEmpty());
    }
}
