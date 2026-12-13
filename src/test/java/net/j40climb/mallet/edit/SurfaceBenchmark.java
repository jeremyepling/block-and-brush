package net.j40climb.mallet.edit;

import java.util.*;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

/** Set WORKSHOP_BENCHMARK=1 and run with --tests '*SurfaceBenchmark'. No world, networking or rendering. */
class SurfaceBenchmark {
    private static final Point UP = new Point(0,1,0);
    private static final Cell WOOL = new Cell("minecraft:white_wool",null);
    private static volatile Map<Point,Cell> sink;

    @Test void scanAndRetarget() {
        if (!"1".equals(System.getenv("WORKSHOP_BENCHMARK"))) return;
        for (boolean wall : new boolean[]{false,true}) run(wall);
    }

    private static Point point(boolean wall, int a, int b) {
        return wall ? new Point(a,64+b,0) : new Point(a,64,b);
    }

    private void run(boolean wall) {
        Point normal = wall ? new Point(0,0,1) : UP;
        for (int side : new int[]{8,32,64,128,181}) {
            var world = new HashMap<Point,Cell>();
            for (int x=0; x<side; x++) for (int z=0; z<side; z++)
                world.put(point(wall,x,z),WOOL);
            long[] samples = new long[31];
            for (int i=-15; i<samples.length; i++) {
                Point start = point(wall,Math.floorMod(i,side),side/2);
                long before = System.nanoTime();
                sink = Extrusion.surface(start,normal,p -> world.getOrDefault(p,EMPTY),p -> !world.containsKey(p));
                long elapsed = System.nanoTime()-before;
                assertEquals(world.size(),sink.size());
                if (i>=0) samples[i] = elapsed;
            }
            Arrays.sort(samples);
            int hits = 0;
            long before = System.nanoTime();
            for (int i=0; i<100000; i++)
                if (Extrusion.reusable(sink,point(wall,i%side,side/2),i%10)) hits++;
            long lookup = System.nanoTime()-before;
            assertEquals(100000,hits);
            System.out.printf(Locale.ROOT,"surface %s %d median %.3f ms p95 %.3f ms member %.1f ns%n",
                    wall ? "wall" : "floor",world.size(),samples[15]/1e6,samples[29]/1e6,lookup/100000.0);
        }
    }
}
