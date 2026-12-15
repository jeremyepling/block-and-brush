package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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
            var start = end(world, material, hit, direction.getOpposite(), MAX_RUN);
            if (start == null) continue;
            var end = end(world, material, hit, direction, MAX_RUN - start.distManhattan(hit));
            if (end == null || start.equals(end)) continue;
            runs.add(new Run(direction.getAxis(), start, end));
        }
        return List.copyOf(runs);
    }

    // An unloaded edge or an exhausted budget cannot establish a midpoint.
    private static BlockPos end(Function<BlockPos, ?> world, Object material, BlockPos hit,
                                Direction along, int limit) {
        var current = hit;
        int previousSides = 0, sides = 0;
        for (int i = 0; i < limit; i++) {
            var next = current.relative(along);
            var block = world.apply(next);
            if (block == UNLOADED) return null;
            if (!material.equals(block)) return current;
            if (i > 0) {
                // Slide three cross sections along the row. A side present only in the
                // middle is an isolated branch, while parallel strips belong to the wall.
                if (i == 1) {
                    previousSides = sides(world, material, hit, along);
                    sides = sides(world, material, current, along);
                }
                int nextSides = sides(world, material, next, along);
                if ((sides & ~previousSides & ~nextSides) != 0) return current;
                previousSides = sides;
                sides = nextSides;
            }
            current = next;
        }
        return null;
    }

    private static int sides(Function<BlockPos, ?> world, Object material, BlockPos pos, Direction along) {
        int mask = 0;
        for (var side : SIDES)
            if (side.getAxis() != along.getAxis() && material.equals(world.apply(pos.relative(side))))
                mask |= 1 << side.ordinal();
        return mask;
    }

    static Height height(ClientLevel level, MalletPreview preview) {
        return height(pos -> block(level, pos), id -> WorkshopStates.decode(id).getBlock(), preview);
    }

    /** Scan each selected vertical span once, including only actual preview changes in the total. */
    static Height height(Function<BlockPos, ?> world, Function<String, ?> decode, MalletPreview preview) {
        if (preview == null || !preview.mode().equals("extrude") || preview.selected().isEmpty()) return null;
        var pending = new HashSet<>(preview.selected());
        var removed = OutlineEdges.snapshot(preview.removed());
        var blocked = OutlineEdges.snapshot(preview.blocked());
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
            for (var below = source.below(); material.equals(projected.apply(below)); below = below.below()) {
                if (source.getY() - below.getY() > Plan.MAX_HEIGHT) return null;
                bottom = below;
            }
            int length = 0;
            // Every cell through the source already matched on the way down. Cuts split
            // that span into separate runs, but do not require a second world lookup.
            for (var pos = bottom; pos.getY() <= source.getY() || material.equals(projected.apply(pos)); pos = pos.above()) {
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
