package net.j40climb.mallet.client;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.j40climb.mallet.client.WorkshopTarget.Line;

/** Move has no material at the first corner. Other modes wait for the full server preview. */
final class FirstPoint {
    private BlockPos position;
    private List<Line> lines;

    static boolean supports(String mode) {
        return mode.equals("move");
    }

    List<Line> lines(BlockPos point) {
        if (point.equals(position)) return lines;
        position = point.immutable();
        var result = new ArrayList<Line>();
        OutlineEdges.trace(result,Set.of(position),WorkshopOutline.PREVIEW);
        return lines = List.copyOf(result);
    }
}
