package net.j40climb.mallet.client;

import java.util.List;
import java.util.Map;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.ChiselSettings.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChiselControlsTest {
    @Test void wheelFractionsBelongOnlyToTheCurrentSettingAndMode() {
        var controls = new ChiselControls();
        assertFalse(controls.scroll(.75));
        controls.accept(controls.settings());
        assertTrue(controls.scroll(.25));
        assertEquals(4, controls.settings().width());
        assertFalse(controls.scroll(.75));
        controls.cycle();
        assertEquals("endWidth", controls.axis());
        assertFalse(controls.scroll(.25));
        assertTrue(controls.scroll(.75));
        assertEquals(2, controls.settings().endWidth());
        assertFalse(controls.scroll(.75));
        controls.accept(ChiselSettings.defaults(Mode.TRAIL));
        assertEquals("width", controls.axis());
        assertFalse(controls.scroll(.25));
        controls.reset();
        assertEquals(ChiselSettings.DEFAULT, controls.settings());
        assertFalse(controls.scroll(.75));
    }

    @Test void changingShapeImmediatelyUpdatesWhichSettingsCanBeSelected() {
        var controls = new ChiselControls();
        controls.accept(ChiselSettings.defaults(Mode.FORM));
        assertEquals("form", controls.axis());
        controls.scroll(1);
        for (var expected : List.of("width", "height", "depth", "rotation", "irregularity",
                "hollow", "subtract", "mix", "seed", "form")) {
            controls.cycle();
            assertEquals(expected, controls.axis());
        }
        controls.scroll(-1);
        controls.cycle();
        controls.cycle();
        assertEquals("irregularity", controls.axis());
        controls.accept(ChiselSettings.defaults(Mode.FOLIAGE));
        assertEquals("width", controls.axis());
    }

    @Test void floatingEndpointAndPinDoNotCutHolesInTheBranchOutline() {
        var start = BlockPos.ZERO;
        var end = start.above(2);
        var preview = new MalletPreview("branch", "branch", Direction.UP, 1, 3, 1, 0, 0, 0, 0,
                List.of(start, start.above(), end), List.of(), List.of(), Map.of(), Map.of(), Map.of(),
                true, "", List.of(start), List.of(), false, List.of(), List.of(end), Map.of(), null,
                ChiselSettings.DEFAULT);
        var lines = MalletGhost.build(preview, Direction.UP, new MalletGhost.Mesh(), false).lines();
        assertEquals(12, lines.stream().filter(line -> line.color() == WheelPalette.HONEY).count());
        assertEquals(12, lines.stream().filter(line -> line.color() == WorkshopOutline.PREVIEW).count());
        assertEquals(4, lines.stream().filter(line -> line.color() == MalletGhost.BORDER
                && Math.abs(line.y1() - line.y2()) >= 3).count());
    }
}
