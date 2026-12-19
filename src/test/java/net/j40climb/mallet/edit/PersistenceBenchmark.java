package net.j40climb.mallet.edit;

import java.nio.file.*;
import java.util.*;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt in with WORKSHOP_BENCHMARK=1. Measure synchronous replacement including serialization and close. */
class PersistenceBenchmark {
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
