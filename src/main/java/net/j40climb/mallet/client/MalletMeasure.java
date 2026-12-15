package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Live block identity and face adjacency suffice, even for builds made without a Mallet. */
public record MalletMeasure(List<Run> runs, Height height) {
    static final MalletMeasure NONE = new MalletMeasure(List.of(), null);
    static final int MAX_RUN = 256;
    static final Object UNLOADED = new Object();
    private static final List<Direction> POSITIVE = List.of(Direction.EAST, Direction.UP, Direction.SOUTH);
    private static final Direction[] SIDES = Direction.values();

    public record Run(Direction.Axis axis, BlockPos start, BlockPos end) {
        public int length() { return start.distManhattan(end) + 1; }

        public List<BlockPos> centers() {
            int n = length();
            var first = start.relative(axis, (n - 1) / 2);
            return n % 2 == 1 ? List.of(first) : List.of(first, first.relative(axis, 1));
        }
    }

    public record Height(int min, int max) {}

    private static Object block(ClientLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) return null;
        if (!level.hasChunkAt(pos)) return UNLOADED;
        var state = level.getBlockState(pos);
        return state.isAir() ? null : state.getBlock();
    }

    static List<Run> runs(ClientLevel level, BlockPos hit) {
        return runs(pos -> block(level, pos), hit);
    }

    static List<Run> runs(Function<BlockPos, ?> world, BlockPos hit) {
        Object material = hit == null ? null : world.apply(hit);
        if (material == null || material == UNLOADED) return List.of();
        var runs = new ArrayList<Run>(3);
        for (var direction : POSITIVE) {
            var start = end(world, material, hit, direction.getOpposite());
            if (start == null) continue;
            var end = end(world, material, hit, direction);
            if (end == null || start.equals(end)) continue;
            var run = new Run(direction.getAxis(), start, end);
            if (run.length() <= MAX_RUN) runs.add(run);
        }
        return List.copyOf(runs);
    }

    // An unloaded edge or an exhausted budget cannot establish a midpoint.
    private static BlockPos end(Function<BlockPos, ?> world, Object material, BlockPos hit, Direction along) {
        var current = hit;
        for (int i = 0; i < MAX_RUN; i++) {
            var next = current.relative(along);
            var block = world.apply(next);
            if (block == UNLOADED) return null;
            if (!material.equals(block)) return current;
            if (i > 0) {
                // Stop at an isolated branch. A parallel row is part of a filled wall or floor.
                for (var side : SIDES) {
                    if (side.getAxis() == along.getAxis()) continue;
                    var neighbor = current.relative(side);
                    if (material.equals(world.apply(neighbor))
                            && !material.equals(world.apply(neighbor.relative(along.getOpposite())))
                            && !material.equals(world.apply(neighbor.relative(along)))) return current;
                }
            }
            current = next;
        }
        return null;
    }

    static Height height(ClientLevel level, MalletPreview preview) {
        return height(pos -> block(level, pos), id -> WorkshopStates.decode(id).getBlock(), preview);
    }

    /** Scan each selected vertical span once, including only actual preview changes in the total. */
    static Height height(Function<BlockPos, ?> world, Function<String, ?> decode, MalletPreview preview) {
        if (preview == null || !preview.mode().equals("extrude") || preview.selected().isEmpty()) return null;
        var pending = new HashSet<>(preview.selected());
        var removed = Set.copyOf(preview.removed());
        var blocked = Set.copyOf(preview.blocked());
        Function<BlockPos, Object> projected = pos -> {
            if (!preview.placements().isEmpty() && !blocked.contains(pos)) {
                var id = preview.placements().get(new Plan.Point(pos.getX(), pos.getY(), pos.getZ()));
                if (id != null) return decode.apply(id);
            }
            return world.apply(pos);
        };
        int min = Integer.MAX_VALUE, max = 0;
        int budget = 2 * Plan.MAX_CELLS;
        for (var source : preview.selected()) {
            if (!pending.contains(source)) continue;
            var material = world.apply(source);
            if (material == null || material == UNLOADED) return null;
            var bottom = source;
            while (material.equals(projected.apply(bottom.below()))) {
                if (source.getY() - bottom.getY() >= Plan.MAX_HEIGHT) return null;
                bottom = bottom.below();
            }
            int length = 0;
            // A cut through the middle separates two runs. Never count air between them.
            for (var pos = bottom; material.equals(projected.apply(pos)); pos = pos.above()) {
                if (--budget < 0) return null;
                pending.remove(pos);
                if (removed.contains(pos) && !blocked.contains(pos)) {
                    if (length > 0) min = Math.min(min, length);
                    length = 0;
                } else {
                    max = Math.max(max, ++length);
                }
            }
            if (length > 0) min = Math.min(min, length);
        }
        return new Height(max == 0 ? 0 : min, max);
    }
}
