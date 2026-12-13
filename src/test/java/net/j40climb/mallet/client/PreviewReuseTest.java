package net.j40climb.mallet.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PreviewReuseTest {
    @Test void firstPointTracksHitOrPlacementAndNeverCarvesMove() {
        var cursor = new FirstPoint();
        var p = new BlockPos(-4,90,8);
        var move = cursor.lines("move",p,Direction.WEST);
        assertEquals(12,move.size());
        assertTrue(move.stream().allMatch(l -> l.color() == WorkshopOutline.PREVIEW));
        assertSame(move,cursor.lines("move",p,Direction.UP));
        assertEquals(24,cursor.lines("break",p,Direction.WEST).size());
        for (var mode : List.of("circle","line")) {
            var above = cursor.lines(mode,p,Direction.UP);
            assertEquals(12,above.size());
            assertTrue(above.stream().allMatch(l -> l.y1() > 90.9));
            assertNotEquals(above,cursor.lines(mode,p,Direction.DOWN));
        }
        assertFalse(FirstPoint.supports("extrude"));
        assertFalse(FirstPoint.supports("roof"));
    }

    @Test void layerChangesOnlyRecheckTheNewLayerAndItsSharedFace() {
        Set<BlockPos> original = new HashSet<>(), added = new HashSet<>();
        for (int i=0; i<32; i++) {
            for (int j=0; j<10; j++) original.add(new BlockPos(i,j,0));
            added.add(new BlockPos(i,10,0));
        }
        var taller = new HashSet<>(original);
        taller.addAll(added);
        var seam = new HashSet<BlockPos>();
        added.forEach(p -> seam.add(p.below()));
        assertEquals(seam,MalletGhost.Mesh.dirty(taller,original,Set.of()));
        seam.addAll(added);
        assertEquals(seam,MalletGhost.Mesh.dirty(original,taller,Set.of()));
        assertTrue(MalletGhost.Mesh.dirty(original,original,Set.of()).isEmpty());
        assertEquals(5,MalletGhost.Mesh.dirty(original,original,Set.of(new BlockPos(4,5,0))).size());
        assertEquals(Set.of(new BlockPos(32,0,0),new BlockPos(31,0,0)),
                MalletGhost.Mesh.dirty(original,withEnd(original),Set.of()));
    }

    private Set<BlockPos> withEnd(Set<BlockPos> original) {
        var extended = new HashSet<>(original);
        extended.add(new BlockPos(32,0,0));
        return extended;
    }

    @Test void solidBoxShortcutMatchesFullTraceAndPreservesHoles() {
        var cells = new HashSet<BlockPos>();
        for (int x=-10; x<5; x++) for (int y=0; y<7; y++) for (int z=1; z<4; z++)
            cells.add(new BlockPos(x,y,z));
        for (int pass=0; pass<2; pass++) {
            var fresh = new ArrayList<Line>();
            var actual = new ArrayList<Line>();
            OutlineEdges.trace(fresh,List.copyOf(cells),42);
            OutlineEdges.trace(actual,cells,42);
            assertEquals(new HashSet<>(fresh),new HashSet<>(actual));
            assertEquals(pass==0,actual.size()==12);
            cells.remove(new BlockPos(0,6,2));
        }
    }

    @Test void translatedOutlineMatchesFreshTraceAndInvalidatesOnChanges() {
        var cache = new OutlineEdges.Cache();
        var previous = new ArrayList<Line>();
        for (int x : new int[]{0,0,5,-3,8,9}) {
            var cells = Set.of(new BlockPos(x,70,0),new BlockPos(x,70,1),
                    new BlockPos(x,71,x == 8 ? 1 : 0));
            var fresh = new ArrayList<Line>();
            var actual = new ArrayList<Line>();
            int color = x == 9 ? 42 : 17;
            OutlineEdges.trace(fresh,cells,color);
            cache.trace(actual,cells,color,x,0,0);
            if (x == 0 && !previous.isEmpty()) assertSame(previous.getFirst(),actual.getFirst());
            assertEquals(fresh.size(),actual.size());
            for (var l : fresh) assertTrue(actual.stream().anyMatch(a -> a.color() == l.color()
                    && Math.abs(a.x1()-l.x1()) < 1e-9 && Math.abs(a.x2()-l.x2()) < 1e-9
                    && a.y1()==l.y1() && a.y2()==l.y2() && a.z1()==l.z1() && a.z2()==l.z2()));
            previous = actual;
        }
    }
}
