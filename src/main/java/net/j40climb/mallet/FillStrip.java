package net.j40climb.mallet;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.j40climb.mallet.edit.Plan.Cell;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.Vec3;

/** The first click fixes the row directions, independently of the current extrusion direction. */
final class FillStrip {
    private final Axis along, across;
    private final int sign, origin;
    private final int[] lines;
    private final int first;

    private FillStrip(Axis along, Axis across, int sign, int origin, Map<Point, Cell> selected) {
        this.along = along;
        this.across = across;
        this.sign = sign;
        this.origin = origin;
        lines = selected.keySet().stream().mapToInt(this::line).distinct().sorted().toArray();
        first = Arrays.binarySearch(lines, origin);
        if (first < 0) throw new IllegalArgumentException("Missing first extrusion row");
    }

    static FillStrip start(BlockPos block, Direction face, Vec3 hit, Direction looking, Map<Point, Cell> selected) {
        // Project into the clicked face. On an exact tie prefer horizontal wall rows,
        // or rows across the player's view for a floor or ceiling.
        Axis normal = face.getAxis();
        Axis u = normal == Axis.Y ? looking.getAxis() : Axis.Y;
        Axis v = normal == Axis.X || u == Axis.X ? Axis.Z : Axis.X;
        Vec3 offset = hit.subtract(Vec3.atCenterOf(block));
        boolean nearU = Math.abs(offset.get(u)) >= Math.abs(offset.get(v));
        Axis across = nearU ? u : v;
        int sign = offset.get(across) > 0 ? -1 : 1;
        return new FillStrip(nearU ? v : u, across, sign, sign * block.get(across), selected);
    }

    FillStrip expanded(Map<Point, Cell> selected) {
        return new FillStrip(along, across, sign, origin, selected);
    }

    Axis along() { return along; }
    int maxRows() { return lines.length; }

    record Adjustment(FaceMotion motion, int rows, ExtrudeStop stop) {}

    /** Validate the whole ordered batch before publishing any changes to the selection. */
    Adjustment adjust(FaceMotion motion, int rows, ExtrudeStop stop, List<BrushPackets.Step> steps, int limit) {
        for (var step : steps) {
            switch (step.axis()) {
                case "rows" -> rows = !ExtrudeStop.hasRows(lines.length) ? 0 : Math.clamp(rows + step.steps(), 0, lines.length);
                case "stop" -> stop = ExtrudeStop.fromStep(step.steps());
                default -> {
                    if (step.axis().equals("height") && !stop.manualDistance())
                        throw new IllegalArgumentException("Choose Manual to adjust distance");
                    motion = motion.adjust(List.of(step), limit);
                }
            }
        }
        return new Adjustment(motion, rows, stop);
    }

    private int line(Point p) {
        return sign * across.choose(p.x(), p.y(), p.z());
    }

    Map<Point, Cell> select(Map<Point, Cell> all, int rows) {
        if (rows == 0 || rows == lines.length) return all;
        // Grow away from the near edge, then include earlier rows once we reach the far edge.
        int start = Math.min(first, lines.length - rows);
        int low = lines[start], high = lines[start + rows - 1];
        var strip = new LinkedHashMap<Point, Cell>();
        all.forEach((p, cell) -> {
            int row = line(p);
            if (row >= low && row <= high) strip.put(p, cell);
        });
        return Collections.unmodifiableMap(strip);
    }
}
