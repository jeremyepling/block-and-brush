package net.j40climb.mallet;

import java.util.LinkedHashMap;
import java.util.List;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import static net.j40climb.mallet.edit.Plan.*;

/** Incidental cover is transparent to building tools but remains a real, reversible world change. */
public final class PlacementCover {
    private PlacementCover() {}

    public static boolean open(BlockState state) { return state.isAir() || replaceable(state); }

    static boolean replaceable(BlockState state) {
        if (state.isAir() || state.hasBlockEntity()) return false;
        // Only free water and these aquatic plants. A wet stair, fence or chest is a structure.
        if (state.is(Blocks.WATER) || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                || kelp(state)) return true;
        if (!state.getFluidState().isEmpty()) return false;
        var block = state.getBlock();
        if (block instanceof CropBlock || block instanceof SaplingBlock) return false;
        if (state.is(Blocks.SNOW) || state.is(Blocks.VINE) || state.is(Blocks.HANGING_ROOTS)
                || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.PINK_PETALS)
                || block instanceof FlowerBlock || block instanceof TallFlowerBlock) return true;
        //? if >=26.1 {
        return state.is(Blocks.LEAF_LITTER) || state.is(Blocks.WILDFLOWERS) || state.is(Blocks.CACTUS_FLOWER)
                || state.canBeReplaced() && block instanceof VegetationBlock;
        //?} else {
        /*return state.canBeReplaced() && block instanceof BushBlock;
        *///?}
    }

    static boolean kelp(BlockState state) {
        return state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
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
        return capture(world,plan,null);
    }

    static Plan capture(BuildService.World world, Plan plan, PlacementObstructions obstructions) {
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
            var after = change.after();
            if (!state.getFluidState().isEmpty()) {
                var placed = WorkshopStates.decode(after.block());
                var wet = WorkshopStates.waterlog(placed);
                if (wet != null) after = after.painted(wet);
            }
            edits.put(point,new Change(point,snapshot(state),after));
            // Do not leave unsupported kelp to break into items on a later tick.
            if (kelp(state)) {
                for (var next = point.offset(0,1,0); !edits.containsKey(next); next = next.offset(0,1,0)) {
                    var above = level.getBlockState(BuildService.World.pos(next));
                    if (!kelp(above)) break;
                    edits.put(next,new Change(next,snapshot(above),water()));
                    if (obstructions != null) obstructions.dependsOn(next,point);
                    checkSize(edits.size());
                }
            }
            if (!doublePlant(state)) continue;
            int dy = upper(state) ? -1 : 1;
            var other = point.offset(0,dy,0);
            var mate = level.getBlockState(pos.offset(0,dy,0));
            if (!(dy == 1 ? paired(state,mate) : paired(mate,state)))
                throw new IllegalStateException("Check the tall plant at " + pos);
            if (edits.putIfAbsent(other,new Change(other,snapshot(mate),mate.getFluidState().isEmpty() ? EMPTY : water())) == null
                    && obstructions != null) obstructions.dependsOn(other,point);
            checkSize(edits.size());
        }
        return edits == null ? plan : new Plan(plan.operation(),List.copyOf(edits.values()));
    }

    private static Cell water() {
        return snapshot(Blocks.WATER.defaultBlockState());
    }

    private static Cell snapshot(BlockState state) {
        return new Cell(WorkshopStates.plantSnapshot(state),null);
    }
}
