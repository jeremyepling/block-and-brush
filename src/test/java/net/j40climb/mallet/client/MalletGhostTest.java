package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Set;
import java.util.Map;
import java.util.List;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.edit.Plan.*;
import net.j40climb.mallet.edit.Roof;
import net.j40climb.mallet.edit.RoofEdit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MalletGhostTest {
    @Test void rotatedOrPastedHandlesStayOnTheServerDestination() {
        var source = BlockPos.ZERO;
        var near = source.south();
        var far = source.south(3);
        for (var mode : List.of("move", "paste")) {
            var preview = new MalletPreview(mode,mode,Direction.NORTH,1,1,4,1,0,0,0,
                    List.of(far,near),List.of(),List.of(),Map.of(),Map.of(),Map.of(),true,"",
                    List.of(),List.of(far),false,List.of(),List.of(),Map.of(source,Direction.EAST),null);
            assertEquals(near,MalletGhost.destination(preview,source));
            assertEquals(List.of(far),preview.moveReplacements());
            var mesh = new MalletGhost.Mesh();
            var rotating = MalletGhost.build(preview,null,mesh,true);
            var moving = MalletGhost.build(preview,Direction.EAST,mesh,true);
            assertEquals(10,moving.lines().size()-rotating.lines().size());
            assertTrue(rotating.lines().stream().anyMatch(line -> line.color() == MalletGhost.CUT));
        }
    }


    @Test void lookingAwayDropsOnlyTheHoverBoundary() {
        var source = BlockPos.ZERO;
        var hover = source.east(5);
        for (var stop : ExtrudeStop.values()) {
            var aimed = new MalletPreview("extrude","extrude",Direction.NORTH,1,2,1,0,0,0,0,
                    List.of(source.above(),source.above(2)),List.of(),List.of(),Map.of(),
                    Map.of("minecraft:white_wool",2),Map.of("minecraft:white_wool",4),false,"",
                    List.of(),List.of(),false,List.of(source),List.of(hover),Map.of(source,Direction.UP),null,null,stop);
            var mesh = new MalletGhost.Mesh();
            var before = MalletGhost.build(aimed,Direction.NORTH,mesh,false);
            var away = aimed.withoutCandidate();
            assertEquals(stop, away.stop());
            assertTrue(away.candidate().isEmpty());
            assertEquals(List.of(source),away.selected());
            assertEquals(aimed.arrows(),away.arrows());
            assertEquals(aimed.costs(),away.costs());
            assertEquals(aimed.stock(),away.stock());
            assertEquals(aimed.height(),away.height());
            var after = MalletGhost.build(away,Direction.NORTH,mesh,false);
            assertEquals(12,before.lines().size()-after.lines().size());
            assertTrue(after.lines().stream().allMatch(line -> Math.max(line.x1(),line.x2()) < 2));
            assertEquals(before,MalletGhost.build(aimed,Direction.NORTH,mesh,false));
        }
    }

    @Test void moveCornersStayPurpleAndOnlyDisplacedDestinationsGetCrosses() {
        var start = BlockPos.ZERO;
        var end = start.east();
        var occupied = end.east();
        var source = List.of(start,end);
        for (var selection : List.of(List.of(start),source)) {
            var picking = move(selection,0,List.of(start),"");
            var ghost = MalletGhost.build(picking,Direction.EAST,new MalletGhost.Mesh(),false);
            assertEquals(12,ghost.lines().size());
            assertTrue(ghost.lines().stream().allMatch(line -> line.color() == 0xffac72ed));
            assertTrue(picking.moveReplacements().isEmpty());
        }
        var shifted = move(source,1,List.of(occupied),"");
        var ghost = MalletGhost.build(shifted,Direction.EAST,new MalletGhost.Mesh(),true);
        var expected = new ArrayList<WorkshopTarget.Line>();
        OutlineEdges.trace(expected,source,WorkshopOutline.PREVIEW);
        // The box shortcut and the general tracer enumerate identical edges in different orders.
        var purple = ghost.lines().stream().filter(l -> l.color() == WorkshopOutline.PREVIEW).toList();
        assertEquals(expected.size(),purple.size());
        assertEquals(Set.copyOf(expected),Set.copyOf(purple));
        var red = new ArrayList<WorkshopTarget.Line>();
        OutlineEdges.trace(red,List.of(occupied),MalletGhost.CUT);
        MalletGhost.crosses(red,Set.of(occupied));
        assertEquals(red,ghost.lines().stream().filter(l -> l.color() == MalletGhost.CUT).toList());
        assertTrue(move(source,1,List.of(occupied),"Protected").moveReplacements().isEmpty());
        assertTrue(move(source,1,List.of(),"").moveReplacements().isEmpty());
    }

    private static MalletPreview move(List<BlockPos> source, int dx, List<BlockPos> replaced, String error) {
        return new MalletPreview("move","move",Direction.NORTH,source.size(),1,1,0,dx,0,0,
                source.stream().map(p -> p.offset(dx,0,0)).toList(),dx == 0 ? List.of() : List.of(source.getFirst()),
                List.of(),Map.of(),Map.of(),Map.of(),true,error,List.of(),replaced,false,
                source,List.of(),Map.of(source.getFirst(),Direction.EAST),null);
    }

    @Test void roofHoverOutlinesOnlyRemainingMembersAndExpiresOutsideThePiece() {
        var start = new Point(0,63,0);
        var end = start.offset(4,0,4);
        var roof = Roof.defaults(start,end,0);
        var piece = Piece.roof(new Roof.Footprint(start,end,roof));
        var eave = start.offset(-1,1,0);
        var white = new Cell("minecraft:white_wool",piece);
        var live = Map.of(eave,white,eave.offset(0,0,1),white.painted("minecraft:red_wool"),
                eave.offset(0,0,3),white);
        var saved = RoofEdit.preview(piece,live,roof,p -> fail("Hover must not infer nearby blocks"));
        var blocks = saved.footprint().stream().map(p -> new BlockPos(p.x(),p.y(),p.z())).toList();
        var hover = snapshot("edit",roof,blocks);
        var ghost = MalletGhost.build(hover,Direction.NORTH,new MalletGhost.Mesh(),false);
        assertTrue(ghost.faces().isEmpty());
        // A continuous two-block run plus a separate block. No seams, fill or direction arrow.
        assertEquals(24,ghost.lines().size());
        assertTrue(ghost.lines().stream().allMatch(line -> line.color() == 0xffac72ed));
        assertTrue(ghost.lines().stream().allMatch(line -> Math.max(line.z1(),line.z2()) < 2.01
                || Math.min(line.z1(),line.z2()) > 2.99));
        for (var block : blocks) assertFalse(MalletGhost.leftRoof(hover,block));
        assertTrue(MalletGhost.leftRoof(hover,new BlockPos(-1,64,2)));
        assertTrue(MalletGhost.leftRoof(hover,new BlockPos(-2,64,0)));
        assertTrue(MalletGhost.leftRoof(hover,null));
        assertFalse(MalletGhost.roofHover(hover,true));
        var building = snapshot("roof",roof,blocks);
        assertFalse(MalletGhost.roofHover(building,false));
        assertFalse(MalletGhost.leftRoof(building,null));
    }

    private static MalletPreview snapshot(String mode, Roof roof, List<BlockPos> members) {
        return new MalletPreview(mode,"roof",Direction.NORTH,7,1,7,3,0,0,0,members,List.of(),List.of(),
                Map.of(),Map.of(),Map.of(),true,"Nothing to change",List.of(),List.of(),false,
                List.of(),List.of(),Map.of(),roof);
    }

    @Test void extrusionArrowFollowsTheFaceBeyondPlacementsAndStaysOnTheSourceForCarving() {
        var source = new BlockPos(-3,64,5);
        for (var normal : Direction.values()) {
            var outer = source.relative(normal,3);
            for (int distance : new int[]{0,3,-2}) {
                var lines = new ArrayList<WorkshopTarget.Line>();
                MalletGhost.extrusionArrow(lines,source,normal,distance,Set.of(outer));
                var shaft = lines.getFirst();
                var face = distance > 0 ? outer : source;
                assertEquals(face.getX() + .5 + .51 * normal.getStepX(),shaft.x1(),1e-6);
                assertEquals(face.getY() + .5 + .51 * normal.getStepY(),shaft.y1(),1e-6);
                assertEquals(face.getZ() + .5 + .51 * normal.getStepZ(),shaft.z1(),1e-6);
                assertEquals(normal.getStepX(),shaft.x2()-shaft.x1(),1e-6);
                assertEquals(normal.getStepY(),shaft.y2()-shaft.y1(),1e-6);
                assertEquals(normal.getStepZ(),shaft.z2()-shaft.z1(),1e-6);
                assertEquals(5,lines.stream().distinct().count());
                assertEquals(distance < 0 ? WheelPalette.HONEY : 0xff38f5ff,shaft.color());
            }
        }
    }

    @Test void negativeDepthShowsOnlyTheAirSliceBeyondEachSelectedRun() {
        var start = new BlockPos(-2,64,3);
        for (var normal : Direction.values()) {
            var inward = normal.getOpposite();
            var next = start.relative(inward);
            var side = start.relative(normal.getAxis() == Direction.Axis.X ? Direction.UP : Direction.EAST);
            var removed = Set.of(start,next,side);
            for (int height : new int[]{1,0,-1})
                assertTrue(MalletGhost.airLayer(removed,normal,height,p -> fail("No air at this depth")).isEmpty());
            assertEquals(Set.of(side.relative(inward)),MalletGhost.airLayer(removed,normal,-2,p -> true));
            var target = start.relative(inward,2);
            assertEquals(Set.of(target),MalletGhost.airLayer(removed,normal,-3,target::equals));
            assertTrue(MalletGhost.airLayer(removed,normal,-3,p -> false).isEmpty());
            var reads = new ArrayList<BlockPos>();
            var layer = MalletGhost.airLayer(removed,normal,-300,reads::add);
            assertEquals(2,reads.size());
            assertEquals(Set.of(start.relative(inward,299),side.relative(inward,299)),layer);
            assertEquals(Set.of(start,next,side),removed);
        }
    }

    @Test void crossesCoverOnlyExposedFaces() {
        var lines = new ArrayList<WorkshopTarget.Line>();
        MalletGhost.crosses(lines, Set.of(BlockPos.ZERO, BlockPos.ZERO.above()));
        assertEquals(20, lines.size());
        for (var line : lines) {
            assertEquals(0xffff3030, line.color());
            assertFalse(line.y1() == line.y2() && Math.abs(line.y1() - 1) < .01);
            assertEquals(2, (line.x1() != line.x2() ? 1 : 0)
                    + (line.y1() != line.y2() ? 1 : 0) + (line.z1() != line.z2() ? 1 : 0));
        }
        assertEquals(20, lines.stream().distinct().count());
    }
}
