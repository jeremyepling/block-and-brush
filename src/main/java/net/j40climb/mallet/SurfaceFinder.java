package net.j40climb.mallet;

import java.util.Map;
import net.j40climb.mallet.edit.Extrusion;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import static net.j40climb.mallet.BuildService.World.pos;
import static net.j40climb.mallet.edit.Plan.*;

/** One hover snapshot per player's tool session. A click always scans the live world. */
final class SurfaceFinder {
    private record Hover(ResourceKey<Level> dimension, ItemStack tool, Point face, BlockState state,
                         int tick, Map<Point,Cell> cells) {}
    private Hover last;

    void clear() { last = null; }

    Map<Point,Cell> hover(BuildService.World world, Point hit, Point face, int tick) {
        var dimension = world.level().dimension();
        var tool = world.player().getMainHandItem();
        var state = world.level().getBlockState(pos(hit));
        if (last != null && dimension == last.dimension() && tool == last.tool()
                && face.equals(last.face()) && state == last.state()
                && Extrusion.reusable(last.cells(),hit,tick - last.tick())) return last.cells();
        // A failed scan invalidates the prior group. Hits never extend its lifetime.
        last = null;
        var cells = scan(world,hit,face);
        last = new Hover(dimension,tool,face,state,tick,cells);
        return cells;
    }

    static Map<Point,Cell> scan(BuildService.World world, Point hit, Point face) {
        var level = world.level();
        var source = level.getBlockState(pos(hit)).getBlock();
        var engine = BuildService.engine(level);
        return Extrusion.surface(hit,face,p -> {
            var at = pos(p);
            if (!level.isInWorldBounds(at) || !level.hasChunkAt(at) || !level.getBlockState(at).is(source))
                return EMPTY;
            return engine.read(world,p);
        },outside -> {
            var at = pos(outside);
            return level.isInWorldBounds(at) && level.hasChunkAt(at) && level.getBlockState(at).isAir();
        });
    }
}
