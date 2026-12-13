package net.j40climb.mallet;

import net.minecraft.core.Direction;
import net.j40climb.mallet.BrushPackets.Step;
import java.util.List;

/** Shared axis convention for box motion and extrusion. Distance is signed along the face. */
public record FaceMotion(Direction face, int distance) {
    public static Direction positive(Direction.Axis axis) {
        return switch (axis) {
            case X -> Direction.EAST;
            case Y -> Direction.UP;
            case Z -> Direction.SOUTH;
        };
    }

    public static Direction next(Direction current) {
        return switch (current.getAxis()) {
            case X -> Direction.UP;
            case Y -> Direction.SOUTH;
            case Z -> Direction.EAST;
        };
    }

    public static Step choose(Direction face) {
        return new Step("face" + face.getAxis().name(), face == positive(face.getAxis()) ? 1 : -1);
    }

    /** Reduce the entire batch before publishing it so a malformed tail cannot change a selection. */
    public FaceMotion adjust(List<Step> steps, int limit) {
        var normal = face;
        int height = distance;
        for (var step : steps) {
            if (step.axis().equals("height")) {
                height = Math.clamp((long)height + step.steps(),-limit,limit);
            } else {
                if (Math.abs(step.steps()) != 1) throw new IllegalArgumentException("Invalid face");
                Direction axis = switch (step.axis()) {
                    case "faceX" -> Direction.EAST;
                    case "faceY" -> Direction.UP;
                    case "faceZ" -> Direction.SOUTH;
                    default -> throw new IllegalArgumentException("Unknown extrusion axis");
                };
                normal = step.steps() > 0 ? axis : axis.getOpposite();
            }
        }
        return new FaceMotion(normal,height);
    }
}
