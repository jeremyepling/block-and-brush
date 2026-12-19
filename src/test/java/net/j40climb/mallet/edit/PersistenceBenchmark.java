package net.j40climb.mallet.edit;

import java.nio.file.*;
import java.util.*;
import java.util.function.IntConsumer;
import net.j40climb.mallet.brush.BrushSettings;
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
            var entry = new Journal.Entry(false,plan,List.of(),null);
            var timeline = new Journal.Timeline(List.of(entry),List.of());
            var journal = new Journal(1,List.of(),Map.of(new UUID(0,1),timeline),Map.of());
            var store = new FileStore(root.resolve("history.json"));
            time("journal",size,i -> store.save(journal));
            assertEquals(journal,store.load());
            System.out.println("journal bytes " + Files.size(store.path()));
        }
    }

    @Test void multiplayerRoofWrites(@TempDir Path root) throws Exception {
        if (!"1".equals(System.getenv("WORKSHOP_BENCHMARK"))) return;
        // Four players each built and painted four 16x16 roofs, then undid a second paint pass.
        var members = new ArrayList<Journal.Member>();
        var timelines = new HashMap<UUID,Journal.Timeline>();
        var treatments = new HashMap<UUID,BrushSettings>();
        for (int player=1; player<=4; player++) {
            var undo = new ArrayList<Journal.Entry>();
            var redo = new ArrayList<Journal.Entry>();
            for (int index=1; index<=4; index++) {
                var start = new Point(index*32,64,player*32);
                var flat = new Roof(Roof.Style.FLAT,0,0,0,0);
                var roof = new Piece(new UUID(player,index),Role.ROOF,
                        new Roof.Footprint(start,start.offset(15,0,15),flat));
                var white = new Cell(WHITE.block(),roof);
                var red = new Cell(RED.block(),roof);
                var build = new ArrayList<Change>();
                var paint = new ArrayList<Change>();
                for (int x=0; x<16; x++) for (int z=0; z<16; z++) {
                    var p = start.offset(x,1,z);
                    build.add(new Change(p,EMPTY,white));
                    paint.add(new Change(p,white,red));
                    members.add(new Journal.Member(p,red));
                }
                var first = BrushSettings.defaults("paint",List.of(RED.block()),index);
                var second = BrushSettings.defaults("paint",List.of(WHITE.block()),index+1);
                treatments.put(roof.id(),first);
                var plan = new Plan("paint",paint);
                undo.add(new Journal.Entry(false,new Plan("roof",build),List.of(),null));
                undo.add(new Journal.Entry(false,plan,List.of(new Journal.Treatment(roof.id(),null,first)),null));
                redo.add(new Journal.Entry(false,plan.inverse(),List.of(new Journal.Treatment(roof.id(),first,second)),null));
            }
            timelines.put(new UUID(0,player),new Journal.Timeline(undo,redo));
        }
        var journal = new Journal(1,members,timelines,treatments);
        var store = new FileStore(root.resolve("roofs.json"));
        time("four-player roofs",members.size(),i -> store.save(journal));
        assertEquals(journal,store.load());
        System.out.println("four-player roof bytes " + Files.size(store.path()));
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
