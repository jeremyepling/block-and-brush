package net.j40climb.mallet.edit;

import java.nio.file.*;
import java.util.*;
import java.util.function.IntConsumer;
import net.j40climb.mallet.brush.BrushSelection;
import net.j40climb.mallet.brush.SurfaceSamples;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt in with WORKSHOP_BENCHMARK=1. Measure synchronous replacement including serialization and close. */
class PersistenceBenchmark {
    private static final Point UP = new Point(0,1,0);
    private static final Cell WHITE = new Cell("minecraft:white_wool",null);
    private static final Cell RED = new Cell("minecraft:red_wool",null);

    @Test void snapshotWrites(@TempDir Path root) throws Exception {
        if (!"1".equals(System.getenv("WORKSHOP_BENCHMARK"))) return;
        for (int size : new int[]{64,4096,32768}) {
            var cells = new LinkedHashMap<Point,Cell>();
            for (int i=0; i<size; i++) cells.put(new Point(i%128,64,i/128),WHITE);
            var changes = cells.keySet().stream().map(p -> new Change(p,WHITE,RED)).toList();
            var plan = new Plan("paint",changes);
            var journal = new Journal().advance(new UUID(0,1),false,Journal.Action.APPLY,plan,
                    Map.of(),ignored -> Set.of());
            var store = new FileStore(root.resolve("history.json"));
            time("journal",size,i -> store.save(journal));
            assertEquals(journal,store.load());
            System.out.println("journal bytes " + Files.size(store.path()));

            var selection = BrushSelection.surface(cells,UP);
            var path = root.resolve("pages-"+size);
            var samples = new SurfaceSamples(path);
            var red = new SurfaceSamples.Sample(List.of(RED.block()),false);
            var white = new SurfaceSamples.Sample(List.of(WHITE.block()),false);
            var painted = new HashMap<Point,String>();
            cells.keySet().forEach(p -> painted.put(p,RED.block()));
            time("samples",size,i -> samples.remember(selection,"paint",i%2==0 ? red : white,
                    i%2==0 ? painted : Map.of()));
            var reopened = new SurfaceSamples(path);
            for (var p : cells.keySet()) assertEquals(red,reopened.find(p,UP,"paint",RED.block()));
            long bytes = 0;
            try (var files = Files.list(path)) {
                for (var file : files.toList()) bytes += Files.size(file);
            }
            System.out.println("sample bytes " + bytes);
        }
    }

    private static void time(String label, int size, IntConsumer write) {
        var times = new long[31];
        for (int i=-10; i<times.length; i++) {
            long start = System.nanoTime();
            write.accept(i);
            long elapsed = System.nanoTime()-start;
            if (i>=0) times[i] = elapsed;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT,"%s %d median %.3f ms p95 %.3f ms%n",label,size,times[15]/1e6,times[29]/1e6);
    }
}
