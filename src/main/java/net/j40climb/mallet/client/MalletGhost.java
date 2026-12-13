package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Only the exposed faces and outer edges of each group are needed to render the preview. */
public record MalletGhost(List<Line> lines, List<Face> faces) {
    static final int CUT = 0xffff9245, BLOCKED = 0xffff4444;
    public record Face(BlockPos pos, Direction normal, int color) {}

    static MalletGhost build(MalletPreview preview, Direction arrowDirection) {
        var lines = new ArrayList<Line>();
        var faces = new ArrayList<Face>();
        var placing = new HashSet<>(preview.footprint());
        var cutting = new HashSet<>(preview.removed());
        var blocked = new HashSet<>(preview.blocked());
        if (preview.mode().equals("break") || preview.mode().equals("opening")) cutting.addAll(placing);
        placing.removeAll(cutting);
        placing.removeAll(blocked);
        cutting.removeAll(blocked);
        addGroup(lines, faces, placing, WorkshopOutline.PREVIEW);
        addGroup(lines, faces, cutting, CUT);
        addGroup(lines, faces, blocked, BLOCKED);
        if (!placing.isEmpty() && MalletControls.adjustable(preview.shape()))
            arrow(lines, preview.footprint(), preview.removed(), arrowDirection);
        return new MalletGhost(List.copyOf(lines), List.copyOf(faces));
    }

    private static void addGroup(List<Line> lines, List<Face> faces, Set<BlockPos> group, int color) {
        WorkshopTarget.trace(lines, group, color);
        int fill = (color & 0xffffff) | (color == WorkshopOutline.PREVIEW ? 0x38000000 : 0x66000000);
        for (var direction : Direction.values()) {
            for (var pos : group) {
                if (!group.contains(pos.relative(direction))) faces.add(new Face(pos, direction, fill));
            }
        }
    }

    private static void arrow(List<Line> lines, List<BlockPos> cells, List<BlockPos> removed, Direction direction) {
        var x = cells.stream().mapToInt(BlockPos::getX).summaryStatistics();
        var z = cells.stream().mapToInt(BlockPos::getZ).summaryStatistics();
        double cx = (x.getMin() + x.getMax() + 1) / 2.0;
        double cz = (z.getMin() + z.getMax() + 1) / 2.0;
        // A shrinking wall still occupies its original height until the player confirms.
        double y = java.util.stream.Stream.concat(cells.stream(), removed.stream())
                .mapToInt(BlockPos::getY).max().orElseThrow() + 1.45;
        int dx = direction.getStepX(), dz = direction.getStepZ();
        double tx = cx + .8 * dx, tz = cz + .8 * dz;
        lines.add(new Line(cx - .8 * dx, y, cz - .8 * dz, tx, y, tz, WheelPalette.HONEY));
        for (int sign = -1; sign <= 1; sign += 2) {
            lines.add(new Line(tx, y, tz, cx + .3 * dx + sign * .35 * dz, y,
                    cz + .3 * dz - sign * .35 * dx, WheelPalette.HONEY));
        }
    }
}
