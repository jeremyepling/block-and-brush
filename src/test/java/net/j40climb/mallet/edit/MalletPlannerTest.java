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

    @Test void placementOffsetsStayWithinTierAndCannotShiftCutsOrSingleBlocks() {
        for (Tier tier : Tier.values()) {
            for (int sign : List.of(-1,1)) {
                var moved = adjust("wall",tier,Settings.DEFAULT,"moveZ",sign * 128);
                assertEquals(sign * tier.width,moved.moveZ());
                assertTrue(preview("wall",ORIGIN,0,-1,WOOL,tier,moved,List.of(),this::read).valid());
                var beyond = new Settings(1,1,1,0,0,0,sign * (tier.width + 1));
                assertFalse(preview("wall",ORIGIN,0,-1,WOOL,tier,beyond,List.of(),this::read).valid());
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

    @Test void presetsAndScrollKeepDimensionsAndPitchInsideEachTier() {
        for (Tier tier : Tier.values()) {
            for (String shape : List.of("wall","floor","roof","opening")) {
                var full = defaults(shape,tier);
                var small = adjust(shape,tier,full,"preset",1);
                var medium = adjust(shape,tier,small,"preset",1);
                assertTrue(small.width() < medium.width() && medium.width() < full.width());
                assertEquals(full,adjust(shape,tier,medium,"preset",1));
                assertEquals(medium,adjust(shape,tier,full,"preset",-1));
                assertEquals(tier.width,adjust(shape,tier,small,"width",Integer.MAX_VALUE).width());
            }
            var narrow = adjust("roof",tier,defaults("roof",tier),"width",-100);
            assertEquals(3,narrow.width());
            assertEquals(1,narrow.rise());
            assertEquals(narrow,adjust("roof",tier,narrow,"rise",10));
            assertEquals(1,adjust("floor",tier,Settings.DEFAULT,"length",-100).length());
            assertEquals(1,adjust("wall",tier,Settings.DEFAULT,"height",-100).height());
            assertEquals(-tier.width,adjust("wall",tier,Settings.DEFAULT,"moveZ",Integer.MIN_VALUE).moveZ());
        }
        assertFalse(build("wall",new Settings(6,1,1,0,0,0,0)).valid());
        assertFalse(build("roof",new Settings(4,1,4,2,0,0,0)).valid());
        assertFalse(build("floor",new Settings(4,1,4,0,1,0,0)).valid());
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
        assertFalse(edit(grow).valid());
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
