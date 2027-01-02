package net.j40climb.mallet.edit;

import com.google.gson.JsonParser;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.BrushSelection;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.SurfacePaint;
import net.j40climb.mallet.brush.Patterns;
import net.j40climb.mallet.storage.InventorySource;
import net.j40climb.mallet.storage.Materials;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class EngineTest {
    private static final UUID OWNER = new UUID(0, 1);
    private static final UUID GUEST = new UUID(0, 2);
    private static final Point START = new Point(-8, 32, -5);
    private static final String WHITE = "minecraft:white_wool";
    private static final String RED = "minecraft:red_wool";
    private static final String GLASS = "minecraft:glass";

    private final Grid world = new Grid();
    private final MemoryStore store = new MemoryStore();
    private final Source bag = new Source(4096);
    private final Source pack = new Source(4096);
    private final Materials materials = Materials.fromSources(List.of(bag, pack));
    private Engine engine = new Engine(store);
    private final Function<Point, Cell> read = p -> engine.read(world, p);

    @Test void clearanceHasNoLootAndRollsBackOccupantsOnPartialMovementOrJournalFailure() {
        String petals = PLANT + "minecraft:pink_petals[facing=north,flower_amount=4]";
        String water = PLANT + "minecraft:water[level=0]";
        String fence = "minecraft:oak_fence";
        String wet = fence + "[east=false,north=false,south=false,waterlogged=true,west=false]";
        Point next = START.offset(1,0,0);
        var plan = new Plan("line",List.of(new Change(START,new Cell(petals,null),new Cell(WHITE,null)),
                new Change(next,new Cell(water,null),new Cell(wet,null))));
        assertEquals(Map.of(WHITE,1,fence,1),plan.costs());
        world.blocks.put(START,petals);
        world.blocks.put(next,water);
        var initial = Map.copyOf(world.blocks);
        class Occupied implements Engine.World {
            boolean displaced;
            boolean failMovement = true;
            int attempts;
            public String block(Point p) { return world.block(p); }
            public void validate(Plan plan) {}
            public void set(Point p,String value) {
                assertTrue(displaced);
                world.set(p,value);
            }
            public Engine.SideEffects stage(Plan ignored) {
                return new Engine.SideEffects() {
                    public void beforeWrite() {
                        attempts++;
                        displaced = true;
                        if (failMovement) throw new IllegalStateException("Second animal moved");
                    }
                    public void rollback() {
                        assertEquals(initial,world.blocks);
                        displaced = false;
                    }
                };
            }
        }
        var occupied = new Occupied();
        Runnable build = () -> engine.apply(OWNER,false,occupied,materials,plan);
        assertThrows(IllegalStateException.class,build::run);
        assertEquals(0,occupied.attempts);
        bag.items.put(WHITE,1);
        bag.items.put(fence,1);
        for (boolean failMovement : List.of(true,false)) {
            occupied.failMovement = failMovement;
            store.failSave = !failMovement;
            assertThrows(IllegalStateException.class,build::run);
            assertFalse(occupied.displaced);
            assertEquals(initial,world.blocks);
            assertEquals(Map.of(WHITE,1,fence,1),bag.items);
        }
        assertEquals(2,occupied.attempts);
        store.failSave = false;
        build.run();
        assertTrue(occupied.displaced);
        assertEquals(Map.of(START,WHITE,next,wet),world.blocks);
        engine.replay(OWNER,false,world,materials,false);
        assertEquals(initial,world.blocks);
        assertEquals(Map.of(WHITE,1,fence,1),bag.items);
    }

    @Test void surfaceLookFollowsOnlyCommittedPlayerEditsThroughReloadUndoAndRedo(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("surface.json"));
        var north = new Point(0,0,-1);
        var white = new Cell(WHITE,null);
        var red = new Cell(RED,null);
        var selected = BrushSelection.surface(Map.of(START,white),north);
        var painted = BrushSelection.surface(Map.of(START,red),north);
        var plan = new Plan("texture",List.of(new Change(START,white,red)));
        var preset = BrushPreset.sampled(BrushSettings.defaults("texture",List.of(WHITE, RED),73));
        var look = SurfacePaint.capture(preset,selected,false,plan.changes());
        world.blocks.put(START,WHITE);
        store.failSave = true;
        assertThrows(IllegalStateException.class, () -> engine.apply(OWNER,true,world,materials,plan,Map.of(),look));
        assertNull(engine.latestPaint(OWNER, p -> true));
        assertEquals(WHITE,world.block(START));

        engine = new Engine(file);
        engine.apply(OWNER,true,world,materials,plan,Map.of(),look);
        engine = new Engine(file);
        assertEquals(look,engine.latestPaint(OWNER,p -> p.matches(painted,false)));
        assertNull(engine.latestPaint(GUEST,p -> true));
        engine.replay(OWNER,true,world,materials,false);
        engine = new Engine(file);
        assertNull(engine.latestPaint(OWNER,p -> true));
        engine.replay(OWNER,true,world,materials,true);
        assertEquals(look,new Engine(file).latestPaint(OWNER,p -> p.matches(painted,false)));
    }

    @Test void roofSettingsAndPaintSurviveEditReloadAndBothReplayDirections(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("roof.json"));
        engine = new Engine(file);
        var end = START.offset(4,0,4);
        var gable = Roof.defaults(START,end,0);
        bag.items.put(WHITE,100);
        bag.items.put(RED,1);
        apply(gable.preview(START,end,WHITE,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        var peak = START.offset(2,1+gable.rise(),2);
        var piece = read.apply(peak).piece();
        apply(Planner.paint("paint",Map.of(peak,read.apply(peak)),Map.of(peak,RED)).orElseThrow());
        engine = new Engine(file);
        assertEquals(piece,engine.roofAt(world,peak));
        assertNull(engine.roofAt(world,START));
        world.blocks.put(peak,WHITE);
        assertNull(engine.roofAt(world,peak));
        world.blocks.put(peak,RED);
        var original = engine.memberCells(world,piece);
        var flat = new Roof(Roof.Style.FLAT,0,1,0,0);
        var center = START.offset(2,1,2);
        var partial = RoofEdit.preview(piece,original,flat,center::equals);
        assertEquals(Set.of(center),partial.blocked());
        assertTrue(partial.footprint().contains(center));
        assertFalse(partial.placements().containsKey(center));
        assertEquals(Map.of(RED,-1),partial.requirePlan().costs());
        assertTrue(partial.plan().changes().stream().noneMatch(c -> c.point().equals(center)));
        var covered = RoofEdit.preview(piece,original,flat,p -> true);
        assertFalse(covered.valid());
        assertTrue(covered.removed().isEmpty());
        assertTrue(covered.costs().isEmpty());
        var edit = RoofEdit.preview(piece,original,flat,world.blocks::containsKey).requirePlan();
        assertTrue(edit.costs().isEmpty());
        apply(edit);
        engine = new Engine(file);
        var moved = read.apply(center);
        assertEquals(RED,moved.block());
        assertEquals(piece.id(),moved.piece().id());
        assertEquals(flat,moved.piece().roof().roof());
        assertEquals(original.size(),engine.members(world,moved.piece()).size());
        undo();
        assertEquals(original,engine.memberCells(world,piece));
        engine = new Engine(file);
        redo();
        assertEquals(moved,read.apply(center));
    }

    @Test void glassSkylightIsExcludedFromRoofSelectionReshapeAndReplay() {
        var end = START.offset(2,0,2);
        var flat = new Roof(Roof.Style.FLAT,0,0,0,0);
        bag.items.put(WHITE,9);
        apply(flat.preview(START,end,WHITE,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        var center = START.offset(1,1,1);
        var edge = START.offset(1,1,0);
        world.set(center,GLASS);
        var before = Map.copyOf(world.blocks);
        var saved = store.state;
        assertThrows(IllegalStateException.class,this::undo);
        assertSame(saved,store.state);
        assertEquals(before,world.blocks);
        assertEquals(0,bag.count(WHITE));

        engine = new Engine(store);
        assertNull(engine.roofAt(world,center));
        assertThrows(IllegalStateException.class,() -> read.apply(center));
        var piece = engine.roofAt(world,edge);
        var expected = new HashSet<>(before.keySet());
        expected.remove(center);
        assertEquals(expected,Set.copyOf(engine.members(world,edge)));
        var original = engine.memberCells(world,piece);
        assertEquals(expected,original.keySet());
        var gable = new Roof(Roof.Style.GABLE,1,0,0,0);
        var edit = RoofEdit.preview(piece,original,gable,world.blocks::containsKey).requirePlan();
        assertTrue(edit.costs().isEmpty());
        apply(edit);
        var after = new HashMap<>(before);
        for (Point p : List.of(edge,edge.offset(0,0,2))) {
            after.remove(p);
            after.put(p.offset(0,1,0),WHITE);
        }
        assertEquals(after,world.blocks);
        engine = new Engine(store);
        undo();
        assertEquals(before,world.blocks);
        assertEquals(original,engine.memberCells(world,piece));
        redo();
        assertEquals(after,world.blocks);
        assertEquals(Map.of(WHITE,0),bag.items);
        assertTrue(pack.items.isEmpty());
    }

    private Piece buildFlatRoof() {
        bag.items.put(WHITE,9);
        apply(new Roof(Roof.Style.FLAT,0,0,0,0).preview(START,START.offset(2,0,2),WHITE,
                Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        assertEquals(0,bag.count(WHITE));
        return engine.roofAt(world,START.offset(1,1,0));
    }

    @Test void breakAndReplayAroundAVanillaReplacementUseLiveRoofGeometry(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("roof.json"));
        engine = new Engine(file);
        var piece = buildFlatRoof();
        var center = START.offset(1,1,1);
        var edge = START.offset(1,1,0);
        var stone = "minecraft:stone";
        world.set(center,stone);
        var original = Map.copyOf(world.blocks);
        apply(MalletPlanner.box(edge,edge,Tool.Tier.BASIC,read).requirePlan());
        assertEquals(1,bag.count(WHITE));
        apply(MalletPlanner.box(center,center,Tool.Tier.BASIC,read).requirePlan());
        assertEquals(1,bag.count(stone));
        undo();
        assertEquals(0,bag.count(stone));
        engine = new Engine(file);
        undo();
        assertEquals(original,world.blocks);
        assertEquals(piece,engine.roofAt(world,edge));
        assertNull(engine.roofAt(world,center));
        assertEquals(8,engine.members(world,piece).size());
        assertEquals(Map.of(WHITE,0,stone,0),bag.items);
        engine = new Engine(file);
        redo();
        assertEquals(AIR,world.block(edge));
        assertEquals(stone,world.block(center));
        redo();
        assertEquals(AIR,world.block(center));
        assertEquals(7,engine.members(world,piece).size());
        assertEquals(Map.of(WHITE,1,stone,1),bag.items);
        assertTrue(pack.items.isEmpty());
    }

    @Test void missingRoofBlocksBothReplayDirectionsUntilRestored() {
        var piece = buildFlatRoof();
        var edge = START.offset(1,1,0);
        apply(MalletPlanner.box(edge,edge,Tool.Tier.BASIC,read).requirePlan());
        var rest = Map.copyOf(world.blocks);
        assertEquals(8,rest.size());
        world.blocks.clear();
        var saved = store.state;
        engine = new Engine(store);
        assertThrows(IllegalStateException.class,this::undo);
        assertSame(saved,store.state);
        assertTrue(world.blocks.isEmpty());
        assertEquals(1,bag.count(WHITE));
        world.blocks.putAll(rest);
        undo();
        assertEquals(9,engine.members(world,piece).size());
        assertEquals(0,bag.count(WHITE));
        rest.keySet().forEach(world.blocks::remove);
        saved = store.state;
        engine = new Engine(store);
        assertThrows(IllegalStateException.class,this::redo);
        assertSame(saved,store.state);
        assertEquals(Map.of(edge,WHITE),world.blocks);
        assertEquals(0,bag.count(WHITE));
        world.blocks.putAll(rest);
        redo();
        assertEquals(rest,world.blocks);
        assertEquals(1,bag.count(WHITE));
        assertTrue(pack.items.isEmpty());
    }

    @Test void unloadedNeighborAndFailedSaveRetainRoofTagsAndRefundsForRetry() {
        var piece = buildFlatRoof();
        var center = START.offset(1,1,1);
        var edge = START.offset(1,1,0);
        var corner = START.offset(2,1,2);
        world.set(center,GLASS);
        var saved = store.state;
        var cut = MalletPlanner.box(edge,edge,Tool.Tier.BASIC,read).requirePlan();
        world.unloaded = corner;
        assertThrows(IllegalStateException.class,() -> apply(cut));
        world.unloaded = null;
        store.failSave = true;
        assertThrows(IllegalStateException.class,() -> apply(cut));
        assertSame(saved,store.state);
        assertEquals(9,engine.indexedMembers(piece).size());
        assertEquals(WHITE,world.block(edge));
        assertEquals(0,bag.count(WHITE));
        store.failSave = false;
        apply(cut);
        assertEquals(7,engine.indexedMembers(piece).size());
        assertEquals(7,store.state.members().size());
        world.unloaded = corner;
        assertThrows(IllegalStateException.class,this::undo);
        assertEquals(AIR,world.block(edge));
        assertEquals(1,bag.count(WHITE));
        world.unloaded = null;
        undo();
        assertEquals(8,engine.indexedMembers(piece).size());
        assertEquals(0,bag.count(WHITE));
    }

    @Test void unloadedRoofMemberStopsSelectionAndUndoUntilLoaded() {
        var flat = new Roof(Roof.Style.FLAT,0,0,0,0);
        var edge = START.offset(0,1,0);
        var far = edge.offset(16,0,0);
        bag.items.put(WHITE,17);
        apply(flat.preview(START,START.offset(16,0,0),WHITE,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        var piece = engine.roofAt(world,edge);
        var saved = store.state;
        world.unloaded = far;
        assertThrows(IllegalStateException.class,() -> engine.roofAt(world,far));
        assertThrows(IllegalStateException.class,() -> engine.members(world,edge));
        assertThrows(IllegalStateException.class,() -> engine.memberCells(world,piece));
        assertThrows(IllegalStateException.class,this::undo);
        assertSame(saved,store.state);
        assertEquals(17,world.blocks.size());
        assertEquals(0,bag.count(WHITE));
        world.unloaded = null;
        assertEquals(17,engine.memberCells(world,piece).size());
        undo();
        assertTrue(world.blocks.isEmpty());
        assertEquals(17,bag.count(WHITE));
        assertThrows(IllegalStateException.class,this::undo);
    }

    @Test void resizedLineKeepsItsLayersPaintAndRefundsThroughReloadAndReplay(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("line.json"));
        engine = new Engine(file);
        bag.items.put(WHITE,6);
        bag.items.put(RED,1);
        Point step = START.offset(1,1,0);
        Point skipped = START.offset(0,1,0);
        Point painted = step.offset(0,1,0);
        world.set(skipped,WHITE);
        apply(PathPlanner.build(Set.of(START,step),2,WHITE,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        Piece piece = read.apply(START).piece();
        apply(Planner.paint("paint",Map.of(painted,read.apply(painted)),Map.of(painted,RED)).orElseThrow());
        engine = new Engine(file);
        assertEquals(new Cell(RED,piece,1),read.apply(painted));
        assertEquals(Map.of(WHITE,4,RED,0),bag.items);
        apply(PathPlanner.resize(engine.memberCells(world,piece),3,null,Tool.Tier.BASIC,
                world.blocks::containsKey).requirePlan());
        var tall = engine.memberCells(world,piece);
        assertEquals(5,tall.size());
        assertEquals(new Cell(WHITE,piece,2),tall.get(step.offset(0,2,0)));
        assertEquals(Map.of(WHITE,2,RED,0),bag.items);

        apply(PathPlanner.resize(tall,1,null,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        assertEquals(Set.of(START,step),engine.memberCells(world,piece).keySet());
        assertEquals(Map.of(WHITE,4,RED,1),bag.items);
        engine = new Engine(file);
        undo();
        assertEquals(tall,engine.memberCells(world,piece));
        assertEquals(Map.of(WHITE,2,RED,0),bag.items);
        engine = new Engine(file);
        redo();
        assertEquals(Map.of(START,WHITE,step,WHITE,skipped,WHITE),world.blocks);
        assertEquals(new Cell(WHITE,null),read.apply(skipped));
        assertEquals(Map.of(WHITE,4,RED,1),bag.items);
    }

    @Test
    void movedWallBlocksWindowUndoAndRestoredWindowBlocksMoveRedoAcrossReload(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("shared.json"));
        engine = new Engine(file);
        var guest = Materials.fromSources(List.of(pack));
        bag.items.put(WHITE, 20);
        bag.items.put(RED, 2);
        apply(Planner.build("wall", START, 0, -1, WHITE, read));
        Point corner = START.offset(-2, 3, 0);
        Piece piece = read.apply(START).piece();
        apply(stroke("paint", List.of(START, corner), 7));
        var intact = Map.copyOf(world.blocks);
        apply(Planner.cut(START, 0, -1, true, read));
        var cut = Map.copyOf(world.blocks);
        assertEquals(14, cut.size());
        assertEquals(7, bag.count(WHITE)); // Two paint refunds, then five white and one red from the window.
        assertEquals(1, bag.count(RED));

        var move = MalletPlanner.preview("edit", corner, 0, -1, null, Tool.Tier.BASIC,
                new MalletPlanner.Settings(0, 0, 0, 0, 0, 0, -1), engine.members(world, piece), read).requirePlan();
        assertTrue(move.costs().isEmpty());
        engine.apply(GUEST, false, world, guest, move);
        var moved = Map.copyOf(world.blocks);
        cut.forEach((p, id) -> assertEquals(id, moved.get(p.offset(0, 0, -1))));
        var saved = file.load();
        engine = new Engine(file);
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(saved, file.load());
        assertEquals(moved, world.blocks);
        assertEquals(moved.keySet(), Set.copyOf(engine.members(world, piece)));
        assertEquals(Map.of(WHITE, 7, RED, 1), bag.items);
        assertTrue(pack.items.isEmpty());

        engine.replay(GUEST, false, world, guest, false);
        assertEquals(cut, world.blocks);
        undo();
        assertEquals(intact, world.blocks);
        assertEquals(Map.of(WHITE, 2, RED, 0), bag.items);
        engine = new Engine(file);
        var restored = file.load();
        assertThrows(IllegalStateException.class, () -> engine.replay(GUEST, false, world, guest, true));
        assertEquals(restored, file.load());
        assertEquals(intact, world.blocks);
        assertEquals(Map.of(WHITE, 2, RED, 0), bag.items);
        redo();
        engine.replay(GUEST, false, world, guest, true);
        assertEquals(moved, world.blocks);
        assertEquals(Map.of(WHITE, 7, RED, 1), bag.items);
        assertTrue(pack.items.isEmpty());
    }

    @Test
    void extensionBlocksBuildUndoUntilRemovedAndCannotBeRedoneWithoutItsWall() {
        bag.items.put(WHITE, 16);
        pack.items.put(WHITE, 4);
        var guest = Materials.fromSources(List.of(pack));
        var wall = MalletPlanner.preview("wall", START, 0, -1, WHITE, Tool.Tier.BASIC,
                new MalletPlanner.Settings(4, 4, 1, 0, 0, 0, 0), List.of(), read).requirePlan();
        apply(wall);
        Piece piece = read.apply(START).piece();
        var extension = MalletPlanner.preview("edit", START, 0, -1, null, Tool.Tier.BASIC,
                new MalletPlanner.Settings(5, 4, 1, 0, 0, 0, 0), engine.members(world, piece), read).requirePlan();
        engine.apply(GUEST, false, world, guest, extension);
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(20, engine.members(world, piece).size());
        assertEquals(0, bag.count(WHITE) + pack.count(WHITE));
        engine.replay(GUEST, false, world, guest, false);
        undo();
        assertThrows(IllegalStateException.class, () -> engine.replay(GUEST, false, world, guest, true));
        assertTrue(engine.members(world, piece).isEmpty());
        assertTrue(world.blocks.isEmpty());
        assertEquals(16, bag.count(WHITE));
        assertEquals(4, pack.count(WHITE));
        redo();
        engine.replay(GUEST, false, world, guest, true);
        assertEquals(20, engine.members(world, piece).size());
    }

    @Test
    void paintingStairsExchangesPlainItemsAndChecksExactStateAcrossReload(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("painting-stairs.json"));
        engine = new Engine(file);
        String stair = "minecraft:oak_stairs";
        String east = stair + "[facing=east,half=top,shape=straight,waterlogged=false]";
        String west = east.replace("east", "west");
        bag.items.put(WHITE, 1);
        apply(Planner.build("single", START, 0, 1, WHITE, read));
        Cell before = read.apply(START);
        var plan = new Plan("paint", List.of(new Change(START, before, before.painted(east))));
        assertEquals(Map.of(WHITE, -1, stair, 1), plan.costs());
        assertTrue(new Plan("turn", List.of(new Change(START, before.painted(east), before.painted(west))))
                .costs().isEmpty());
        assertThrows(IllegalStateException.class, () -> apply(plan));
        assertEquals(before, read.apply(START));
        assertEquals(0, bag.count(WHITE));

        bag.items.put(stair, 1);
        apply(plan);
        assertEquals(1, bag.count(WHITE));
        assertEquals(0, bag.count(stair));
        engine = new Engine(file);
        assertEquals(before.painted(east), read.apply(START));
        world.blocks.put(START, west);
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(west, world.block(START));
        assertEquals(1, bag.count(WHITE));
        assertEquals(0, bag.count(stair));
        world.blocks.put(START, east);
        undo();
        assertEquals(before, read.apply(START));
        assertEquals(0, bag.count(WHITE));
        assertEquals(1, bag.count(stair));
        engine = new Engine(file);
        redo();
        assertEquals(before.painted(east), read.apply(START));
        assertEquals(1, bag.count(WHITE));
        assertEquals(0, bag.count(stair));
    }

    @Test
    void wallAndRoofOfIdenticalMaterialKeepSeparateIdentitiesThroughBreakPaintAndReload(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("history.json"));
        engine = new Engine(file);
        bag.items.put(WHITE, 45);
        bag.items.put(RED, 20);
        Point eaveLevel = START.offset(0, 4, 0);
        Point roof = eaveLevel.offset(0, 2, 0);
        apply(Planner.build("wall", START, 0, -1, WHITE, read));
        apply(Planner.build("roof", eaveLevel, 0, -1, WHITE, read));
        Piece wallId = read.apply(START).piece();
        assertEquals(Role.WALL, wallId.role());
        assertEquals(Role.ROOF, read.apply(roof).piece().role());
        assertEquals(0, bag.count(WHITE));

        apply(Planner.cut(START, 0, -1, true, read));
        assertEquals(6, bag.count(WHITE));
        assertEquals(39, world.blocks.size());
        engine = new Engine(file);
        undo();
        assertEquals(0, bag.count(WHITE));
        assertEquals(wallId, read.apply(START).piece());
        redo();
        assertEquals(6, bag.count(WHITE));
        assertEquals(EMPTY, read.apply(START));
        undo();

        var wall = engine.members(world, START);
        assertEquals(20, wall.size());
        apply(stroke("paint",wall,17));
        assertEquals(20, bag.count(WHITE));
        assertEquals(0, bag.count(RED));
        assertTrue(wall.stream().allMatch(p -> read.apply(p).equals(new Cell(RED, wallId))));
        assertEquals(25, engine.members(world, roof).size());
        assertTrue(engine.members(world, roof).stream().allMatch(p -> world.block(p).equals(WHITE)));
        undo();
        assertEquals(0, bag.count(WHITE));
        assertEquals(20, bag.count(RED));
        engine = new Engine(file);
        redo();
        assertEquals(20, bag.count(WHITE));
        assertEquals(0, bag.count(RED));
        assertEquals(wallId, read.apply(START).piece());
        assertThrows(IllegalStateException.class, this::redo);
    }

    @Test
    void singleBreakCannotBeUndoneWithoutPayingForTheReturnedItem() {
        world.blocks.put(START, WHITE);
        apply(Planner.cut(START, 0, -1, false, read));
        assertEquals(1, bag.count(WHITE));
        assertEquals(AIR, world.block(START));
        bag.items.clear(); // The player spent it elsewhere.
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(AIR, world.block(START));
        pack.items.put(WHITE, 1);
        undo();
        assertEquals(WHITE, world.block(START));
        assertEquals(0, pack.count(WHITE));
        redo();
        assertEquals(AIR, world.block(START));
        assertEquals(1, bag.count(WHITE));
    }

    @Test
    void maximumPlanRollsBackPartialWorldWriteThenReplaysAsOneEdit() {
        var changes = new ArrayList<Change>();
        Cell block = new Cell(WHITE, Piece.create(Role.FLOOR));
        for (int i = 0; i < 4096; i++) {
            changes.add(new Change(START.offset(i % 64, 0, i / 64), EMPTY, block));
        }
        Plan plan = new Plan("floor", changes);
        bag.items.put(WHITE, 2500);
        pack.items.put(WHITE, 1596);
        world.failAfterSet = changes.getLast().point();
        assertThrows(IllegalStateException.class, () -> apply(plan));
        assertTrue(world.blocks.isEmpty());
        assertEquals(2500, bag.count(WHITE));
        assertEquals(1596, pack.count(WHITE));
        assertThrows(IllegalStateException.class, this::undo);

        apply(plan);
        assertEquals(4096, world.blocks.size());
        assertEquals(0, bag.count(WHITE) + pack.count(WHITE));
        undo();
        assertTrue(world.blocks.isEmpty());
        assertEquals(4096, bag.count(WHITE) + pack.count(WHITE));
        assertThrows(IllegalStateException.class, this::undo);
        redo();
        assertEquals(4096, world.blocks.size());
        assertEquals(0, bag.count(WHITE) + pack.count(WHITE));
    }

    @Test
    void failedSaveRestoresBothSidesAndKeepsReplayAvailable() {
        bag.items.put(WHITE, 20);
        apply(Planner.build("wall", START, 0, 1, WHITE, read));
        var placed = Map.copyOf(world.blocks);
        Journal saved = store.state;
        store.failSave = true;
        assertThrows(IllegalStateException.class, this::undo);
        assertSame(saved, store.state);
        assertEquals(placed, world.blocks);
        assertEquals(0, bag.count(WHITE));
        assertEquals(20, engine.members(world, START).size());
        store.failSave = false;
        undo();
        assertEquals(20, bag.count(WHITE));
        assertTrue(world.blocks.isEmpty());
        assertThrows(IllegalStateException.class, this::undo);
    }

    @Test
    void vanillaReplacementIsSkippedByBrushAndConflictsWithHistory() {
        bag.items.put(WHITE, 20);
        apply(Planner.build("wall", START, 0, 1, WHITE, read));
        Point foreign = START.offset(1, 1, 0);
        world.blocks.put(foreign, RED);
        assertNull(read.apply(foreign).piece());
        assertEquals(19, engine.members(world, START).size());
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(0, bag.count(WHITE));
        assertEquals(20, world.blocks.size());
        assertEquals(RED, world.block(foreign));
    }

    @Test
    void replayUsesCapturedStrokeAndANewEditClearsOnlyOwnersRedo() {
        bag.items.put(WHITE, 40);
        bag.items.put(RED, 20);
        apply(Planner.build("wall", START, 1, 0, WHITE, read));
        apply(stroke("texture",engine.members(world, START),45));
        var painted = Map.copyOf(world.blocks);
        var inventory = Map.copyOf(bag.items);
        undo();
        assertThrows(IllegalStateException.class, () -> engine.replay(GUEST, false, world, materials, true));
        redo();
        assertEquals(painted, world.blocks);
        assertEquals(inventory, bag.items);
        undo();
        apply(Planner.cut(START, 1, 0, false, read));
        assertThrows(IllegalStateException.class, this::redo);
    }

    @Test
    void creativeEditsCannotBeRefundedInSurvivalAndHistoryEvictionPreservesStructure() {
        Plan wall = Planner.build("wall", START, 0, 1, WHITE, read);
        engine.apply(OWNER, true, world, materials, wall);
        assertThrows(IllegalStateException.class, this::undo);
        assertTrue(bag.items.isEmpty());
        assertTrue(pack.items.isEmpty());
        for (int i = 1; i <= 100; i++) {
            Plan detail = Planner.build("single", START.offset(0, 0, i), 0, 1, WHITE, read);
            engine.apply(OWNER, true, world, materials, detail);
        }
        engine = new Engine(store);
        assertEquals(100, store.state.timeline(OWNER).undo().size());
        assertEquals(20, engine.members(world, START).size());
        assertTrue(bag.items.isEmpty());
    }

    @Test
    void maximumSizeEditEvictsEarlierHistoryAndSurvivesReloadAndReplay() {
        var stock = new Source(MAX_CELLS + 2);
        stock.items.put(WHITE, MAX_CELLS + 2);
        var materialSource = Materials.fromSources(List.of(stock));
        var earlierPiece = new Cell(WHITE, Piece.create(Role.LINE));
        var first = START.offset(0, 0, -1);
        var second = first.offset(1, 0, 0);
        var earlier = new Plan("line", List.of(new Change(first, EMPTY, earlierPiece),
                new Change(second, EMPTY, earlierPiece)));
        engine.apply(OWNER, false, world, materialSource, earlier);
        var earlierBlocks = Map.of(first, WHITE, second, WHITE);

        var layer = new Cell(WHITE, Piece.create(Role.WALL));
        var changes = new ArrayList<Change>(MAX_CELLS + 1);
        var expected = new HashMap<>(earlierBlocks);
        for (int i = 0; i < MAX_CELLS; i++) {
            var point = START.offset(i % 256, 0, i / 256);
            changes.add(new Change(point, EMPTY, layer));
            expected.put(point, WHITE);
        }
        var plan = new Plan("extrude", changes);
        engine.apply(OWNER, false, world, materialSource, plan);
        assertEquals(List.of(plan), store.state.timeline(OWNER).undo().stream().map(Journal.Entry::plan).toList());
        assertEquals(expected, world.blocks);
        assertEquals(0, stock.count(WHITE));

        engine = new Engine(store);
        assertEquals(MAX_CELLS, engine.members(world, layer.piece()).size());
        engine.replay(OWNER, false, world, materialSource, false);
        assertEquals(earlierBlocks, world.blocks);
        assertEquals(Set.of(first, second), engine.memberCells(world, earlierPiece.piece()).keySet());
        assertEquals(MAX_CELLS, stock.count(WHITE));
        assertEquals("Nothing to undo", assertThrows(IllegalStateException.class,
                () -> engine.replay(OWNER, false, world, materialSource, false)).getMessage());
        assertEquals(List.of(plan), store.state.timeline(OWNER).redo().stream().map(Journal.Entry::plan).toList());

        engine = new Engine(store);
        engine.replay(OWNER, false, world, materialSource, true);
        assertEquals(expected, world.blocks);
        assertEquals(MAX_CELLS, engine.members(world, layer.piece()).size());
        assertEquals(0, stock.count(WHITE));
        assertEquals(List.of(plan), store.state.timeline(OWNER).undo().stream().map(Journal.Entry::plan).toList());

        changes.add(new Change(START.offset(0, 1, 0), EMPTY, layer));
        assertThrows(IllegalStateException.class, () -> new Plan("extrude", changes));
    }

    @Test
    void duplicateStorageLinksCannotDoubleCountAndPartialAppliesAreRestored() {
        bag.items.put(WHITE, 10);
        pack.items.put(WHITE, 9);
        Materials linked = Materials.fromSources(List.of(bag, bag, pack));
        Plan wall = Planner.build("wall", START, 0, -1, WHITE, read);
        assertThrows(IllegalStateException.class, () -> engine.apply(OWNER, false, world, linked, wall));
        assertEquals(10, bag.count(WHITE));
        assertEquals(9, pack.count(WHITE));
        assertTrue(world.blocks.isEmpty());

        pack.items.put(WHITE, 10);
        pack.failApply = true;
        assertThrows(IllegalStateException.class, () -> engine.apply(OWNER, false, world, linked, wall));
        assertEquals(10, bag.count(WHITE));
        assertEquals(10, pack.count(WHITE));
        assertTrue(world.blocks.isEmpty());
        assertThrows(IllegalStateException.class, this::undo);
    }

    @Test
    void fullStorageBlocksRemovalButPaymentCanFreeRefundSpace() {
        world.blocks.put(START, WHITE);
        bag.items.put(RED, 4096);
        pack.items.put(RED, 4096);
        assertThrows(IllegalStateException.class, () -> apply(Planner.cut(START, 0, 1, false, read)));
        assertEquals(WHITE, world.block(START));
        assertEquals(4096, bag.count(RED));
        assertEquals(4096, pack.count(RED));
        apply(stroke("single",List.of(START),0));
        assertEquals(RED, world.block(START));
        assertEquals(1, bag.count(WHITE));
        assertEquals(4095, bag.count(RED));
        undo();
        assertEquals(WHITE, world.block(START));
        assertEquals(0, bag.count(WHITE));
        assertEquals(4096, bag.count(RED));
    }

    @Test
    void failedStorageRecoveryDisablesFurtherEdits() {
        bag.items.put(WHITE, 1);
        bag.failApply = true;
        bag.failRollback = true;
        Plan plan = Planner.build("single", START, 0, 1, WHITE, read);
        assertThrows(IllegalStateException.class, () -> apply(plan));
        assertThrows(IllegalStateException.class, () -> engine.apply(OWNER, true, world, materials, plan));
        assertTrue(world.blocks.isEmpty());
    }

    @Test
    void unreadableJournalNeverBecomesEmptyHistory(@TempDir Path dir) throws IOException {
        Path path = dir.resolve("history.json");
        for (String content : List.of("", "{", "{}", "{\"schema\":2,\"members\":[],\"timelines\":{}}")) {
            Files.writeString(path, content);
            assertThrows(IllegalStateException.class, () -> new Engine(new FileStore(path)));
            assertEquals(content, Files.readString(path));
        }
    }

    @Test
    void toolTiersShareLimitsAndProducePredictableShapes() {
        for (Tool.Tier tier : Tool.Tier.values()) {
            for (String mode : List.of("wall", "roof", "floor", "single", "grow")) {
                Plan plan = Planner.build(mode, START, 0, -1, WHITE, tier, read);
                int expected = switch (mode) {
                    case "wall" -> tier.width * tier.wallHeight;
                    case "single" -> 1;
                    case "grow" -> tier.gardenWidth * tier.gardenWidth;
                    default -> tier.width * tier.width;
                };
                assertEquals(expected, plan.changes().size());
                tier.check(expected);
                assertEquals(Map.of(WHITE, expected), plan.costs());
                assertEquals(Map.of(WHITE, -expected), plan.inverse().costs());
            }
            assertThrows(IllegalStateException.class, () -> tier.check(tier.limit + 1));
        }
    }

    @Test void combinedTreatmentAndSeedReplayAcrossReloadWhileMissingStockBlocksTheWholeUndo(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("treatments.json"));
        engine = new Engine(file);
        bag.items.put(WHITE,2);
        bag.items.put(RED,2);
        var second = START.offset(2,0,0);
        for (Point p : List.of(START,second)) apply(Planner.build("single",p,0,1,WHITE,read));
        var a = read.apply(START).piece().id();
        var b = read.apply(second).piece().id();
        var value = BrushSettings.defaults("texture", List.of(RED,WHITE), 847362);
        var changes = List.of(START,second).stream()
                .map(p -> new Change(p,read.apply(p),read.apply(p).painted(RED))).toList();
        engine.apply(OWNER,false,world,materials,new Plan("texture",changes),Map.of(a,value,b,value));
        engine = new Engine(file);
        assertEquals(value,engine.treatment(a));
        assertEquals(value,engine.treatment(b));
        bag.items.put(WHITE,1);
        assertThrows(IllegalStateException.class,this::undo);
        assertEquals(value,engine.treatment(b));
        assertEquals(RED,world.block(START));
        bag.items.put(WHITE,2);
        undo();
        assertNull(engine.treatment(a));
        assertNull(engine.treatment(b));
        assertEquals(2,bag.count(RED));
        engine = new Engine(file);
        redo();
        assertEquals(value,engine.treatment(a));
        assertEquals(value,engine.treatment(b));
        assertEquals(0,bag.count(RED));
        assertEquals(RED,world.block(second));
    }

    private void unrelatedEdits(UUID player, int count) {
        var point = START.offset(20,0,20);
        for (int i=0; i<count; i++) {
            var before = read.apply(point);
            var after = before.equals(EMPTY) ? new Cell(WHITE,null) : EMPTY;
            engine.apply(player,true,world,materials,new Plan("single",List.of(new Change(point,before,after))));
        }
    }

    @Test void roofTreatmentSurvivesLiveMembersAndOtherPlayersUndoAndRedoUntilLastReferenceExpires() {
        var roof = buildFlatRoof();
        var edge = START.offset(1,1,0);
        var corner = START.offset(0,1,0);
        var end = START.offset(2,1,2);
        bag.items.put(RED,1);
        var value = BrushSettings.defaults("texture",List.of(RED,WHITE),847362);
        var paint = Planner.paint("texture",Map.of(edge,read.apply(edge)),Map.of(edge,RED)).orElseThrow();
        engine.apply(OWNER,false,world,materials,paint,Map.of(roof.id(),value));
        unrelatedEdits(OWNER,110);
        assertEquals(value,engine.treatment(roof.id())); // Only live membership retains the treatment.

        var remove = MalletPlanner.box(corner,end,Tool.Tier.BASIC,read).requirePlan();
        engine.apply(GUEST,false,world,materials,remove);
        assertTrue(store.state.members().isEmpty());
        engine = new Engine(store);
        assertEquals(value,engine.treatment(roof.id())); // Guest's undo contains only before tags.
        engine.replay(GUEST,false,world,materials,false);
        assertEquals(value,engine.treatment(roof.id()));
        assertEquals(9,engine.members(world,roof).size());
        apply(remove);
        unrelatedEdits(OWNER,110);
        engine = new Engine(store);
        assertEquals(value,engine.treatment(roof.id())); // Guest's redo is now the sole reference.
        var saved = store.state;
        store.failSave = true;
        assertThrows(IllegalStateException.class,() -> unrelatedEdits(GUEST,1));
        assertSame(saved,store.state);
        assertEquals(value,engine.treatment(roof.id()));
        store.failSave = false;
        unrelatedEdits(GUEST,1);
        assertTrue(store.state.treatments().isEmpty());
        assertNull(engine.treatment(roof.id()));
        assertEquals(Map.of(WHITE,9,RED,1),bag.items);
        assertTrue(pack.items.isEmpty());
    }

    @Test void lastRoofTreatmentExpiresWithTheDeletionAfterHistoryEviction(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("treatments.json"));
        engine = new Engine(file);
        var roof = buildFlatRoof();
        var edge = START.offset(1,1,0);
        bag.items.put(RED,1);
        var paint = Planner.paint("texture",Map.of(edge,read.apply(edge)),Map.of(edge,RED)).orElseThrow();
        engine.apply(OWNER,false,world,materials,paint,
                Map.of(roof.id(),BrushSettings.defaults("texture",List.of(RED),123)));
        apply(MalletPlanner.box(START.offset(0,1,0),START.offset(2,1,2),Tool.Tier.BASIC,read).requirePlan());
        unrelatedEdits(OWNER,99);
        assertNotNull(engine.treatment(roof.id()));
        unrelatedEdits(OWNER,1);
        assertNull(engine.treatment(roof.id()));
        assertTrue(file.load().treatments().isEmpty());
        assertEquals(Map.of(WHITE,9,RED,1),bag.items);
    }

    @Test void oldOrphansAndOverwrittenTagsExpireWithoutLosingRedoOrStrokeOnlyReferences() {
        var live = Piece.create(Role.ROOF);
        var placed = Piece.create(Role.ROOF);
        var stroke = UUID.randomUUID();
        var orphan = UUID.randomUUID();
        var value = BrushSettings.defaults("texture",List.of(RED),123);
        var build = new Plan("roof",List.of(new Change(START.offset(2,0,0),EMPTY,new Cell(WHITE,placed))));
        var redo = new Journal.Entry(false,build,List.of(new Journal.Treatment(stroke,value,value)),null);
        store.state = new Journal(1,List.of(new Journal.Member(START,new Cell(WHITE,live))),
                Map.of(GUEST,new Journal.Timeline(List.of(),List.of(redo))),
                Map.of(live.id(),value,placed.id(),value,stroke,value,orphan,value));
        engine = new Engine(store);
        assertNull(engine.treatment(orphan));
        assertEquals(4,store.state.treatments().size()); // Opening a journal never rewrites it.
        assertEquals(value,engine.treatment(live.id()));
        world.set(START,RED);
        apply(MalletPlanner.box(START,START,Tool.Tier.BASIC,read).requirePlan());
        assertEquals(1,bag.count(RED));
        assertEquals(Map.of(placed.id(),value,stroke,value),store.state.treatments());
        unrelatedEdits(GUEST,1);
        assertTrue(store.state.treatments().isEmpty());
    }

    @Test void previousJournalWithoutTreatmentFieldsIsStillReversible(@TempDir Path dir) throws Exception {
        var path = dir.resolve("old.json");
        var file = new FileStore(path);
        engine = new Engine(file);
        bag.items.put(WHITE,1);
        apply(Planner.build("single", START, 0, 1, WHITE, read));
        String old = Files.readString(path)
                .replace(",\"treatments\":{}","").replace(",\"strokes\":[]","")
                .replaceAll(",\"geometry\":\"[0-9a-f]+\"", "");
        assertFalse(old.contains("strokes"));
        assertFalse(old.contains("treatments"));
        assertFalse(old.contains("geometry"));
        java.nio.file.Files.writeString(path,old);
        engine = new Engine(file);
        undo();
        assertEquals(1,bag.count(WHITE));
        redo();
        assertEquals(WHITE,world.block(START));
    }

    @Test void legacyCutUsesRetainedBuildToDetectAMovedWall(@TempDir Path dir) throws IOException {
        var path = dir.resolve("legacy-cut.json");
        var file = new FileStore(path);
        engine = new Engine(file);
        bag.items.put(WHITE, 20);
        apply(Planner.build("wall", START, 0, -1, WHITE, read));
        apply(Planner.cut(START, 0, -1, true, read));
        var json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var undo = json.getAsJsonObject("timelines").getAsJsonObject(OWNER.toString()).getAsJsonArray("undo");
        undo.forEach(entry -> entry.getAsJsonObject().remove("geometry"));
        Files.writeString(path, json.toString());
        engine = new Engine(file);
        Point corner = START.offset(-2, 3, 0);
        var move = MalletPlanner.preview("edit", corner, 0, -1, null, Tool.Tier.BASIC,
                new MalletPlanner.Settings(0, 0, 0, 0, 0, 0, -1), engine.members(world, corner), read).requirePlan();
        engine.apply(GUEST, false, world, materials, move);
        engine = new Engine(file);
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(6, bag.count(WHITE));
        engine.replay(GUEST, false, world, materials, false);
        undo();
        assertEquals(20, world.blocks.size());
        assertEquals(0, bag.count(WHITE));
        redo();
        assertEquals(14, world.blocks.size());
        assertEquals(6, bag.count(WHITE));
    }

    private Plan stroke(String mode,List<Point> points,long seed) {
        var cells = new LinkedHashMap<Point,Cell>();
        for (var p : points) cells.put(p,read.apply(p));
        var selection = BrushSelection.surface(cells,new Point(0,0,1));
        var colors = Patterns.paint(selection.cells(),selection.normals(),
                BrushSettings.defaults(mode,List.of(RED),seed),p -> false);
        return Planner.paint(mode,selection.cells(),colors).orElseThrow();
    }

    @Test void staleExtrudeSourceRefusesBeforePaymentAndCanBeRetried() {
        var neighbor = START.offset(1,0,0);
        world.blocks.put(START,WHITE);
        world.blocks.put(neighbor,WHITE);
        bag.items.put(WHITE,2);
        var sources = Map.of(START,read.apply(START),neighbor,read.apply(neighbor));
        var plan = Extrusion.preview(sources,1,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan();
        world.blocks.put(neighbor,RED);
        var failure = assertThrows(IllegalStateException.class,
                () -> engine.applySelected(OWNER,false,world,materials,plan,sources));
        assertEquals("Surface changed. Select again",failure.getMessage());
        assertEquals(Map.of(START,WHITE,neighbor,RED),world.blocks);
        assertEquals(2,bag.count(WHITE));
        assertTrue(store.state.timeline(OWNER).undo().isEmpty());
        world.blocks.put(neighbor,WHITE);
        engine.applySelected(OWNER,false,world,materials,plan,sources);
        assertEquals(0,bag.count(WHITE));
        assertEquals(4,world.blocks.size());
        undo();
        assertEquals(2,bag.count(WHITE));
        assertEquals(Map.of(START,WHITE,neighbor,WHITE),world.blocks);
    }

    @Test void newOutlineExtrusionAndCircleHaveHistoryWithoutSavedShapes() {
        var other = START.offset(1,0,0);
        var ring = START.offset(8,0,0);
        bag.items.put(WHITE,10);
        apply(PathPlanner.build(Set.of(START,other),1,WHITE,Tool.Tier.BASIC,
                world.blocks::containsKey).requirePlan().roofsOnly());
        var sources = Map.of(START,read.apply(START),other,read.apply(other));
        apply(Extrusion.preview(sources,2,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan().roofsOnly());
        apply(CirclePlanner.build(ring,1,WHITE,Tool.Tier.BASIC,
                world.blocks::containsKey).requirePlan().roofsOnly());
        var expected = Set.of(START,other,START.offset(0,1,0),other.offset(0,1,0),
                START.offset(0,2,0),other.offset(0,2,0),ring.offset(1,0,0),ring.offset(-1,0,0),
                ring.offset(0,0,1),ring.offset(0,0,-1));
        assertEquals(expected,world.blocks.keySet());
        assertTrue(store.state.members().isEmpty());
        assertEquals(0,bag.count(WHITE));
        engine = new Engine(store);
        undo();
        undo();
        undo();
        assertTrue(world.blocks.isEmpty());
        assertEquals(10,bag.count(WHITE));
        redo();
        redo();
        redo();
        assertEquals(expected,world.blocks.keySet());
        assertTrue(store.state.members().isEmpty());
        assertEquals(0,bag.count(WHITE));
    }

    @Test void paintingAcrossOldPiecesRetainsOnlyTheRoofAndUndoRestoresBoth() {
        var other = START.offset(1,0,0);
        var line = new Cell(WHITE,Piece.create(Role.LINE),2);
        var roof = new Cell(WHITE,Piece.create(Role.ROOF)); // Older roofs have no corner settings.
        bag.items.put(WHITE,2);
        bag.items.put(RED,2);
        apply(new Plan("legacy",List.of(new Change(START,EMPTY,line),new Change(other,EMPTY,roof))));
        var original = Map.of(START,line,other,roof);
        var paint = Planner.paint("paint",original,Map.of(START,RED,other,RED)).orElseThrow().roofsOnly();
        apply(paint);
        engine = new Engine(store);
        assertEquals(new Cell(RED,null),read.apply(START));
        assertEquals(new Cell(RED,roof.piece()),read.apply(other));
        assertEquals(2,bag.count(WHITE));
        assertEquals(0,bag.count(RED));
        undo();
        assertEquals(original,Map.of(START,read.apply(START),other,read.apply(other)));
        assertEquals(0,bag.count(WHITE));
        assertEquals(2,bag.count(RED));
    }

    @Test void movingALegacyLineStripsLayersButKeepsTheIdenticalDestinationGuardAndRefund() {
        var piece = Piece.create(Role.LINE);
        var base = new Cell(WHITE,piece);
        var upper = new Cell(WHITE,piece,1);
        var top = START.offset(0,1,0);
        var end = START.offset(0,2,0);
        bag.items.put(WHITE,2);
        apply(new Plan("line",List.of(new Change(START,EMPTY,base),new Change(top,EMPTY,upper))));
        world.set(end,WHITE);
        var box = MalletPlanner.moveBox(START,top,new Point(0,1,0),read,engine::indexedMembers);
        var plan = box.preview().requirePlan().roofsOnly();
        var plain = new Cell(WHITE,null);
        assertTrue(plan.changes().contains(new Change(end,plain,plain)));
        world.set(end,RED);
        assertThrows(IllegalStateException.class,() -> engine.applySelected(OWNER,false,world,materials,plan,box.sources()));
        assertEquals(0,bag.count(WHITE));
        assertEquals(Map.of(START,base,top,upper),engine.memberCells(world,piece));
        world.set(end,WHITE);
        engine.applySelected(OWNER,false,world,materials,plan,box.sources());
        assertEquals(Map.of(top,WHITE,end,WHITE),world.blocks);
        assertTrue(store.state.members().isEmpty());
        assertEquals(1,bag.count(WHITE));
        engine = new Engine(store);
        undo();
        assertEquals(Map.of(START,base,top,upper),engine.memberCells(world,piece));
        assertEquals(plain,read.apply(end));
        assertEquals(0,bag.count(WHITE));
        redo();
        assertTrue(store.state.members().isEmpty());
        assertEquals(1,bag.count(WHITE));
    }

    @Test void overlappingMovePreservesLayersThroughReloadUndoAndRedo() {
        var piece = Piece.create(Role.LINE);
        var base = new Cell(WHITE,piece);
        var upper = new Cell(WHITE,piece,1);
        var top = START.offset(0,1,0);
        var end = START.offset(0,2,0);
        bag.items.put(WHITE,2);
        apply(new Plan("line",List.of(new Change(START,EMPTY,base), new Change(top,EMPTY,upper))));
        var box = MalletPlanner.moveBox(START,top,new Point(0,1,0),read,engine::indexedMembers);
        var plan = box.preview().requirePlan();
        assertTrue(plan.costs().isEmpty());
        engine.applySelected(OWNER,false,world,materials,plan,box.sources());
        engine = new Engine(store);
        assertEquals(Map.of(top,base,end,upper),engine.memberCells(world,piece));
        undo();
        assertEquals(Map.of(START,base,top,upper),engine.memberCells(world,piece));
        redo();
        assertEquals(Map.of(top,base,end,upper),engine.memberCells(world,piece));
        assertEquals(0,bag.count(WHITE));
    }

    @Test void movedRoofFragmentLeavesAnEditableHoleAndUndoRestoresTheRoof(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("roof-fragment.json"));
        engine = new Engine(file);
        var end = START.offset(4,0,4);
        var gable = Roof.defaults(START,end,0);
        bag.items.put(WHITE,100);
        apply(gable.preview(START,end,WHITE,Tool.Tier.BASIC,world.blocks::containsKey).requirePlan());
        var peak = START.offset(2,1+gable.rise(),2);
        var adjacent = peak.offset(0,0,1);
        var roof = engine.roofAt(world,adjacent);
        var destination = peak.offset(10,0,0);
        world.set(destination,RED);
        var box = MalletPlanner.moveBox(peak,peak,new Point(10,0,0),read,engine::indexedMembers);
        engine.applySelected(OWNER,false,world,materials,box.preview().requirePlan().roofsOnly(),box.sources());
        assertEquals(1,bag.count(RED));
        engine = new Engine(file);
        assertNull(engine.roofAt(world,peak));
        assertNull(engine.roofAt(world,destination));
        assertEquals(new Cell(WHITE,null),read.apply(destination));
        assertEquals(roof,engine.roofAt(world,adjacent));
        var flat = new Roof(Roof.Style.FLAT,0,1,0,0);
        var edit = RoofEdit.preview(roof,engine.memberCells(world,roof),flat,world.blocks::containsKey);
        apply(edit.requirePlan());
        assertEquals(EMPTY,read.apply(START.offset(2,1,2)));
        assertEquals(flat,engine.roofAt(world,START.offset(2,1,3)).roof().roof());
        undo();
        undo();
        assertEquals(roof,engine.roofAt(world,peak));
        assertEquals(new Cell(RED,null),read.apply(destination));
        assertEquals(0,bag.count(RED));
    }

    @Test void identicalReplacementChecksDestinationAndRefundSpaceAcrossReplay() {
        var to = START.offset(1,0,0);
        world.blocks.put(START,WHITE);
        world.blocks.put(to,WHITE);
        var box = MalletPlanner.moveBox(START,START,new Point(1,0,0),read,engine::indexedMembers);
        var plan = box.preview().requirePlan();
        assertEquals(Map.of(WHITE,-1),plan.costs());
        world.blocks.put(to,RED);
        assertThrows(IllegalStateException.class,() -> apply(plan));
        assertEquals(0,bag.count(WHITE));
        world.blocks.put(to,WHITE);
        bag.items.put(RED,4096);
        pack.items.put(RED,4096);
        assertThrows(IllegalStateException.class,() -> apply(plan));
        assertEquals(Map.of(START,WHITE,to,WHITE),world.blocks);
        assertTrue(store.state.timeline(OWNER).undo().isEmpty());
        bag.items.clear();
        apply(plan);
        assertEquals(Map.of(to,WHITE),world.blocks);
        assertEquals(1,bag.count(WHITE));
        engine = new Engine(store);
        world.blocks.put(to,RED);
        assertThrows(IllegalStateException.class,this::undo);
        assertEquals(1,bag.count(WHITE));
        world.blocks.put(to,WHITE);
        bag.items.clear();
        assertThrows(IllegalStateException.class,this::undo);
        assertEquals(Map.of(to,WHITE),world.blocks);
        bag.items.put(WHITE,1);
        undo();
        assertEquals(Map.of(START,WHITE,to,WHITE),world.blocks);
        assertEquals(0,bag.count(WHITE));
        redo();
        assertEquals(Map.of(to,WHITE),world.blocks);
        assertEquals(1,bag.count(WHITE));
    }

    @Test void creativeReplacementRestoresTheOriginalWithoutIssuingMaterials() {
        var to = START.offset(1,0,0);
        world.blocks.put(START,WHITE);
        world.blocks.put(to,RED);
        var plan = MalletPlanner.moveBox(START,START,new Point(1,0,0),read,engine::indexedMembers).preview().requirePlan();
        engine.apply(OWNER,true,world,materials,plan);
        assertEquals(Map.of(to,WHITE),world.blocks);
        assertTrue(bag.items.isEmpty());
        engine.replay(OWNER,true,world,materials,false);
        assertEquals(Map.of(START,WHITE,to,RED),world.blocks);
        assertTrue(bag.items.isEmpty());
    }

    @Test void trailTradesDirtForPathsAndRejectsUndoUntilRefundIsAvailable(@TempDir Path dir) {
        var file = new FileStore(dir.resolve("trail.json"));
        engine = new Engine(file);
        var grass = "minecraft:grass_block";
        var dirt = "minecraft:dirt";
        var path = "minecraft:dirt_path";
        var neighbor = START.offset(1,0,0);
        world.blocks.put(START,grass);
        world.blocks.put(neighbor,dirt);
        var plan = new Plan("trail",List.of(
                new Change(START,read.apply(START),new Cell(path,null)),
                new Change(neighbor,read.apply(neighbor),new Cell(path,null))));
        assertEquals(Map.of(dirt,1,grass,-1),plan.costs());
        assertThrows(IllegalStateException.class, () -> apply(plan));
        assertEquals(Map.of(START,grass,neighbor,dirt),world.blocks);
        bag.items.put(dirt,1);
        apply(plan);
        assertEquals(0,bag.count(dirt));
        assertEquals(1,bag.count(grass));
        assertEquals(0,bag.count(path));
        engine = new Engine(file);
        bag.items.clear();
        assertThrows(IllegalStateException.class, this::undo);
        assertEquals(Map.of(START,path,neighbor,path),world.blocks);
        bag.items.put(grass,1);
        undo();
        assertEquals(Map.of(START,grass,neighbor,dirt),world.blocks);
        assertEquals(1,bag.count(dirt));
        assertEquals(0,bag.count(grass));
        redo();
        assertEquals(1,bag.count(grass));
        assertEquals(0,bag.count(dirt));
    }

    private void apply(Plan plan) { engine.apply(OWNER, false, world, materials, plan); }
    private void undo() { engine.replay(OWNER, false, world, materials, false); }
    private void redo() { engine.replay(OWNER, false, world, materials, true); }

    private static final class Grid implements Engine.World {
        final Map<Point, String> blocks = new HashMap<>();
        Point failAfterSet;
        Point unloaded;

        private String state(Point point) {
            if (point.equals(unloaded)) throw new IllegalStateException("Outside loaded world");
            return blocks.getOrDefault(point,AIR);
        }
        public boolean matchesMember(Point point, String expected) { return state(point).equals(expected); }
        public String block(Point point) {
            String state = state(point);
            if (GLASS.equals(state)) throw new IllegalStateException("Unsupported block state");
            return state;
        }
        public void validate(Plan plan) {}
        public void set(Point point, String block) {
            if (block.equals(AIR)) blocks.remove(point);
            else blocks.put(point, block);
            if (point.equals(failAfterSet)) {
                failAfterSet = null;
                throw new IllegalStateException("Injected partial write");
            }
        }
    }

    private static final class MemoryStore implements Engine.Store {
        Journal state = new Journal();
        boolean failSave;
        public Journal load() { return state; }
        public void save(Journal next) {
            if (failSave) throw new IllegalStateException("Injected save error");
            state = next;
        }
    }

    private static final class Source implements InventorySource {
        Map<String, Integer> items = new HashMap<>();
        final int capacity;
        boolean failApply;
        boolean failRollback;

        Source(int capacity) { this.capacity = capacity; }
        int count(String id) { return items.getOrDefault(id, 0); }
        public Object identity() { return this; }
        public Map<String,Integer> stock() { return Map.copyOf(items); }

        public Transaction begin() {
            var before = items;
            var draft = new HashMap<>(items);
            return new Transaction() {
                public long extract(String id, long count) {
                    int taken = (int) Math.min(count, draft.getOrDefault(id, 0));
                    if (taken > 0) draft.merge(id, -taken, Integer::sum);
                    return taken;
                }

                public long insert(String id, long count) {
                    int used = draft.values().stream().mapToInt(Integer::intValue).sum();
                    int accepted = (int) Math.min(count, capacity - used);
                    if (accepted > 0) draft.merge(id, accepted, Integer::sum);
                    return accepted;
                }

                public void apply() {
                    items = draft;
                    if (failApply) throw new IllegalStateException("Injected partial storage write");
                }

                public void rollback() {
                    if (failRollback) throw new IllegalStateException("Injected recovery failure");
                    items = before;
                }
            };
        }
    }
}
