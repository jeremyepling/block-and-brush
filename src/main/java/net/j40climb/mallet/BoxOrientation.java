package net.j40climb.mallet;

import java.util.function.UnaryOperator;
import net.j40climb.mallet.edit.BoxTransform;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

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
        return name -> {
            BlockState state = WorkshopStates.decode(name).rotate(rotation).mirror(mirror);
            return WorkshopStates.encode(transform.flip() == 3 ? invert(state) : state);
        };
    }

    private static BlockState invert(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HALF)) {
            Half half = state.getValue(BlockStateProperties.HALF);
            return state.setValue(BlockStateProperties.HALF,half == Half.TOP ? Half.BOTTOM : Half.TOP);
        }
        if (state.hasProperty(SlabBlock.TYPE)) {
            return state.setValue(SlabBlock.TYPE,switch (state.getValue(SlabBlock.TYPE)) {
                case TOP -> SlabType.BOTTOM;
                case BOTTOM -> SlabType.TOP;
                case DOUBLE -> SlabType.DOUBLE;
            });
        }
        if (state.hasProperty(BlockStateProperties.HANGING)) return state.cycle(BlockStateProperties.HANGING);
        if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction facing = state.getValue(BlockStateProperties.FACING);
            return facing.getAxis() == Direction.Axis.Y
                    ? state.setValue(BlockStateProperties.FACING,facing.getOpposite()) : state;
        }
        Direction support = WorkshopStates.supportDirection(state);
        if (support != null && support.getAxis() == Direction.Axis.Y && !WorkshopStates.buildingMaterial(state))
            throw new IllegalStateException("Cannot turn " + WorkshopStates.encode(state) + " upside down");
        return state;
    }
}
