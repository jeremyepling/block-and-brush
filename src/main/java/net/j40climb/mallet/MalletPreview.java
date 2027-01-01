package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Plan.Point;
import net.j40climb.mallet.edit.Roof;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Render-only snapshot. No client-supplied positions, state IDs or costs can be committed. */
public record MalletPreview(String mode, String shape, Direction facing,
                            int width, int height, int length, int rise,
                            int moveX, int moveY, int moveZ,
                            List<BlockPos> footprint, List<BlockPos> removed, List<BlockPos> blocked,
                            Map<Point,String> placements, Map<String,Integer> costs, Map<String,Integer> stock,
                            boolean creative, String message,
                            List<BlockPos> vertices, List<BlockPos> extension, boolean closing,
                            List<BlockPos> selected, List<BlockPos> candidate,
                            Map<BlockPos,Direction> arrows, Roof roof, ChiselSettings chisel, ExtrudeStop stop) {
    public MalletPreview(String mode, String shape, Direction facing,
                         int width, int height, int length, int rise, int moveX, int moveY, int moveZ,
                         List<BlockPos> footprint, List<BlockPos> removed, List<BlockPos> blocked,
                         Map<Point,String> placements, Map<String,Integer> costs, Map<String,Integer> stock,
                         boolean creative, String message, List<BlockPos> vertices, List<BlockPos> extension,
                         boolean closing, List<BlockPos> selected, List<BlockPos> candidate,
                         Map<BlockPos,Direction> arrows, Roof roof) {
        this(mode,shape,facing,width,height,length,rise,moveX,moveY,moveZ,footprint,removed,blocked,
                placements,costs,stock,creative,message,vertices,extension,closing,selected,candidate,arrows,roof,null);
    }

    public MalletPreview(String mode, String shape, Direction facing,
                         int width, int height, int length, int rise, int moveX, int moveY, int moveZ,
                         List<BlockPos> footprint, List<BlockPos> removed, List<BlockPos> blocked,
                         Map<Point,String> placements, Map<String,Integer> costs, Map<String,Integer> stock,
                         boolean creative, String message, List<BlockPos> vertices, List<BlockPos> extension,
                         boolean closing, List<BlockPos> selected, List<BlockPos> candidate,
                         Map<BlockPos,Direction> arrows, Roof roof, ChiselSettings chisel) {
        this(mode,shape,facing,width,height,length,rise,moveX,moveY,moveZ,footprint,removed,blocked,
                placements,costs,stock,creative,message,vertices,extension,closing,selected,candidate,arrows,roof,
                chisel,ExtrudeStop.MANUAL);
    }

    // The strip uses length, rise and facing. Height keeps the signed manual distance even on
    // automatic stops, and the arrow describes the direction of travel independently of the strip.
    public int fillRows() { return Tool.usesSurface(mode) && rise > 0 ? length : 0; }
    public int fillMaxRows() { return Tool.usesSurface(mode) ? rise : 0; }
    public Direction.Axis fillStripAxis() { return facing.getAxis(); }

    // Like the extrusion strip, box modes reuse the otherwise idle rise field.
    public boolean solidCube() { return mode.equals("cube") && rise == 1; }
    public int turns() { return mode.equals("move") || mode.equals("paste") ? rise % 4 : 0; }
    public int flip() { return mode.equals("move") || mode.equals("paste") ? rise / 4 : 0; }

    public List<BlockPos> moveReplacements() {
        return message.isBlank() && (mode.equals("paste") || mode.equals("move")
                && (moveX != 0 || moveY != 0 || moveZ != 0 || rise != 0))
                ? extension : List.of();
    }

    /** Keep the selected shape visible while requesting a new offer with no hover target. */
    public MalletPreview withoutCandidate() {
        return new MalletPreview(mode,shape,facing,width,height,length,rise,moveX,moveY,moveZ,
                footprint,removed,blocked,placements,costs,stock,creative,message,vertices,extension,
                closing,selected,List.of(),arrows,roof,chisel,stop);
    }

    public MalletPreview {
        footprint = List.copyOf(footprint);
        removed = List.copyOf(removed);
        blocked = List.copyOf(blocked);
        placements = Map.copyOf(placements);
        costs = Map.copyOf(costs);
        stock = Map.copyOf(stock);
        vertices = List.copyOf(vertices);
        extension = List.copyOf(extension);
        selected = List.copyOf(selected);
        candidate = List.copyOf(candidate);
        arrows = Map.copyOf(arrows);
    }
}
