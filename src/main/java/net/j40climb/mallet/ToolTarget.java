package net.j40climb.mallet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Tool-only, eye-to-face reach. Never change vanilla attack, container or offhand reach. */
public final class ToolTarget {
    public static final double REACH = 30.0;

    private ToolTarget() {}

    // Selection and replay need room for the block center and adjacent placement.
    // Actual targets always use the exact eye-to-face distance.
    static boolean nearby(Player player, BlockPos pos) {
        double radius = REACH + 2;
        return player.getEyePosition().distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= radius * radius;
    }

    public static BlockHitResult pick(Player player) {
        // Include a face exactly on the endpoint, but never accept a further hit.
        var hit = player.pick(REACH + 1.0e-6, 1.0f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK
                || player.getEyePosition().distanceToSqr(hit.getLocation()) > REACH * REACH + 1.0e-8
                || !player.level().getWorldBorder().isWithinBounds(block.getBlockPos())
                || !player.level().hasChunkAt(block.getBlockPos())) return null;
        return block;
    }
}
