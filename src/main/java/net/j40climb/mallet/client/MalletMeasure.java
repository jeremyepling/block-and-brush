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

/** Straight runs of exposed blocks, even across seams in builds made without a Mallet. */
public record MalletMeasure(List<Run> runs, Height height) {
    static final MalletMeasure NONE = new MalletMeasure(List.of(), null);
    static final int MAX_RUN = 256;
    static final Object UNLOADED = new Object();
    private static final Object UNSUPPORTED = new Object();
    private static final Direction[] FACES = Direction.values();
    private static final List<Direction> POSITIVE = List.of(Direction.EAST, Direction.UP, Direction.SOUTH);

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
        return state.isAir() ? null : WorkshopStates.supported(state) ? state.getBlock() : UNSUPPORTED;
    }

    /** A wall's height ends where it meets buried ground. Unknown edges cannot prove an endpoint. */
    static Object exposed(Function<BlockPos, ?> world, BlockPos pos) {
        var block = world.apply(pos);
        if (block == null || block == UNSUPPORTED) return null;
        if (block == UNLOADED) return UNLOADED;
        boolean unknown = false;
        for (var face : FACES) {
            var neighbor = world.apply(pos.relative(face));
            if (neighbor == null) return block;
            if (neighbor == UNLOADED) unknown = true;
        }
        return unknown ? UNLOADED : null;
    }

    private static Function<BlockPos, ?> surface(ClientLevel level) {
        Function<BlockPos, ?> world = pos -> block(level, pos);
        return pos -> exposed(world, pos);
    }

    static List<Run> runs(ClientLevel level, BlockPos hit) {
        return runs(surface(level), hit);
    }

    static List<Run> runs(Function<BlockPos, ?> world, BlockPos hit) {
        Object material = hit == null ? null : world.apply(hit);
        if (material == null || material == UNLOADED) return List.of();
        var runs = new ArrayList<Run>(3);
        for (var direction : POSITIVE) {
            var start = end(world, hit, direction.getOpposite(), MAX_RUN);
            if (start == null) continue;
            var end = end(world, hit, direction, MAX_RUN - start.distManhattan(hit));
            if (end == null || start.equals(end)) continue;
            runs.add(new Run(direction.getAxis(), start, end));
        }
        return List.copyOf(runs);
    }

    // An unloaded edge or an exhausted budget cannot establish a midpoint.
    private static BlockPos end(Function<BlockPos, ?> world, BlockPos hit,
                                Direction along, int limit) {
        var current = hit;
        for (int i = 0; i < limit; i++) {
            var next = current.relative(along);
            var block = world.apply(next);
            if (block == UNLOADED) return null;
            if (block == null) return current;
            current = next;
        }
        return null;
    }

    static Height height(ClientLevel level, MalletPreview preview) {
        return height(surface(level), preview);
    }

    /** Scan each selected vertical span once, including only actual preview changes in the total. */
    static Height height(Function<BlockPos, ?> world, MalletPreview preview) {
        if (preview == null || !preview.mode().equals("extrude") || preview.selected().isEmpty()) return null;
        var pending = new HashSet<>(preview.selected());
        var removed = OutlineEdges.snapshot(preview.removed());
        var blocked = OutlineEdges.snapshot(preview.blocked());
        Function<BlockPos, Object> projected = pos -> {
            if (!preview.placements().isEmpty() && !blocked.contains(pos)) {
                var id = preview.placements().get(new Plan.Point(pos.getX(), pos.getY(), pos.getZ()));
                if (id != null) return id;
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
            for (var below = source.below(); ; below = below.below()) {
                var block = projected.apply(below);
                if (block == UNLOADED) return null;
                if (block == null) break;
                if (source.getY() - below.getY() > Plan.MAX_HEIGHT) return null;
                bottom = below;
            }
            int length = 0;
            boolean survives = false;
            // Every cell through the source was counted on the way down. Cuts split
            // that span into separate runs, but do not require a second world lookup.
            for (var pos = bottom; ; pos = pos.above()) {
                if (pos.getY() > source.getY()) {
                    var block = projected.apply(pos);
                    if (block == UNLOADED) return null;
                    if (block == null) break;
                }
                if (--budget < 0) return null;
                pending.remove(pos);
                if (removed.contains(pos) && !blocked.contains(pos)) {
                    if (length > 0) min = Math.min(min, length);
                    length = 0;
                } else {
                    survives = true;
                    max = Math.max(max, ++length);
                }
            }
            if (!survives) min = 0;
            else if (length > 0) min = Math.min(min, length);
        }
        return new Height(max == 0 ? 0 : min, max);
    }
}
