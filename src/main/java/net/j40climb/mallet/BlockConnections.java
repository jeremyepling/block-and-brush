package net.j40climb.mallet;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import static net.j40climb.mallet.edit.Plan.*;

/** Compute the same connections for the preview, transaction and history replay. */
final class BlockConnections {
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST,
            Direction.SOUTH, Direction.WEST, Direction.UP);

    private static final List<Direction> ALL_SIDES = List.of(Direction.values());

    static boolean connector(BlockState state) {
        return state.getBlock() instanceof HugeMushroomBlock || state.getBlock() instanceof FenceBlock || state.getBlock() instanceof WallBlock
                || state.getBlock() instanceof IronBarsBlock || state.getBlock() instanceof FenceGateBlock;
    }

    static boolean touchesConnector(ServerLevel level, BlockPos p, BlockState after) {
        if (connector(after) || connector(level.getBlockState(p))) return true;
        for (var side : SIDES)
            if (connector(level.getBlockState(p.relative(side.getOpposite())))) return true;
        return level.getBlockState(p.above()).getBlock() instanceof HugeMushroomBlock;
    }

    private static BlockState read(ServerLevel level, Map<BlockPos,Change> edits, BlockPos p) {
        var change = edits.get(p);
        if (change != null) return WorkshopStates.decode(change.after().block());
        if (!level.hasChunkAt(p)) throw blocked(p,"Unloaded neighbor");
        return level.getBlockState(p);
    }

    private static PreviewService.BlockedCell blocked(BlockPos p, String message) {
        return new PreviewService.BlockedCell(new Point(p.getX(),p.getY(),p.getZ()),message);
    }

    static List<Change> resolve(BuildService.World world, List<Change> changes, PlacementObstructions obstructions) {
        var level = world.level();
        var edits = new LinkedHashMap<BlockPos,Change>();
        var pending = new TreeSet<BlockPos>(Comparator.<BlockPos>comparingInt(BlockPos::getY).reversed()
                .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        for (var change : changes) edits.put(BuildService.World.pos(change.point()),change);
        for (var p : edits.keySet()) {
            var state = read(level,edits,p);
            if (connector(state)) pending.add(p);
            if (state.is(Blocks.TNT) && level.hasNeighborSignal(p))
                throw blocked(p, "Unpower TNT before editing at " + p);
            if (state.is(Blocks.TNT) || state.is(Blocks.REDSTONE_BLOCK) || state.is(Blocks.SPONGE)) {
                for (var direction : Direction.values()) {
                    var neighbor = read(level, edits, p.relative(direction));
                    if (state.is(Blocks.SPONGE) && neighbor.getFluidState().is(net.minecraft.tags.FluidTags.WATER))
                        throw blocked(p, "Keep the sponge dry at " + p);
                    if (state.is(Blocks.TNT) && neighbor.is(Blocks.REDSTONE_BLOCK)
                            || state.is(Blocks.REDSTONE_BLOCK) && neighbor.is(Blocks.TNT))
                        throw blocked(p, "Separate TNT and redstone power at " + p);
                }
            }
            if (state.is(Blocks.DIRT_PATH)
                    && !read(level,edits,p.above()).isAir())
                throw blocked(p,"Leave space above the path at " + p);
            // Check the complete post-edit column. A stack can move together, but the lowest
            // falling block (including an unchanged one above a cut) must keep its support.
            if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(read(level,edits,p.below())))
                throw blocked(p,"Support the falling block at " + p);
            if (FallingBlock.isFree(state) && read(level,edits,p.above()).getBlock() instanceof FallingBlock)
                throw blocked(p,"Removing support would drop the block above " + p);
            if (state.getBlock() instanceof ConcretePowderBlock) {
                for (var side : Direction.values())
                    if (!read(level,edits,p.relative(side)).getFluidState().isEmpty())
                        throw blocked(p,"Keep concrete powder dry at " + p);
            }
            if (edits.get(p).after().block().startsWith(PLANT)) {
                // Undo may restore both halves in one transaction. Check the projected
                // pair, and require unchanged, live soil for the lower or single plant.
                if (PlacementCover.upper(state)) {
                    if (!PlacementCover.paired(read(level,edits,p.below()),state))
                        throw blocked(p,"Check the tall plant at " + p);
                } else if (state.is(Blocks.WATER)) {
                    // Both halves of seagrass and a cut kelp column leave free water behind.
                } else if (state.is(Blocks.TALL_SEAGRASS)) {
                    // Vanilla checks the fluid at the lower half. During undo the live
                    // cell is still the built block, so check the restored water instead.
                    var below = p.below();
                    var floor = read(level,edits,below);
                    var water = state.getFluidState();
                    if (!water.is(net.minecraft.tags.FluidTags.WATER) || !water.isSource()
                            || edits.containsKey(below) || !floor.isFaceSturdy(level,below,Direction.UP)
                            || floor.is(Blocks.MAGMA_BLOCK) || !PlacementCover.paired(state,read(level,edits,p.above())))
                        throw blocked(p,"Keep the plant supported at " + p);
                } else if (PlacementCover.kelp(state) && PlacementCover.kelp(read(level,edits,p.below()))) {
                    // The lower stem may be part of this same undo.
                } else if (state.is(Blocks.VINE) && read(level,edits,p.above()).is(Blocks.VINE)) {
                    // A hanging vine can be supported by the segment restored above it.
                } else if (!state.canSurvive(level,p)
                        || edits.containsKey(p.below()) && WorkshopStates.supportDirection(state) == Direction.DOWN
                        || PlacementCover.doublePlant(state) && !PlacementCover.paired(state,read(level,edits,p.above()))) {
                    throw blocked(p,"Keep the plant supported at " + p);
                }
            } else if (!state.isAir() && !WorkshopStates.buildingMaterial(state)
                    && !(state.getBlock() instanceof FallingBlock)) {
                var support = WorkshopStates.supportDirection(state);
                if (!state.canSurvive(level,p) || support != null && edits.containsKey(p.relative(support)))
                    throw blocked(p,"Keep the attachment supported at " + p);
            }
            if (read(level, edits, p.above()).getBlock() instanceof HugeMushroomBlock) pending.add(p.above());
            for (var side : SIDES) {
                var q = p.relative(side.getOpposite());
                if (connector(read(level,edits,q))) pending.add(q);
            }
        }
        // Walls depend on the block above. Resolve horizontal links first and the cap last.
        while (!pending.isEmpty()) {
            var p = pending.pollFirst();
            var original = read(level,edits,p);
            var change = edits.get(p);
            var point = new Point(p.getX(),p.getY(),p.getZ());
            boolean wet = !original.getFluidState().isEmpty();
            var state = original;
            for (var side : original.getBlock() instanceof HugeMushroomBlock ? ALL_SIDES : SIDES) {
                var q = p.relative(side);
                var neighbor = read(level,edits,q);
                var previous = state;
                //? if >=26.1 {
                state = state.updateShape(level,level,p,side,q,neighbor,level.getRandom());
                //?} else {
                /*state = state.updateShape(side,neighbor,level,p,q);
                *///?}
                if (obstructions != null && change == null && previous != state && edits.containsKey(q))
                    obstructions.dependsOn(point,edits.get(q).point());
            }
            if (state == original) continue;
            if (wet && change == null) {
                if (obstructions == null || !obstructions.exclude(point))
                    throw blocked(p,"Waterlogged connection at " + p);
                continue;
            }
            var before = change == null ? BuildService.engine(level).read(world,point) : change.before();
            var after = (change == null ? before : change.after()).painted(wet ? WorkshopStates.wetName(state) : WorkshopStates.encode(state));
            edits.put(p,new Change(point,before,after));
            checkSize(edits.size());
            if (read(level,edits,p.below()).getBlock() instanceof WallBlock) pending.add(p.below());
        }
        return List.copyOf(edits.values());
    }
}
