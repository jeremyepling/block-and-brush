package net.j40climb.mallet.client;

import java.util.List;
import java.util.Map;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.client.MalletControls.ExtrudeSetting;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Plan.Point;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletHudStateTest {
    @Test void sketchbookConfirmsOnlyLockedSelectionsAndPasteNeedsNoExtraOffset() {
        for (String mode : List.of("copy", "cut", "paste")) {
            boolean capture = !mode.equals("paste");
            int points = capture ? 1 : 0;
            assertEquals(capture, FirstPoint.supports(mode));
            var hover = MalletHudState.of(mode, false, points, 0, 1, false, true, false);
            assertEquals(capture, hover.cornerBox());
            assertTrue(hover.useHint().isEmpty());
            var locked = MalletHudState.of(mode, true, points, 0, 1, false, true, false);
            assertEquals(mode + "_blocks", locked.useHint());
            assertEquals(capture ? "" : "scroll_move", locked.scroll());
            assertFalse(MalletHudState.of(mode, true, points, 0, 1, false, false, false).enabled());
        }
    }


    @Test void automaticStopsHideManualDistanceAndNeverOfferCarving() {
        for (var stop : List.of(ExtrudeStop.OBSTACLE, ExtrudeStop.PLAYER)) {
            assertEquals(List.of(ExtrudeSetting.STOP, ExtrudeSetting.DIRECTION), ExtrudeSetting.options(stop, 1));
            assertEquals(List.of(ExtrudeSetting.ROWS, ExtrudeSetting.STOP, ExtrudeSetting.DIRECTION),
                    ExtrudeSetting.options(stop, 3));
            var automatic = MalletHudState.of("extrude", false, 0, 3, -4, false, true, false, stop);
            assertEquals("extend", automatic.use());
            assertTrue(automatic.enabled());
            assertTrue(MalletHudState.of("extrude", false, 0, 3, 0, false, true, false, stop).enabled());
            assertFalse(MalletHudState.of("extrude", false, 0, 3, 0, false, false, false, stop).enabled());
            assertFalse(MalletHudState.of("extrude", false, 0, 0, 0, false, true, false, stop).enabled());
        }
        assertEquals("scroll_stop", ExtrudeSetting.STOP.scroll(1));
        assertEquals("scroll_direction", ExtrudeSetting.DIRECTION.scroll(1));
        assertEquals("scroll_start_strip", ExtrudeSetting.ROWS.scroll(0));
        assertEquals("scroll_one_row", ExtrudeSetting.ROWS.scroll(1));
        assertEquals("scroll_rows", ExtrudeSetting.ROWS.scroll(2));
    }

    @Test void brushHintsDescribeTheDisplayedPlanWhileEditsArePending() {
        var hover = MalletHudState.brush(null, false, 0);
        assertEquals("preview_surface", hover.use());
        assertTrue(hover.enabled());
        assertFalse(hover.cancel());
        assertTrue(hover.scroll().isEmpty());

        var mix = BrushSettings.defaults("weather", List.of("minecraft:stone"), 9L);
        var blocks = Map.of(new Point(0, 0, 0), "minecraft:stone");
        var preview = new BrushPreview(1, "Wall", mix, blocks, Map.of(), Map.of(), true, "", false);
        var count = BrushControls.options(mix).size();
        var ready = MalletHudState.brush(preview, false, count);
        assertEquals("apply_edit", ready.useHint());
        assertEquals("ready", ready.stage());
        assertTrue(ready.enabled());
        assertFalse(ready.cycle());
        assertTrue(ready.cancel());
        assertEquals("scroll_setting", ready.scroll());
        var controls = new BrushControls();
        controls.scroll(mix, -1);
        assertNotNull(controls.poll());
        assertTrue(controls.pending());
        assertEquals(ready, MalletHudState.brush(preview, false, count));
        var blend = BrushSettings.defaults("texture", mix.mix(), 9L);
        var blended = new BrushPreview(4, "Wall", blend, blocks, Map.of(), Map.of(), true, "", false);
        var noWheel = MalletHudState.brush(blended, false, BrushControls.options(blend).size());
        assertEquals("apply_edit", noWheel.useHint());
        assertFalse(noWheel.cycle());
        assertTrue(noWheel.scroll().isEmpty());
        var original = MalletHudState.brush(preview, true, 0);
        assertEquals("original", original.stage());
        assertFalse(original.enabled());
        var invalid = new BrushPreview(2, "Wall", mix, blocks, Map.of(), Map.of(), false, "Shortage", false);
        assertEquals("", MalletHudState.brush(invalid, false, count).useHint());
        var empty = new BrushPreview(3, "Wall", mix, Map.of(), Map.of(), Map.of(), true, "", false);
        assertEquals("", MalletHudState.brush(empty, false, count).useHint());
    }

    @Test void chiselKeepsTheDisplayedActionUntilThePlanChanges() {
        var form = MalletHudState.chisel(true, false, true);
        assertEquals("apply_edit", form.useHint());
        assertEquals("ready", form.stage());
        assertEquals("build_line", MalletHudState.chisel(true, true, true).useHint());
        var invalid = MalletHudState.chisel(true, true, false);
        assertEquals("", invalid.useHint());
        assertEquals("adjusting", invalid.stage());
        assertTrue(invalid.cycle());
        assertEquals("scroll_setting", invalid.scroll());
    }

    @Test void extrusionKeepsOneUseRowThroughZeroWithoutOfferingAnInvalidClick() {
        var positive = MalletHudState.of("extrude", false, 0, 3, 1, false, true, false);
        var neutral = MalletHudState.of("extrude", false, 0, 3, 0, false, true, false);
        var negative = MalletHudState.of("extrude", false, 0, 3, -1, false, true, false);
        assertEquals(List.of("extend", "no_change", "carve"),
                List.of(positive.useHint(), neutral.useHint(), negative.useHint()));
        assertFalse(neutral.enabled());
        assertEquals(positive.stage(), neutral.stage());
        assertEquals(positive.scroll(), negative.scroll());
        assertEquals("", MalletHudState.of("extrude", false, 0, 0, 0, false, true, false).useHint());
        assertEquals("", MalletHudState.of("extrude", false, 0, 3, 1, false, false, false).useHint());
    }

    @Test void brushSettingsKeepWeightAndDistanceUnitsDistinct() {
        var texture = BrushSettings.defaults("texture", List.of("minecraft:stone"), 9L);
        assertEquals("70%", MalletHudState.brushValue(texture, "weight"));
        assertEquals("3", MalletHudState.brushValue(texture, "size"));
        assertEquals("4", MalletHudState.brushValue(texture, "reach"));
        var depth = BrushSettings.defaults("depth", texture.mix(), 9L);
        assertEquals("0%", MalletHudState.brushValue(depth, "depth"));
    }

    @Test void paintEditorShowsAllMaterialsAndHudShowsThreeOnlyInSurvival() {
        var costs = Map.of("granite", 12, "stone", 2, "andesite", 2, "dirt", -10);
        var stock = Map.of("granite", 12, "dirt", Integer.MAX_VALUE);
        assertEquals(List.of("andesite", "stone", "granite", "dirt"),
                HudSupplies.orderedItems(false, costs, stock).toList());
        assertTrue(HudSupplies.orderedItems(true, costs, stock).toList().isEmpty());
        var survival = HudSupplies.of(false, costs, stock);
        assertEquals(List.of("andesite", "stone", "granite"), survival.items());
        assertEquals(1, survival.more());
        assertEquals(3 * 18 + 12, survival.height());
        assertEquals(List.of("stone", "dirt"), HudSupplies.of(false, Map.of("stone", 1, "dirt", -2), stock).items());
        var creative = HudSupplies.of(true, costs, stock);
        assertTrue(creative.items().isEmpty());
        assertEquals(0, creative.more());
        assertEquals(0, creative.height());
    }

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
        assertEquals("scroll_extrude", selected.scroll());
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
        assertEquals("moving", locked.stage());
        assertEquals("scroll_move", locked.scroll());
        assertEquals("no_change", locked.useHint());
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
