package net.j40climb.mallet;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.j40climb.mallet.edit.Extrusion;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import static net.j40climb.mallet.BuildService.World.pos;
import static net.j40climb.mallet.edit.Plan.*;

/** One hover snapshot per player's tool session. A click always scans the live world. */
final class SurfaceFinder {
    private record Hover(ResourceKey<Level> dimension, ItemStack tool, Point face, BlockState state,
                         int tick, Extrusion.Surface surface) {}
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
                || !face.equals(last.face()) || state != last.state()
                || !last.surface().reusable(hit,tick - last.tick())) {
            clear();
            last = new Hover(dimension,tool,face,state,tick,survey(world,hit,face,state));
        }
        // Check the size after caching. Even an oversized group can reject repeated hovers for ten ticks.
        return last.surface().cells();
    }

    static Map<Point,Cell> scan(BuildService.World world, Point hit, Point face) {
        return survey(world,hit,face,world.level().getBlockState(pos(hit))).cells();
    }

    private static Extrusion.Surface survey(BuildService.World world, Point hit, Point face, BlockState state) {
        var level = world.level();
        var source = state.getBlock();
        var engine = BuildService.engine(level);
        // Material eligibility is stable within this synchronous scan. Membership still varies per position.
        var materials = new IdentityHashMap<BlockState,String>();
        return Extrusion.survey(hit,face,p -> {
            var at = pos(p);
            if (!level.isInWorldBounds(at) || !level.hasChunkAt(at)) return EMPTY;
            var observed = level.getBlockState(at);
            if (!observed.is(source)) return EMPTY;
            return engine.withMembership(p,materials.computeIfAbsent(observed,world::checkedMaterial));
        },outside -> {
            var at = pos(outside);
            return level.isInWorldBounds(at) && level.hasChunkAt(at) && level.getBlockState(at).isAir();
        });
    }
}
