package net.j40climb.mallet;

import java.util.*;
import java.util.function.Supplier;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.edit.Plan.Change;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.storage.Materials;
import net.j40climb.mallet.storage.PlayerMaterials;

/** Tool planners own the shape. This service quotes the exact connected transaction. */
final class PreviewService {
    private PreviewService() {}

    interface World {
        Plan resolveConnections(Plan plan);
        /** Project a fresh build, or return null when every placement is occupied. */
        default Plan resolveConstruction(Plan plan, Set<Point> skipped) { return resolveConnections(plan); }
        void validateReach(Plan plan);
        void validateCell(Change change);
        default void validateEntities(Plan plan) {}
    }

    /** Warnings mark cells skipped by a planner. A non-empty message prevents submission. */
    record Proposal(Plan plan, Set<Point> warnings, Map<String,Integer> estimate, String message, boolean construction) {
        Proposal(Plan plan, Set<Point> warnings, Map<String,Integer> estimate, String message) {
            this(plan,warnings,estimate,message,false);
        }
        Proposal(Plan plan) { this(plan,Set.of(),Map.of(),""); }
    }

    record Quote(Plan plan, Map<String,Integer> costs, Map<String,Integer> stock,
                 Set<Point> blocked, String message, boolean shortage) {
        /** A brush may re-stage this same exchange after the player frees a slot. */
        Plan retryable() { return message.isEmpty() || shortage ? plan : null; }
    }

    static void checkSize(Tool tool, Tool.Tier tier, boolean creative, int changes) {
        Plan.checkSize(changes);
        if (!tool.usesMalletPreview() && !creative) tier.check(changes);
    }

    static Quote prepare(BuildService.World world, ToolItem item, Proposal proposal) {
        return prepare(world,item.tool,item.tier,ToolItem.creativeBuilding(world.player()),proposal,
                () -> PlayerMaterials.resolve(world.player()));
    }

    static Quote prepare(World world, Tool tool, Tool.Tier tier, boolean creative,
                         Proposal proposal, Supplier<Materials.Resolved> sources) {
        Plan plan = proposal.plan();
        String message = proposal.message();
        var blocked = new LinkedHashSet<>(proposal.warnings());
        if (plan != null) {
            try {
                plan = proposal.construction() ? world.resolveConstruction(plan,blocked) : world.resolveConnections(plan);
                if (plan == null)
                    return new Quote(null,Map.of(),Map.of(),Set.copyOf(blocked),
                            message.isEmpty() ? "All destinations occupied" : message,false);
                checkSize(tool,tier,creative,plan.changes().size());
                String validation = validate(world,plan,blocked,false);
                if (message.isEmpty()) message = validation;
            } catch (IllegalStateException | IllegalArgumentException invalid) {
                if (invalid instanceof BlockedCell cell) blocked.add(cell.point);
                if (message.isEmpty()) message = reason(invalid);
            }
        }
        // Obstructed Mallet geometry may still carry a visual estimate without a transaction.
        var costs = plan == null ? proposal.estimate() : plan.costs();
        Map<String,Integer> stock = Map.of();
        boolean shortage = false;
        if (tool == Tool.BRUSH || !costs.isEmpty()) {
            try {
                var materials = sources.get();
                var balances = tool == Tool.BRUSH ? materials.stock() : materials.stock(costs.keySet());
                // Paintbrush additionally offers the player's stock in the swatch picker.
                if (tool == Tool.BRUSH) stock = balances;
                else {
                    var relevant = new HashMap<String,Integer>();
                    for (var id : costs.keySet()) {
                        int count = balances.getOrDefault(id,0);
                        if (count > 0) relevant.put(id,count);
                    }
                    stock = relevant;
                }
                if (plan != null && message.isEmpty() && !creative) materials.check(costs);
            } catch (Materials.Shortage missing) {
                if (message.isEmpty()) {
                    shortage = true;
                    message = reason(missing);
                }
            } catch (IllegalStateException invalid) {
                if (message.isEmpty()) message = reason(invalid);
            }
        }
        return new Quote(plan,costs,Map.copyOf(stock),Collections.unmodifiableSet(blocked),message,shortage);
    }

    /** The engine repeats projection, reach and per-cell checks against the live world before spending. */
    static void validateCommit(World world, Plan plan, boolean replay) {
        if (!world.resolveConnections(plan).equals(plan))
            throw new IllegalStateException("Connections changed. Preview again");
        validate(world,plan,null,replay);
    }

    private static String validate(World world, Plan plan, Set<Point> blocked, boolean replay) {
        // History belongs to the current dimension. Distance limits acquisition only.
        if (!replay) world.validateReach(plan);
        String message = "";
        for (var change : plan.changes()) {
            try {
                world.validateCell(change);
            } catch (IllegalStateException invalid) {
                if (blocked == null) throw invalid;
                blocked.add(change.point());
                if (message.isEmpty()) message = reason(invalid);
            }
        }
        if (message.isEmpty()) world.validateEntities(plan);
        return message;
    }

    static final class BlockedCell extends IllegalStateException {
        final Point point;
        BlockedCell(Point point, String message) {
            super(message);
            this.point = point;
        }
    }

    static String reason(RuntimeException error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return "Invalid placement";
        return message.substring(0,Math.min(512,message.length()));
    }
}
