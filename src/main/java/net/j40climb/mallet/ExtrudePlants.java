package net.j40climb.mallet;

import java.util.LinkedHashMap;
import java.util.List;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import static net.j40climb.mallet.edit.Plan.*;

/** Ground cover is transparent to Extrude but remains a real, reversible world change. */
final class ExtrudePlants {
    private ExtrudePlants() {}

    static boolean open(BlockState state) { return state.isAir() || replaceable(state); }

    static boolean replaceable(BlockState state) {
        if (!state.canBeReplaced() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        //? if >=26.1 {
        return state.getBlock() instanceof VegetationBlock;
        //?} else {
        /*return state.getBlock() instanceof BushBlock;
        *///?}
    }

    static boolean doublePlant(BlockState state) {
        return state.getBlock() instanceof DoublePlantBlock && replaceable(state);
    }

    static boolean upper(BlockState state) {
        return doublePlant(state) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    static boolean paired(BlockState lower, BlockState upper) {
        return doublePlant(lower) && !upper(lower) && upper.is(lower.getBlock()) && upper(upper);
    }

    /** Bind the exact plants to the displayed plan. A one-layer placement still clears
     * both halves. Never remove plants in a column with no actual placement. */
    static Plan capture(BuildService.World world, Plan plan) {
        var level = world.level();
        LinkedHashMap<Point,Change> edits = null;
        for (var change : plan.changes()) {
            if (!change.before().equals(EMPTY)) continue;
            Point point = change.point();
            BlockPos pos = BuildService.World.pos(point);
            var state = level.getBlockState(pos);
            if (!replaceable(state)) continue;
            if (edits == null) {
                edits = new LinkedHashMap<>();
                for (var c : plan.changes()) edits.put(c.point(),c);
            }
            edits.put(point,new Change(point,snapshot(state),change.after()));
            if (!doublePlant(state)) continue;
            int dy = upper(state) ? -1 : 1;
            var other = point.offset(0,dy,0);
            var mate = level.getBlockState(pos.offset(0,dy,0));
            if (!(dy == 1 ? paired(state,mate) : paired(mate,state)))
                throw new IllegalStateException("Check the tall plant at " + pos);
            edits.putIfAbsent(other,new Change(other,snapshot(mate),EMPTY));
            checkSize(edits.size());
        }
        return edits == null ? plan : new Plan(plan.operation(),List.copyOf(edits.values()));
    }

    private static Cell snapshot(BlockState state) {
        return new Cell(WorkshopStates.plantSnapshot(state),null);
    }
}
