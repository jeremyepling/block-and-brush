package net.j40climb.mallet.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.internal.toolkit.radial.RadialWheel;
import org.junit.jupiter.api.Test;

class WheelActionTest {
    @Test
    void malletModesAndHistoryUseDistinctServerCommands() {
        assertEquals(List.of("mallet mode line", "mallet mode circle", "mallet mode extrude",
                        "mallet mode wall", "mallet mode roof",
                        "mallet mode break", "mallet mode opening", "mallet mode single", "mallet mode floor",
                        "mallet mode edit", "mallet undo", "mallet redo"),
                WheelAction.forTool(Tool.MALLET).stream().map(WheelAction::command).toList());
    }

    @Test
    void brushWheelHasNoConstructionModes() {
        assertEquals(List.of("mallet mode paint", "mallet mode texture", "mallet mode gradient",
                        "mallet mode weather", "mallet mode depth", "mallet mode sample",
                        "mallet mode single", "mallet undo", "mallet redo"),
                WheelAction.forTool(Tool.BRUSH).stream().map(WheelAction::command).toList());
        assertTrue(WheelAction.forTool(Tool.SHEARS).isEmpty());
    }

    @Test
    void malletLabelsFitTheAngledWedgesBelowTheirIcons() {
        var actions = WheelAction.forTool(Tool.MALLET);
        int[] widths = {18, 30, 42, 18, 24, 30, 39, 31, 26, 20, 24, 24};
        assertEquals(actions.size(), widths.length);
        for (int radius = 96; radius <= 138; radius++) {
            for (int i = 0; i < actions.size(); i++) {
                var wedge = new RadialWheel(0, 0, radius).wedge(i, actions.size());
                var label = WheelLabel.fit(wedge, widths[i], 9);
                assertTrue(label.scale() >= .75f);
                double half = widths[i] * label.scale() / 2;
                for (int y : new int[]{label.textY(), label.textY() + Math.round(9 * label.scale()) - 1}) {
                    for (int sign : new int[]{-1, 1}) {
                        assertTrue(wedge.painted(wedge.labelX() + sign * half, y), actions.get(i).id() + " at " + radius);
                    }
                }
            }
        }
    }

    @Test
    void labelsAndEntirePaintedAreaAreClickableOnBothWheels() {
        for (var tool : List.of(Tool.MALLET, Tool.BRUSH)) {
            int count = WheelAction.forTool(tool).size();
            boolean[][] painted = new boolean[192][192];
            for (int i = 0; i < count; i++) {
                var wedge = new RadialWheel(96, 96, 96).wedge(i, count);
                assertTrue(wedge.painted(wedge.labelX(), wedge.labelY()));
                assertFalse(wedge.contains(96, 96));
                assertFalse(wedge.contains(96, 0));
                if (i == 0) assertTrue(wedge.contains(96, 64));
                for (var row : wedge.spans()) {
                    assertTrue(row.x() < row.end());
                    for (int x = row.x(); x < row.end(); x++) {
                        assertTrue(wedge.contains(x + 0.5, row.y() + 0.5));
                        assertFalse(painted[x][row.y()]);
                        painted[x][row.y()] = true;
                    }
                }
                assertTrue(painted[wedge.labelX()][wedge.labelY()]);
            }
        }
    }
}
