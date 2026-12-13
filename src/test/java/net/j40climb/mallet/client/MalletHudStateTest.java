package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletHudStateTest {
    @Test void cornerActionsKeepTheMouseButtonsAndDescribeTheCurrentStep() {
        assertEquals("pick_start", MalletHudState.cornerAction(false, 0, false));
        assertEquals("pick_end", MalletHudState.cornerAction(false, 1, false));
        assertEquals("change_end", MalletHudState.cornerAction(true, 1, false));
        var first = MalletHudState.of("roof", false, 1, 0, 0, true, true);
        assertEquals("first_set", first.stage());
        assertFalse(first.cycle());
        assertFalse(first.enabled());
        var roof = MalletHudState.of("roof", true, 1, 0, 0, true, true);
        assertTrue(roof.cycle());
        assertTrue(roof.enabled());
        assertEquals("build", roof.use());
        assertEquals("adjusting", roof.stage());
        var live = MalletHudState.of("break", false, 1, 0, 0, false, true);
        assertTrue(live.enabled());
        assertTrue(live.breakBox());
        assertEquals("finish_break", live.use());
        assertFalse(MalletHudState.of("break", false, 1, 0, 0, false, false).enabled());
        var cut = MalletHudState.of("break", true, 1, 0, 0, false, true);
        assertEquals("locked", cut.stage());
        assertFalse(cut.cycle());
        assertTrue(cut.enabled());
        assertTrue(cut.breakBox());
        assertEquals("break_blocks", cut.use());
    }

    @Test void freshBreakHoverIsNotASelection() {
        var hover = MalletHudState.of("break", false, 0, 0, 1, false, true);
        assertFalse(hover.breakBox());
        assertFalse(hover.cancel());
        assertEquals("aiming", hover.stage());
        assertEquals("pick_start", MalletHudState.cornerAction(false, 0, false));
        assertTrue(hover.enabled());
        assertEquals("break_blocks", hover.use());
    }

    @Test void extrusionScrollRequiresSelectionAndDoesNotCycle() {
        assertTrue(MalletHudState.of("extrude", false, 0, 0, 0, false, true).scroll().isEmpty());
        var selected = MalletHudState.of("extrude", false, 0, 2, 0, false, true);
        assertFalse(selected.enabled());
        assertFalse(selected.cycle());
        assertEquals("scroll_extrude", selected.scroll());
        var cut = MalletHudState.of("extrude", false, 0, 2, -1, false, true);
        assertEquals("carve", cut.use());
        assertTrue(cut.enabled());
        assertFalse(cut.breakBox());
    }

    @Test void invalidEditStillShowsControlsAndOutlineCanClose() {
        var edit = MalletHudState.of("edit", true, 0, 0, 1, true, false);
        assertTrue(edit.cycle());
        assertFalse(edit.enabled());
        var line = MalletHudState.of("line", false, 3, 0, 0, false, true);
        assertTrue(line.enabled());
        assertEquals("build_line", line.use());
        assertEquals("drawing", line.stage());
    }
}
