package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletHudStateTest {
    @Test void cornerActionsKeepTheMouseButtonsAndDescribeTheCurrentStep() {
        assertEquals("pick_start", MalletHudState.cornerAction(false, 0));
        assertEquals("pick_end", MalletHudState.cornerAction(false, 1));
        assertEquals("change_end", MalletHudState.cornerAction(true, 1));
        var first = MalletHudState.of("roof", false, 1, 0, 0, true, true, false);
        assertEquals("first_set", first.stage());
        assertFalse(first.cycle());
        assertFalse(first.enabled());
        var roof = MalletHudState.of("roof", true, 1, 0, 0, true, true, false);
        assertTrue(roof.cycle());
        assertTrue(roof.enabled());
        assertEquals("build", roof.use());
        assertEquals("adjusting", roof.stage());
        var live = MalletHudState.of("break", false, 1, 0, 0, false, true, false);
        assertTrue(live.enabled());
        assertTrue(live.cornerBox());
        assertEquals("finish_break", live.use());
        assertFalse(MalletHudState.of("break", false, 1, 0, 0, false, false, false).enabled());
        var cut = MalletHudState.of("break", true, 1, 0, 0, false, true, false);
        assertEquals("locked", cut.stage());
        assertFalse(cut.cycle());
        assertTrue(cut.enabled());
        assertTrue(cut.cornerBox());
        assertEquals("break_blocks", cut.use());
    }

    @Test void freshBreakHoverIsNotASelection() {
        var hover = MalletHudState.of("break", false, 0, 0, 1, false, true, false);
        assertFalse(hover.cornerBox());
        assertFalse(hover.cancel());
        assertEquals("aiming", hover.stage());
        assertEquals("pick_start", MalletHudState.cornerAction(false, 0));
        assertTrue(hover.enabled());
        assertEquals("break_blocks", hover.use());
    }

    @Test void extrusionScrollRequiresSelectionAndHasNoRoofSettings() {
        assertTrue(MalletHudState.of("extrude", false, 0, 0, 0, false, true, false).scroll().isEmpty());
        var selected = MalletHudState.of("extrude", false, 0, 2, 0, false, true, false);
        assertFalse(selected.enabled());
        assertFalse(selected.cycle());
        assertEquals("scroll_push_pull", selected.scroll());
        var cut = MalletHudState.of("extrude", false, 0, 2, -1, false, true, false);
        assertEquals("carve", cut.use());
        assertTrue(cut.enabled());
        assertFalse(cut.cornerBox());
    }

    @Test void moveRequiresALockedBoxAndAnOffsetBeforeApplying() {
        var hover = MalletHudState.of("move", false, 0, 0, 1, false, true, false);
        assertFalse(hover.cornerBox());
        assertFalse(hover.enabled());
        var first = MalletHudState.of("move", false, 1, 0, 2, false, true, false);
        assertEquals("first_set", first.stage());
        assertTrue(first.cornerBox());
        assertTrue(first.scroll().isEmpty());
        assertFalse(first.enabled());
        var locked = MalletHudState.of("move", true, 2, 9, 3, false, true, false);
        assertEquals("adjusting", locked.stage());
        assertEquals("scroll_push_pull", locked.scroll());
        assertEquals("move_blocks", locked.use());
        assertFalse(locked.enabled());
        assertTrue(MalletHudState.of("move", true, 2, 9, 3, false, true, true).enabled());
        assertFalse(MalletHudState.of("move", true, 2, 9, 3, false, false, true).enabled());
    }

    @Test void invalidEditStillShowsControlsAndOutlineCanClose() {
        var edit = MalletHudState.of("edit", true, 0, 0, 1, true, false, false);
        assertTrue(edit.cycle());
        assertFalse(edit.enabled());
        var line = MalletHudState.of("line", false, 3, 0, 0, false, true, false);
        assertTrue(line.enabled());
        assertEquals("build_line", line.use());
        assertEquals("drawing", line.stage());
    }
}
