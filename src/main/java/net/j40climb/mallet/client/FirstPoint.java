package net.j40climb.mallet.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.j40climb.mallet.client.WorkshopTarget.Line;

/** One transient cursor. Predict no volume, material, or edit authority. */
final class FirstPoint {
    private String mode;
    private BlockPos position;
    private List<Line> lines;

    static boolean supports(String mode) {
        return switch (mode) {
            case "break", "move", "line", "circle" -> true;
            default -> false;
        };
    }

    List<Line> lines(String mode, BlockPos hit, Direction side) {
        BlockPos point = switch (mode) {
            case "line", "circle" -> hit.relative(side);
            default -> hit;
        };
        if (mode.equals(this.mode) && point.equals(position)) return lines;
        this.mode = mode;
        position = point.immutable();
        var result = new ArrayList<Line>();
        var cells = Set.of(position);
        int color = switch (mode) {
            case "break" -> MalletGhost.CUT;
            case "move" -> WorkshopOutline.PREVIEW;
            case "circle" -> WheelPalette.HONEY;
            default -> MalletGhost.BORDER;
        };
        OutlineEdges.trace(result,cells,color);
        if (mode.equals("break")) MalletGhost.crosses(result,cells);
        return lines = List.copyOf(result);
    }
}
