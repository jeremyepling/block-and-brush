package net.j40climb.mallet.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.internal.toolkit.radial.RadialWheel;
import org.junit.jupiter.api.Test;

class WheelActionTest {
    @Test void sketchbookLibraryIsSeparateFromModeCycling() {
        var actions = WheelAction.forTool(Tool.SKETCHBOOK);
        assertEquals(List.of("mallet mode copy", "mallet mode cut", "mallet mode paste", ""),
                actions.stream().map(WheelAction::command).toList());
        assertSame(WheelAction.LIBRARY, actions.getLast());
        assertEquals("copy", Tool.SKETCHBOOK.shortcut());
        assertEquals("copy", Tool.SKETCHBOOK.select("paste","next"));
    }


    @Test
    void malletModesAndHistoryUseDistinctServerCommands() {
        assertEquals("mallet undo", WheelAction.UNDO.command());
        assertEquals("mallet redo", WheelAction.REDO.command());
        assertEquals(List.of("mallet mode outline", "mallet mode circle", "mallet mode extrude",
                        "mallet mode roof",
                        "mallet mode break", "mallet mode move", "mallet mode rectangle", "mallet mode cube"),
                WheelAction.forTool(Tool.MALLET).stream().map(WheelAction::command).toList());
    }

    @Test
    void brushWheelHasTwoModesAndOneImmediateSampleAction() {
        var actions = WheelAction.forTool(Tool.BRUSH);
        assertEquals(List.of("paint", "texture", "sample"),
                actions.stream().map(WheelAction::id).toList());
        assertEquals(List.of("mallet mode paint", "mallet mode texture"),
                actions.stream().limit(2).map(WheelAction::command).toList());
        assertSame(WheelAction.SAMPLE, actions.getLast());
        assertTrue(WheelAction.SAMPLE.command().isEmpty());
    }

    @Test
    void chiselHasFourModes() {
        assertEquals(List.of("mallet mode branch", "mallet mode form", "mallet mode cluster", "mallet mode trail"),
                WheelAction.forTool(Tool.CHISEL).stream().map(WheelAction::command).toList());
    }

    @Test
    void historyTilesAndWideFlicksStaySeparateFromTheRingAndCancelZones() {
        for (int radius = 96; radius <= 138; radius++) {
            var wheel = new RadialWheel(radius + 64, radius + 24, radius);
            for (boolean undo : new boolean[]{true, false}) {
                var target = new HistoryTarget(wheel, undo);
                int half = target.size() / 2;
                assertTrue(target.centerX() - half >= 0);
                for (int x = -half; x < half; x++) {
                    for (int y = -half; y < half; y++) {
                        assertTrue(target.contains(target.centerX() + x, target.centerY() + y));
                    }
                }
                int dy = undo ? -50 : 50;
                assertTrue(target.contains(0, wheel.cy() + dy));
                assertFalse(target.contains(0, wheel.cy() - dy));
                assertFalse(target.contains(0, wheel.cy()));
                assertFalse(target.contains(wheel.cx() * 2, wheel.cy() + dy));
                assertFalse(target.contains(wheel.cx() - 20, wheel.cy() + dy * 2));
                assertFalse(target.contains(wheel.cx() - radius, wheel.cy() + (undo ? -6 : 6)));
                assertFalse(target.contains(wheel.cx(), wheel.cy()));
            }
        }
    }

    @Test
    void malletLabelsFitTheAngledWedgesBelowTheirIcons() {
        var actions = WheelAction.forTool(Tool.MALLET);
        int[] widths = {36, 30, 42, 24, 30, 24, 52, 24};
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
    void labelsAndEntirePaintedAreaAreClickableOnAllWheels() {
        for (var tool : Tool.values()) {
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
