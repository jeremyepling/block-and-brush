package net.j40climb.mallet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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

    public static Vec3 look(Player player) {
        // A movement packet updates yaw before the server ticks head rotation. Match the
        // local player's camera immediately, retaining vanilla head tracking while riding.
        return player.isPassenger() ? player.getViewVector(1.0f)
                : player.calculateViewVector(player.getXRot(),player.getYRot());
    }

    public static final int AIR_DISTANCE = 8;

    /** A first corner prefers a real face. An unsupported Rectangle faces the player. */
    public static BlockHitResult corner(Player player, boolean rectangle, RectanglePlane plane) {
        var hit = pick(player,true);
        if (plane == null) {
            if (hit != null) return hit;
            var floating = air(player);
            return floating == null || !rectangle ? floating
                    : floating.withDirection(RectanglePlane.towardEye(look(player)));
        }
        Vec3 eye = player.getEyePosition();
        // Follow the backing surface right up to its edge. Other faces cannot rotate the sheet.
        if (hit != null && hit.getDirection() == plane.face()) {
            var adjacent = hit.getBlockPos().relative(plane.face());
            if (adjacent.get(plane.normal()) == plane.first().get(plane.normal()) && available(player,adjacent))
                return new BlockHitResult(hit.getLocation(),plane.face(),adjacent,false);
        }
        Vec3 end = plane.project(eye,look(player));
        if (end == null) return null;
        var target = plane.snap(end,pos -> available(player,pos) && PlacementCover.open(player.level().getBlockState(pos)));
        if (!available(player,target)) return null;
        if (hit != null && eye.distanceToSqr(hit.getLocation()) < eye.distanceToSqr(end)
                && !hit.getBlockPos().equals(BlockPos.containing(end))
                && !hit.getBlockPos().relative(hit.getDirection()).equals(target)) return null;
        return new BlockHitResult(end,plane.face(),target,false);
    }

    private static boolean available(Player player, BlockPos cell) {
        var level = player.level();
        return level.getWorldBorder().isWithinBounds(cell) && level.hasChunkAt(cell) && !level.isOutsideBuildHeight(cell);
    }

    public static BlockPos cornerCell(BlockPos hit, Direction face, BlockState support) {
        return PlacementCover.open(support) ? hit : hit.relative(face);
    }

    /** Air targets the cell itself. UP is a stable orientation, not an adjacent support face. */
    public static BlockHitResult air(Player player) {
        Vec3 eye = player.getEyePosition();
        return air(player,eye,eye.add(look(player).scale(AIR_DISTANCE)));
    }

    private static BlockHitResult air(Player player, Vec3 eye, Vec3 end) {
        var level = player.level();
        BlockPos cell = BlockPos.containing(end);
        if (!level.getWorldBorder().isWithinBounds(cell) || !level.hasChunkAt(cell)
                || level.isOutsideBuildHeight(cell) || !PlacementCover.open(level.getBlockState(cell))) return null;
        var ray = clip(player,eye,end,true);
        if (ray.getType() != HitResult.Type.MISS) return null;
        return new BlockHitResult(end, Direction.UP, cell, false);
    }

    public static BlockHitResult pick(Player player) {
        return pick(player, player instanceof ServerPlayer server
                && player.getMainHandItem().getItem() instanceof ToolItem tool && tool.tool.usesMalletPreview()
                && Tool.aimsThroughCover(tool.mode(server)));
    }

    public static BlockHitResult pick(Player player, boolean throughCover) {
        Vec3 eye = player.getEyePosition();
        // Include a face exactly on the endpoint, but never accept a further hit.
        Vec3 end = eye.add(look(player).scale(REACH + 1.0e-6));
        var block = clip(player,eye,end,throughCover);
        if (block.getType() != HitResult.Type.BLOCK
                || eye.distanceToSqr(block.getLocation()) > REACH * REACH + 1.0e-8
                || !player.level().getWorldBorder().isWithinBounds(block.getBlockPos())
                || !player.level().hasChunkAt(block.getBlockPos())) return null;
        return block;
    }

    private static BlockHitResult clip(Player player, Vec3 eye, Vec3 end, boolean throughCover) {
        return player.level().clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player) {
            @Override public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
                return throughCover && PlacementCover.replaceable(state) ? Shapes.empty() : super.getBlockShape(state,level,pos);
            }
        });
    }
}
