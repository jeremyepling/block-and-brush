package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.storage.Materials;
import org.junit.jupiter.api.Test;

import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class PreviewServiceTest {
    private static final Point A = new Point(1,2,3), B = new Point(2,2,3), SKIP = new Point(3,2,3);
    private static final String STONE = "minecraft:stone", DIRT = "minecraft:dirt";
    private static final Change PATH = new Change(A,new Cell(STONE,null),new Cell("minecraft:dirt_path",null));
    private static final Change LINK = new Change(B,new Cell("minecraft:oak_fence",null),
            new Cell("minecraft:oak_fence[west=true]",null));
    private static final Plan BASE = new Plan("trail",List.of(PATH));
    private static final Plan CONNECTED = new Plan("trail",List.of(PATH,LINK));
    private static final Map<String,Integer> COSTS = Map.of(STONE,-1,DIRT,1);

    private static class World implements PreviewService.World {
        Plan connected = CONNECTED;
        final Set<Point> blocked = new HashSet<>();
        final List<Point> visited = new ArrayList<>();
        boolean reachable = true;

        public Plan resolveConnections(Plan plan) { return connected; }
        public void validateReach(Plan plan) {
            if (!reachable) throw new IllegalStateException("Out of reach");
        }
        public void validateCell(Change change) {
            visited.add(change.point());
            if (blocked.contains(change.point())) throw new IllegalStateException("Obstructed");
        }
    }

    private static class Stock implements Materials.Resolved {
        int checks;
        public Map<String,Integer> stock() { return Map.of(STONE,2,DIRT,1,"minecraft:wool",21); }
        public void check(Map<String,Integer> costs) {
            assertEquals(COSTS,costs);
            checks++;
        }
        public void exchange(Map<String,Integer> costs, Runnable edit) { fail("Preview spent inventory"); }
    }

    private static PreviewService.Quote prepare(World world, Tool tool, boolean creative, Materials.Resolved stock) {
        // A skipped cell is a warning only. An obsolete estimate must never drive the exchange.
        var proposal = new PreviewService.Proposal(BASE,Set.of(SKIP),Map.of("minecraft:dirt_path",99),"");
        return PreviewService.prepare(world,tool,Tool.Tier.BASIC,creative,proposal,() -> stock);
    }

    @Test void everyToolQuotesTheConnectedPlanAndPreservesWarnings() {
        for (var tool : Tool.values()) {
            var world = new World();
            var stock = new Stock();
            var quote = prepare(world,tool,false,stock);
            assertEquals(CONNECTED,quote.plan());
            assertEquals(COSTS,quote.costs());
            assertEquals(tool == Tool.BRUSH ? stock.stock() : Map.of(STONE,2,DIRT,1),quote.stock());
            assertEquals(1,stock.checks);
            assertEquals(Set.of(SKIP),quote.blocked());
            assertEquals("",quote.message());
            assertEquals(List.of(A,B),world.visited);
            world.visited.clear();
            PreviewService.validateCommit(world,quote.plan(),false);
            assertEquals(List.of(A,B),world.visited);
            world.connected = BASE;
            assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,quote.plan(),false));
        }
    }

    @Test void allBlockedCellsRemainVisibleAndCannotBeRetriedAsShortages() {
        var world = new World();
        var stock = new Stock();
        world.blocked.addAll(List.of(A,B));
        var quote = prepare(world,Tool.CHISEL,false,stock);
        assertEquals("Obstructed",quote.message());
        assertEquals(Set.of(A,B,SKIP),quote.blocked());
        assertEquals(COSTS,quote.costs());
        assertNull(quote.retryable());
        assertEquals(0,stock.checks);
        assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,quote.plan(),false));
        world.blocked.clear();
        world.reachable = false;
        assertNull(prepare(world,Tool.MALLET,true,stock).retryable());
        assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,quote.plan(),false));
    }

    @Test void failedProjectionHighlightsTheUnsupportedCellWithoutAuthorizingItsPlan() {
        var world = new World() {
            @Override public Plan resolveConnections(Plan plan) {
                throw new PreviewService.BlockedCell(A,"Missing support");
            }
        };
        var quote = prepare(world,Tool.MALLET,false,new Stock());
        assertEquals("Missing support",quote.message());
        assertEquals(Set.of(A,SKIP),quote.blocked());
        assertEquals(BASE,quote.plan());
        assertNull(quote.retryable());
    }

    @Test void shortageKeepsTheExactBrushPlanForRetryAndCreativeStillChecksTheWorld() {
        var world = new World();
        var empty = Materials.fromSources(List.of());
        for (var tool : Tool.values()) {
            var missing = prepare(world,tool,false,empty);
            assertEquals("Missing 1 minecraft:dirt",missing.message());
            assertTrue(missing.shortage());
            assertEquals(CONNECTED,missing.retryable());
            var free = prepare(world,tool,true,empty);
            assertEquals("",free.message());
            assertEquals(COSTS,free.costs());
            world.blocked.add(B);
            assertNull(prepare(world,tool,true,empty).retryable());
            world.blocked.clear();
        }
    }

    @Test void survivalCapsIncludeConnectionsWhileTheTransactionBoundAlwaysApplies() {
        var changes = new ArrayList<Change>();
        for (int i = 0; i < 65; i++) changes.add(new Change(A.offset(0,i,0),EMPTY,new Cell(STONE,null)));
        var world = new World();
        world.connected = new Plan("form",changes);
        for (var tool : List.of(Tool.CHISEL,Tool.BRUSH)) {
            var quote = prepare(world,tool,false,new Stock());
            assertNull(quote.retryable());
            assertTrue(quote.message().contains("64"));
            assertEquals(world.connected,prepare(world,tool,true,new Stock()).retryable());
        }
        for (var tool : Tool.values()) {
            assertThrows(IllegalStateException.class,
                    () -> PreviewService.checkSize(tool,Tool.Tier.BASIC,true,MAX_CELLS + 1));
        }
    }

    @Test void replayIgnoresDistanceButStillChecksConnectionsAndEveryAffectedCell() {
        for (var mode : List.of("extrude","move","branch","paint","edit")) {
            var edit = new Plan(mode,List.of(PATH,LINK));
            for (var plan : List.of(edit,edit.inverse())) {
                var world = new World();
                world.reachable = false;
                world.connected = plan;
                assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,plan,false));
                PreviewService.validateCommit(world,plan,true);
                assertEquals(plan.changes().stream().map(Change::point).toList(),world.visited);
                world.blocked.add(B);
                assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,plan,true));
                world.blocked.clear();
                world.connected = BASE;
                assertThrows(IllegalStateException.class,() -> PreviewService.validateCommit(world,plan,true));
            }
        }
    }
}
