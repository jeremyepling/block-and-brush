package net.j40climb.mallet.brush;

import java.nio.file.Path;
import java.util.*;
import net.j40climb.mallet.edit.Plan.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceSamplesTest {
    @TempDir Path root;
    static final Point FRONT = new Point(0,0,1), TOP = new Point(0,1,0);
    static final String WHITE = "minecraft:white_wool", RED = "minecraft:red_wool", BLUE = "minecraft:blue_wool";

    @Test void restoresOriginalPaletteFromPaintedEndAfterReload() {
        var path = root.resolve("overworld/alex");
        var samples = new SurfaceSamples(path);
        var first = new Point(-1,70,0);
        var last = new Point(128,70,0);
        var cells = new LinkedHashMap<Point,Cell>();
        for (int i = -1; i <= 128; i++) cells.put(new Point(i,70,0),new Cell(WHITE,null));
        var surface = BrushSelection.surface(cells,FRONT);
        var gradient = new SurfaceSamples.Sample(List.of(WHITE,RED),false);
        samples.remember(surface,"texture",gradient,Map.of(last,RED));
        samples.remember(surface,"paint",new SurfaceSamples.Sample(List.of(BLUE),false),Map.of());
        var reopened = new SurfaceSamples(path);
        assertEquals(gradient,reopened.find(first,FRONT,"texture",WHITE));
        assertEquals(gradient,reopened.find(last,FRONT,"texture",RED));
        assertEquals(gradient,reopened.find(last,FRONT,"texture",WHITE));
        assertNull(reopened.find(last,FRONT,"texture",BLUE));
        assertNull(reopened.find(last,TOP,"texture",RED));
        assertNull(reopened.find(last,FRONT,"depth",RED));
        assertNull(new SurfaceSamples(root.resolve("nether/alex")).find(last,FRONT,"texture",RED));
        assertNull(new SurfaceSamples(root.resolve("overworld/sam")).find(last,FRONT,"texture",RED));
    }

    @Test void newStrokeUsesLockThenHistoryThenClickedBlock() {
        for (String mode : List.of("paint","depth","texture")) {
            var control = BrushSettings.defaults(mode,List.of(RED),29);
            var previous = new SurfaceSamples.Sample(List.of(BLUE),false);
            var fresh = control.startStroke(WHITE,65,true,null,null);
            assertEquals(WHITE,fresh.mix().getFirst());
            assertEquals(mode.equals("texture") ? 4 : 1,fresh.mix().size());
            assertEquals(List.of(BLUE),fresh.startStroke(WHITE,144,true,null,previous).mix());
            assertEquals(List.of(RED),fresh.startStroke(WHITE,144,true,control,previous).mix());
            assertEquals(29,fresh.seed());
        }
    }
}
