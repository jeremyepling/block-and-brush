package net.j40climb.mallet.edit;

import java.util.*;
import net.j40climb.mallet.Tool.Tier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.MalletPlanner.*;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class MalletPlannerTest {
    private static final Point ORIGIN = new Point(-5,70,8);
    private static final String WOOL = "minecraft:white_wool", RED = "minecraft:red_wool";
    private final Map<Point,Cell> world = new LinkedHashMap<>();

    @Test void extensionDoesNotPreferAnAlphabeticallyEarlierMaterial() {
        var white = new Cell(WOOL,null);
        var red = new Cell(RED,null);
        assertEquals(WOOL, dominant(List.of(white,red)));
        assertEquals(RED, dominant(List.of(red,white)));
        assertEquals(RED, dominant(List.of(white,red,red)));
    }

    private Cell read(Point p) { return world.getOrDefault(p,EMPTY); }

    private void execute(Plan plan) {
        for (Change c : plan.changes()) {
            assertEquals(c.before(),read(c.point()));
            if (c.after().equals(EMPTY)) world.remove(c.point());
            else world.put(c.point(),c.after());
        }
    }

    private Preview build(String mode, Settings settings) {
        return preview(mode,ORIGIN,0,-1,WOOL,Tier.BASIC,settings,List.of(),this::read);
    }

    private Preview edit(Settings settings) {
        return preview("edit",world.keySet().iterator().next(),0,-1,null,Tier.BASIC,settings,world.keySet(),this::read);
    }

    @Test void evenSpansFavorTheRightAndExtendForwardAcrossAllFacings() {
        for (int[] d : List.of(new int[]{0,-1},new int[]{0,1},new int[]{1,0},new int[]{-1,0})) {
            int dx = d[0], dz = d[1];
            var size = new Settings(4,1,2,1,0,0,0);
            var roof = preview("roof",ORIGIN,dx,dz,WOOL,Tier.BASIC,size,List.of(),this::read);
            assertEquals(8,roof.requirePlan().changes().size());
            for (int i = -1; i <= 2; i++) for (int j = 0; j < 2; j++) {
                int rise = i == 0 || i == 1 ? 1 : 0;
                assertTrue(roof.footprint().contains(ORIGIN.offset(-dz*i + dx*j,rise,dx*i + dz*j)));
            }
        }
    }

    @Test void freshPlacementsKeepSignedDistanceAcrossTurnsAndNewAnchors() {
        Point anchor = ORIGIN.offset(7,2,-3);
        for (String shape : List.of("wall","floor","roof")) {
            var compact = adjust(shape,Tier.BASIC,Settings.DEFAULT,"preset",1);
            for (int distance : List.of(-2,2)) {
                var north = adjust(shape,Tier.BASIC,compact,"moveZ",-distance);
                for (int[] d : List.of(new int[]{0,-1},new int[]{0,1},new int[]{1,0},new int[]{-1,0})) {
                    int dx = d[0], dz = d[1];
                    var turned = north.reorient(0,-1,dx,dz);
                    assertEquals(compact,turned.withoutMove());
                    var view = preview(shape,anchor,dx,dz,WOOL,Tier.BASIC,turned,List.of(),this::read);
                    var expected = new HashSet<Point>();
                    for (int i = -1; i <= 1; i++) {
                        int rise = shape.equals("roof") && i == 0 ? 1 : 0;
                        for (int j = 0; j < (shape.equals("wall") ? 2 : 3); j++) {
                            int forward = distance + (shape.equals("wall") ? 0 : j);
                            int up = shape.equals("wall") ? j : rise;
                            expected.add(anchor.offset(dx*forward - dz*i,up,dz*forward + dx*i));
                        }
                    }
                    assertEquals(expected,view.footprint());
                    assertEquals(Map.of(WOOL,expected.size()),view.requirePlan().costs());
                }
            }
        }
    }

    @Test void placementOffsetsCanExceedPresetsButCannotShiftCutsOrSingleBlocks() {
        for (Tier tier : Tier.values()) {
            for (int sign : List.of(-1,1)) {
                var moved = adjust("wall",tier,Settings.DEFAULT,"moveZ",sign * 128);
                assertEquals(sign * 128,moved.moveZ());
                var view = preview("wall",ORIGIN,0,-1,WOOL,tier,moved,List.of(),this::read);
                assertTrue(view.valid());
                assertTrue(view.footprint().contains(ORIGIN.offset(0,0,sign * 128)));
            }
        }
        assertFalse(build("wall",new Settings(1,1,1,0,0,1,-1)).valid());
        assertFalse(build("roof",new Settings(3,1,1,1,1,0,-1)).valid());
        for (String mode : List.of("opening","single","break","grow")) {
            var shifted = new Settings(1,1,1,0,0,0,-1);
            var view = preview(mode,ORIGIN,0,-1,WOOL,Tier.BASIC,shifted,List.of(),p -> {
                throw new AssertionError("Read a cell for an invalid offset in " + mode);
            });
            assertFalse(view.valid());
        }
    }

    @Test void shiftedWallChecksTheDestinationAndOnlyChargesForTheNewCells() {
        Point target = ORIGIN.offset(0,0,-2);
        var moved = new Settings(3,2,1,0,0,0,-2);
        world.put(ORIGIN,new Cell(RED,null));
        world.put(target,new Cell(RED,null));
        var blocked = build("wall",moved);
        assertEquals(Set.of(target),blocked.blocked());
        assertEquals(Map.of(WOOL,5),blocked.costs());
        assertFalse(blocked.placements().containsKey(target));
        execute(blocked.requirePlan());
        assertEquals(RED,read(target).block());
        execute(blocked.requirePlan().inverse());
        assertEquals(Map.of(ORIGIN,new Cell(RED,null),target,new Cell(RED,null)),world);
        world.remove(target);
        var plan = build("wall",moved).requirePlan();
        assertEquals(Map.of(WOOL,6),plan.costs());
        execute(plan);
        assertEquals(WOOL,read(target).block());
        assertEquals(RED,read(ORIGIN).block());
        execute(plan.inverse());
        assertEquals(Map.of(ORIGIN,new Cell(RED,null)),world);
    }

    @Test void constructionNeverClaimsOccupiedCellsEvenIfTheyMatchTheMaterial() {
        for (String mode : List.of("wall","floor","roof")) {
            world.clear();
            var points = build(mode,Settings.DEFAULT).footprint();
            var existing = new Cell(WOOL,Piece.create(Role.WALL));
            points.stream().limit(2).forEach(p -> world.put(p,existing));
            var before = Map.copyOf(world);
            var proposal = build(mode,Settings.DEFAULT);
            assertEquals(before.keySet(),proposal.blocked());
            assertEquals(Map.of(WOOL,points.size()-2),proposal.costs());
            var plan = proposal.requirePlan();
            execute(plan);
            var full = build(mode,Settings.DEFAULT);
            assertFalse(full.valid());
            assertEquals(points,full.blocked());
            assertTrue(full.costs().isEmpty());
            execute(plan.inverse());
            assertEquals(before,world);
            execute(plan);
            before.forEach((p,cell) -> assertEquals(cell,read(p)));
        }
    }

    @Test void presetsStillCycleAndScrollingCanGrowBeyondThemWhileKeepingRoofPitchValid() {
        for (Tier tier : Tier.values()) {
            for (String shape : List.of("wall","floor","roof","opening")) {
                var full = defaults(shape,tier);
                var small = adjust(shape,tier,full,"preset",1);
                var medium = adjust(shape,tier,small,"preset",1);
                assertTrue(small.width() < medium.width() && medium.width() < full.width());
                assertEquals(full,adjust(shape,tier,medium,"preset",1));
                assertEquals(medium,adjust(shape,tier,full,"preset",-1));
                assertEquals(MAX_CELLS,adjust(shape,tier,small,"width",Integer.MAX_VALUE).width());
                assertEquals(full.width()+20,adjust(shape,tier,full,"width",20).width());
            }
            var narrow = adjust("roof",tier,defaults("roof",tier),"width",-100);
            assertEquals(3,narrow.width());
            assertEquals(1,narrow.rise());
            assertEquals(narrow,adjust("roof",tier,narrow,"rise",10));
            assertEquals(1,adjust("floor",tier,Settings.DEFAULT,"length",-100).length());
            assertEquals(1,adjust("wall",tier,Settings.DEFAULT,"height",-100).height());
            assertEquals(20,adjust("floor",tier,Settings.DEFAULT,"length",20-tier.width).length());
            assertEquals(20,adjust("wall",tier,Settings.DEFAULT,"height",20-tier.wallHeight).height());
        }
        assertFalse(build("roof",new Settings(4,1,4,2,0,0,0)).valid());
        assertFalse(build("floor",new Settings(4,1,4,0,1,0,0)).valid());
    }

    @Test void basicMalletCanBuildAndMoveLargePiecesWithExactUndo() {
        for (var mode : List.of("wall","roof","floor")) {
            var size = switch (mode) {
                case "wall" -> new Settings(65,64,1,0,0,0,0);
                case "roof" -> new Settings(65,1,64,32,0,0,0);
                default -> new Settings(65,1,64,0,0,0,0);
            };
            var placement = build(mode,size).requirePlan();
            assertEquals(Map.of(WOOL,4160),placement.costs());
            execute(placement);
            var before = Map.copyOf(world);
            var move = edit(new Settings(0,0,0,0,80,20,80)).requirePlan();
            assertTrue(move.costs().isEmpty());
            assertEquals(8320,move.changes().size());
            execute(move);
            before.forEach((p,c) -> assertEquals(c,read(p.offset(80,20,80))));
            execute(move.inverse());
            assertEquals(before,world);
            execute(placement.inverse());
            assertTrue(world.isEmpty());
        }
    }

    @Test void oversizedDimensionsAreRejectedBeforeProjectionOrWorldReads() {
        for (var size : List.of(new Settings(MAX_CELLS,2,1,0,0,0,0),
                new Settings(1,MAX_HEIGHT+1,1,0,0,0,0),
                new Settings(Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE,0,0,0,0))) {
            var view = preview("wall",ORIGIN,0,-1,WOOL,Tier.BASIC,size,List.of(),p -> {
                throw new AssertionError("Read an oversized wall");
            });
            assertFalse(view.valid());
            assertTrue(view.costs().isEmpty());
        }
    }

    @Test void disjointMoveCanExceedChangeBudgetEvenWhenBothFootprintsFit() {
        execute(build("floor",new Settings(129,1,128,0,0,0,0)).requirePlan());
        var move = edit(new Settings(0,0,0,0,200,0,0));
        assertFalse(move.valid());
        assertTrue(move.costs().isEmpty());
        assertTrue(edit(new Settings(0,0,0,0,1,0,0)).valid());
    }

    @Test void previewKeepsAllTargetsAndExactRequirementsThroughObstaclesAndUnsupportedStates() {
        Point other = ORIGIN.offset(2,3,0);
        world.put(ORIGIN,new Cell(RED,null));
        var view = preview("wall",ORIGIN,0,-1,WOOL,Tier.BASIC,Settings.DEFAULT,List.of(),p -> {
            if (p.equals(other)) throw new IllegalStateException("Outside loaded world");
            return read(p);
        });
        assertEquals(Set.of(ORIGIN,other),view.blocked());
        assertEquals(20,view.footprint().size());
        assertEquals(18,view.placements().size());
        assertTrue(java.util.Collections.disjoint(view.blocked(),view.placements().keySet()));
        assertEquals(Set.of(WOOL),Set.copyOf(view.placements().values()));
        assertEquals(Map.of(WOOL,18),view.costs());
        assertThrows(IllegalStateException.class,view::requirePlan);
        var missing = preview("wall",ORIGIN,0,-1,null,Tier.BASIC,Settings.DEFAULT,List.of(),this::read);
        assertEquals(view.footprint(),missing.footprint());
        assertTrue(missing.costs().isEmpty());
        assertTrue(missing.placements().isEmpty());
        assertFalse(missing.valid());
    }

    @Test void breakBoxIncludesBothCornersAndInteriorAcrossPiecesAndRestoresExactCells() {
        Point end = ORIGIN.offset(-4,3,-5), inside = ORIGIN.offset(-1,2,-2), outside = end.offset(0,1,0);
        world.put(ORIGIN,new Cell("minecraft:oak_log[axis=x]",Piece.create(Role.WALL)));
        world.put(end,new Cell(RED,Piece.create(Role.LINE),3));
        world.put(inside,new Cell("minecraft:oak_log[axis=y]",null));
        world.put(outside,new Cell(WOOL,null));
        var before = Map.copyOf(world);
        var view = box(ORIGIN,end,Tier.BASIC,this::read);
        assertEquals("break",view.shape());
        assertEquals(new Settings(5,4,6,0,0,0,0),view.resolved());
        assertEquals(Set.of(ORIGIN,end,inside),view.removed());
        assertEquals(view.removed(),view.footprint());
        assertTrue(view.blocked().isEmpty());
        assertTrue(view.placements().isEmpty());
        assertEquals(Map.of("minecraft:oak_log",-2,RED,-1),view.costs());
        var plan = view.requirePlan();
        assertEquals("break",plan.operation());
        assertEquals(plan,box(end,ORIGIN,Tier.BASIC,this::read).requirePlan());
        execute(plan);
        assertEquals(Map.of(outside,before.get(outside)),world);
        assertFalse(box(ORIGIN,end,Tier.BASIC,this::read).valid());
        execute(plan.inverse());
        assertEquals(before,world);
        assertEquals(Set.of(inside),box(inside,inside,Tier.BASIC,this::read).removed());
    }

    @Test void breakBoxRejectsTheEntireSelectionWhenAnyCellIsUnavailable() {
        Point end = ORIGIN.offset(2,0,0), middle = ORIGIN.offset(1,0,0);
        world.put(ORIGIN,new Cell(WOOL,null));
        world.put(end,new Cell(RED,null));
        for (String error : List.of("Outside loaded world","Unsupported block")) {
            var view = box(ORIGIN,end,Tier.BASIC,p -> {
                if (p.equals(middle)) throw new IllegalStateException(error);
                return read(p);
            });
            assertEquals(Set.of(middle),view.blocked());
            assertEquals(Set.of(ORIGIN,end),view.removed());
            assertEquals(error,view.error());
            assertThrows(IllegalStateException.class,view::requirePlan);
        }
        assertEquals(2,box(ORIGIN,end,Tier.BASIC,this::read).requirePlan().changes().size());
    }

    @Test void breakBoxChecksInclusiveVolumeBeforeReadingEvenAtIntegerExtremes() {
        var min = new Point(Integer.MIN_VALUE,0,0);
        for (Point end : List.of(min.offset(MAX_CELLS / 2,1,0),min.offset(0,MAX_HEIGHT,0),
                new Point(Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE))) {
            assertFalse(box(min,end,Tier.BASIC,p -> {
                throw new AssertionError("Read an oversized box");
            }).valid());
        }
    }

    @Test void openingRejectsAirAndAdjacentPiecesTogetherWithoutOfferingTheirRefunds() {
        execute(build("wall",Settings.DEFAULT).requirePlan());
        Point air = ORIGIN.offset(0,1,0), other = ORIGIN.offset(1,1,0);
        world.remove(air);
        world.put(other,new Cell(RED,Piece.create(Role.WALL)));
        var cut = build("opening",new Settings(2,2,1,0,0,0,0));
        assertFalse(cut.valid());
        assertEquals(Set.of(air,other),cut.blocked());
        assertEquals(Set.of(ORIGIN,ORIGIN.offset(1,0,0)),cut.removed());
        assertEquals(4,cut.footprint().size());
        assertEquals(Map.of(WOOL,-2),cut.costs());
    }

    @Test void aReadFailureWithoutAMessageStillBlocksThePlan() {
        var result = preview("single",ORIGIN,0,-1,WOOL,Tier.BASIC,Settings.DEFAULT,List.of(),p -> {
            throw new IllegalStateException("");
        });
        assertFalse(result.valid());
        assertFalse(result.error().isBlank());
        assertEquals(Set.of(ORIGIN),result.blocked());
    }

    @Test void extendingAMixedPieceUsesTheSameFullBlockFromEitherEnd() {
        execute(build("wall",new Settings(3,1,1,0,0,0,0)).requirePlan());
        Point left = ORIGIN.offset(-1,0,0);
        world.put(left,read(left).painted(RED));
        String stair = "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]";
        world.put(ORIGIN,read(ORIGIN).painted(stair));
        var grow = new Settings(4,1,1,0,0,0,0);
        assertEquals(Map.of(ORIGIN.offset(2,0,0),RED),edit(grow).placements());
        var a = edit(grow).requirePlan();
        var b = preview("edit",ORIGIN.offset(1,0,0),0,-1,null,Tier.BASIC,grow,
                world.keySet(),this::read).requirePlan();
        assertEquals(a,b);
        assertEquals(Map.of(RED,1),a.costs());
        world.replaceAll((point,cell) -> cell.painted(stair));
        assertEquals(Map.of(ORIGIN.offset(2,0,0),stair),edit(grow).placements());
        assertTrue(edit(new Settings(0,0,0,0,0,1,0)).requirePlan().costs().isEmpty());
    }

    @Test void shrinkExtendAndUndoKeepWallIdentityAndOpeningWithExactNetItemExchange() {
        execute(build("wall",Settings.DEFAULT).requirePlan());
        var piece = read(ORIGIN).piece();
        var cut = build("opening",Settings.DEFAULT);
        assertTrue(cut.placements().isEmpty());
        execute(cut.requirePlan());
        Point painted = ORIGIN.offset(-2,3,0);
        world.put(painted,read(painted).painted(RED));
        var before = Map.copyOf(world);
        var shrink = edit(new Settings(4,0,0,0,0,0,0));
        assertEquals(Map.of(WOOL,-3,RED,-1),shrink.costs());
        assertEquals(4,shrink.removed().size());
        assertEquals(10,shrink.footprint().size());
        execute(shrink.requirePlan());
        var extend = edit(new Settings(5,0,0,0,0,0,0));
        assertEquals(Map.of(WOOL,4),extend.costs());
        execute(extend.requirePlan());
        assertEquals(14,world.size());
        assertEquals(EMPTY,read(ORIGIN));
        assertEquals(new Cell(WOOL,piece),read(painted));
        execute(extend.requirePlan().inverse());
        execute(shrink.requirePlan().inverse());
        assertEquals(before,world);
    }

    @Test void overlappingFloorMoveCarriesPaintExactStatesAndHolesWithoutInventoryChanges() {
        execute(build("floor",Settings.DEFAULT).requirePlan());
        world.remove(ORIGIN.offset(1,0,-1));
        world.put(ORIGIN,read(ORIGIN).painted("minecraft:oak_log[axis=x]"));
        var before = Map.copyOf(world);
        var move = edit(new Settings(0,0,0,0,1,0,0));
        assertEquals(6,move.removed().size());
        assertEquals(24,move.footprint().size());
        assertEquals("minecraft:oak_log[axis=x]",move.placements().get(ORIGIN.offset(1,0,0)));
        assertTrue(java.util.Collections.disjoint(move.removed(),move.placements().keySet()));
        assertFalse(move.placements().containsKey(ORIGIN.offset(2,0,-1)));
        assertTrue(move.requirePlan().costs().isEmpty());
        execute(move.requirePlan());
        before.forEach((p,cell) -> assertEquals(cell,read(p.offset(1,0,0))));
        assertEquals(24,world.size());
        execute(move.requirePlan().inverse());
        assertEquals(before,world);
    }

    @Test void roofCanBeReshapedFromTheSideWithoutFillingHolesOrRepaintingTheRidge() {
        execute(build("roof",new Settings(5,1,3,2,0,0,0)).requirePlan());
        Point ridge = ORIGIN.offset(0,2,-1);
        Cell red = read(ridge).painted(RED);
        world.put(ridge,red);
        world.remove(ORIGIN.offset(0,2,-2));
        var before = Map.copyOf(world);
        var size = new Settings(5,1,4,1,0,1,0);
        var reshape = preview("edit",ridge,1,0,null,Tier.BASIC,size,world.keySet(),this::read);
        assertEquals("roof",reshape.shape());
        assertEquals(Map.of(WOOL,5),reshape.costs());
        execute(reshape.requirePlan());
        assertEquals(red,read(ridge));
        assertEquals(EMPTY,read(ORIGIN.offset(0,2,-2)));
        assertEquals(19,world.size());
        assertTrue(world.values().stream().allMatch(c -> red.piece().equals(c.piece())));
        execute(reshape.requirePlan().inverse());
        assertEquals(before,world);
    }

    @Test void staleMembersOrExternalDestinationsVetoTheWholeMove() {
        execute(build("wall",Settings.DEFAULT).requirePlan());
        var members = Set.copyOf(world.keySet());
        Point stale = ORIGIN.offset(1,1,0), foreign = ORIGIN.offset(-1,0,-1);
        world.put(stale,new Cell(RED,null));
        world.put(foreign,new Cell(WOOL,Piece.create(Role.WALL)));
        var move = preview("edit",ORIGIN,0,-1,null,Tier.BASIC,new Settings(0,0,0,0,0,0,-1),members,this::read);
        assertEquals(Set.of(stale,foreign),move.blocked());
        assertFalse(move.valid());
        assertTrue(move.costs().isEmpty());
        assertEquals(RED,read(stale).block());
    }

    @Test void anUnknownPieceOrUnchangedEditCannotCreateHistory() {
        world.put(ORIGIN,new Cell(WOOL,null));
        assertFalse(edit(Settings.DEFAULT).valid());
        world.clear();
        execute(build("roof",Settings.DEFAULT).requirePlan());
        var hover = edit(Settings.DEFAULT);
        assertFalse(hover.valid());
        assertEquals(world.keySet(),hover.footprint());
        assertTrue(hover.blocked().isEmpty());
        assertEquals(defaults("roof",Tier.BASIC),hover.resolved());
    }
}
