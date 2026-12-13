package net.j40climb.mallet.edit;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import net.j40climb.mallet.brush.BrushSelection;
import net.j40climb.mallet.brush.SurfaceSamples;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class PersistenceTest {
    @TempDir Path root;

    @Test void repeatedCellsAndEvictionPreserveSchemaAndPreviousSnapshot() throws Exception {
        var store = new FileStore(root.resolve("history.json"));
        var id = new UUID(0,1);
        var changes = new ArrayList<Change>();
        var roof = Piece.roof(new Roof.Footprint(new Point(-1,65,2),new Point(20,65,25),
                new Roof(Roof.Style.HIP,3,1,0,0)));
        var before = new Cell("minecraft:oak_log[axis=x]",roof);
        var line = new Piece(id,Role.LINE);
        for (int i=0; i<300; i++) changes.add(new Change(new Point(-i,65,2),
                before,new Cell("minecraft:spruce_log[axis=z]",line,i)));
        var journal = new Journal().advance(id,false,Journal.Action.APPLY,new Plan("paint",changes),
                Map.of(),ignored -> Set.of());
        store.save(journal);
        assertEquals(new Gson().toJson(journal),Files.readString(store.path()));
        assertEquals(journal,store.load());

        Files.createDirectory(root.resolve("history.json.tmp"));
        assertThrows(IllegalStateException.class,() -> store.save(new Journal()));
        assertEquals(journal,store.load());
    }

    @Test void failedSampleWriteEvictsUnpublishedPaletteAndCanRetry() throws Exception {
        var p = new Point(-1,64,0);
        var up = new Point(0,1,0);
        var white = "minecraft:white_wool";
        var selection = BrushSelection.surface(Map.of(p,new Cell(white,null)),up);
        var samples = new SurfaceSamples(root);
        var original = new SurfaceSamples.Sample(List.of(white),true);
        var changed = new SurfaceSamples.Sample(List.of("minecraft:red_wool"),false);
        samples.remember(selection,"paint",original,Map.of());
        var blocker = Files.createDirectory(root.resolve("-1_0.json.gz.tmp"));
        var painted = Map.of(p,"minecraft:red_wool");
        assertThrows(IllegalStateException.class,() -> samples.remember(selection,"paint",changed,painted));
        assertEquals(original,samples.find(p,up,"paint",white));
        assertNull(new SurfaceSamples(root).find(p,up,"paint","minecraft:red_wool"));
        Files.delete(blocker);
        samples.remember(selection,"paint",changed,painted);
        assertEquals(changed,new SurfaceSamples(root).find(p,up,"paint","minecraft:red_wool"));
    }
}
