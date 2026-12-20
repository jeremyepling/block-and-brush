package net.j40climb.mallet;

import java.util.function.UnaryOperator;
import net.j40climb.mallet.edit.BoxTransform;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** Apply the same world-axis operations as the box coordinates to native block properties. */
public final class BoxOrientation {
    private BoxOrientation() {}

    public static UnaryOperator<String> forTransform(BoxTransform transform) {
        Rotation rotation = switch (transform.turns()) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        Mirror mirror = switch (transform.flip()) {
            case 1 -> Mirror.FRONT_BACK;
            case 2 -> Mirror.LEFT_RIGHT;
            default -> Mirror.NONE;
        };
        return name -> WorkshopStates.encode(WorkshopStates.decode(name).rotate(rotation).mirror(mirror));
    }
}
