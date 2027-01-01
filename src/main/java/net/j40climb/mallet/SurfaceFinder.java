package net.j40climb.mallet;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.j40climb.mallet.edit.Extrusion;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static net.j40climb.mallet.BuildService.World.pos;
import static net.j40climb.mallet.edit.Plan.*;

/** One hover snapshot per player's tool session. A click always scans the live world. */
final class SurfaceFinder {
    private record Hover(ResourceKey<Level> dimension, ItemStack tool, Point face, BlockState state,
                         int tick, Extrusion.Surface surface) {
        boolean matches(Point hit, BlockState current, int age) {
            if (!surface.reusable(hit,age)) return false;
            // Check the cell under the cursor when crossing a seam in a mixed surface.
            return surface.oversized() ? current == state : WorkshopStates.supported(current)
                    && surface.cells().get(hit).block().equals(WorkshopStates.encode(current));
        }
    }
    private Hover last;
    private List<BlockPos> positions;
    private Map<Point,Cell> excluded;

    void clear() {
        last = null;
        positions = null;
        excluded = null;
    }

    /** Both tools send the same ordered positions while hovering within a group. */
    List<BlockPos> positions() {
        return positionsExcept(Map.of());
    }

    /** Extrude replaces the immutable full selection only on SELECT. Changing row count keeps this cache. */
    List<BlockPos> positionsExcept(Map<Point,Cell> selected) {
        if (positions == null || selected != excluded) {
            var cells = last.surface().cells().keySet();
            positions = selected.isEmpty() ? BuildService.World.positions(cells)
                    : cells.stream().filter(p -> !selected.containsKey(p)).map(BuildService.World::pos).toList();
            excluded = selected;
        }
        return positions;
    }

    Map<Point,Cell> hover(BuildService.World world, Point hit, Point face, int tick) {
        var dimension = world.level().dimension();
        var tool = world.player().getMainHandItem();
        var state = world.level().getBlockState(pos(hit));
        if (last == null || dimension != last.dimension() || tool != last.tool()
                || !face.equals(last.face()) || !last.matches(hit,state,tick - last.tick())) {
            clear();
            last = new Hover(dimension,tool,face,state,tick,survey(world,hit,face));
        }
        // Check the size after caching. Even an oversized group can reject repeated hovers for ten ticks.
        return last.surface().cells();
    }

    static Map<Point,Cell> scan(BuildService.World world, Point hit, Point face) {
        return survey(world,hit,face).cells();
    }

    /** Use the seed's family throughout the scan. A fence's connections or wood
     * species may differ, but the scan must not continue into a wall or a cube. */
    private static Object family(BlockState state, Level level, BlockPos at) {
        if (state.isCollisionShapeFullBlock(level,at)) return Block.class;
        Block block = state.getBlock();
        if (block instanceof FenceBlock) return FenceBlock.class;
        if (block instanceof WallBlock) return WallBlock.class;
        if (block instanceof StairBlock) return StairBlock.class;
        if (block instanceof SlabBlock) return SlabBlock.class;
        if (block instanceof FenceGateBlock) return FenceGateBlock.class;
        if (block instanceof TrapDoorBlock) return TrapDoorBlock.class;
        // Panes and metal bars share a base class, including weathering copper bars.
        if (block == Blocks.GLASS_PANE || block instanceof StainedGlassPaneBlock) return StainedGlassPaneBlock.class;
        if (block instanceof IronBarsBlock) return IronBarsBlock.class;
        if (block instanceof CarpetBlock) return CarpetBlock.class;
        if (block instanceof CandleBlock) return CandleBlock.class;
        return block;
    }

    private static Extrusion.Surface survey(BuildService.World world, Point hit, Point face) {
        var level = world.level();
        var engine = BuildService.engine(level);
        boolean extruding = ToolItem.held(world.player()).tool == Tool.MALLET;
        var origin = pos(hit);
        if (!level.isInWorldBounds(origin) || !level.hasChunkAt(origin))
            throw new IllegalStateException("Outside loaded world");
        Object seed = extruding ? family(level.getBlockState(origin),level,origin) : null;
        // Material eligibility is stable within this synchronous scan. Membership still varies per position.
        var materials = new IdentityHashMap<BlockState,String>();
        return Extrusion.survey(hit,face,p -> {
            var at = pos(p);
            if (!level.isInWorldBounds(at) || !level.hasChunkAt(at)) return EMPTY;
            var observed = level.getBlockState(at);
            if (observed.isAir() || extruding && PlacementCover.replaceable(observed)) return EMPTY;
            if (extruding && family(observed,level,at) != seed) return EMPTY;
            var id = materials.computeIfAbsent(observed,
                    s -> WorkshopStates.supported(s) ? world.checkedMaterial(s) : AIR);
            return id.equals(AIR) ? EMPTY : engine.withMembership(p,id);
        },outside -> {
            var at = pos(outside);
            if (!level.isInWorldBounds(at) || !level.hasChunkAt(at)) return false;
            var state = level.getBlockState(at);
            return extruding ? PlacementCover.open(state) : state.isAir();
        });
    }
}
