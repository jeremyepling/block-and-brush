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
        var path = root.resolve("overworld.json");
        var alex = UUID.randomUUID();
        var samples = SurfaceSamples.forPlayer(path,alex);
        var first = new Point(-1,70,0);
        var last = new Point(128,70,0);
        var cells = new LinkedHashMap<Point,Cell>();
        for (int i = -1; i <= 128; i++) cells.put(new Point(i,70,0),new Cell(WHITE,null));
        var surface = BrushSelection.surface(cells,FRONT);
        var gradient = new SurfaceSamples.Sample(List.of(WHITE,RED),false);
        samples.remember(surface,"texture",gradient,Map.of(last,RED));
        samples.remember(surface,"paint",new SurfaceSamples.Sample(List.of(BLUE),false),Map.of());
        var reopened = SurfaceSamples.forPlayer(path,alex);
        assertEquals(gradient,reopened.find(first,FRONT,"texture",WHITE));
        assertEquals(gradient,reopened.find(last,FRONT,"texture",RED));
        assertEquals(gradient,reopened.find(last,FRONT,"texture",WHITE));
        assertNull(reopened.find(last,FRONT,"texture",BLUE));
        assertNull(reopened.find(last,TOP,"texture",RED));
        assertNull(reopened.find(last,FRONT,"depth",RED));
        assertNull(SurfaceSamples.forPlayer(root.resolve("other/overworld.json"),alex).find(last,FRONT,"texture",RED));
        assertNull(SurfaceSamples.forPlayer(root.resolve("nether.json"),alex).find(last,FRONT,"texture",RED));
        assertNull(SurfaceSamples.forPlayer(path,UUID.randomUUID()).find(last,FRONT,"texture",RED));
    }
}
