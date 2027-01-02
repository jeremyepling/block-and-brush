package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A single server-thread transaction. Quotes discard this without moving anything. */
final class PlacementDisplacement {
    private static final int SIDE_LIMIT = 8;
    private static final int LIFT_LIMIT = 4;
    private static final double EPSILON = 1.0e-6;
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    private record Move(Entity entity, Vec3 from, Vec3 to, AABB destination) {}
    private final ServerLevel level;
    private final Map<BlockPos, BlockState> finished = new HashMap<>();
    private final List<Move> moves = new ArrayList<>();
    private int attempted;

    private PlacementDisplacement(ServerLevel level) {
        this.level = level;
    }

    static PlacementDisplacement plan(ServerLevel level, ServerPlayer player, Plan plan) {
        return plan(level,player,plan,null);
    }

    /** Only an unquoted build can shrink. Confirmation, staging and history use the strict path. */
    static Set<Point> obstructions(ServerLevel level, ServerPlayer player, Plan plan) {
        var blocked = new LinkedHashSet<Point>();
        plan(level,player,plan,blocked);
        return blocked;
    }

    static AABB bounds(BlockPos pos, BlockState state) {
        var box = new AABB(pos);
        return barrier(state) ? box.expandTowards(0, .5, 0) : box;
    }

    private static PlacementDisplacement plan(ServerLevel level, ServerPlayer player, Plan plan, Set<Point> blocked) {
        var result = new PlacementDisplacement(level);
        var affected = new LinkedHashMap<Entity, List<Point>>();
        for (var change : plan.changes()) {
            var pos = BuildService.World.pos(change.point());
            var before = WorkshopStates.decode(change.before().block());
            var after = WorkshopStates.decode(change.after().block());
            if (after.isAir() || before == after
                    || before.getBlock() == after.getBlock() && before.getBlock() instanceof HugeMushroomBlock
                    || BuildService.World.sameGeometry(level, pos, before, after)) continue;
            var bounds = bounds(pos,after);
            if (blocked != null && player.getBoundingBox().intersects(bounds)) {
                blocked.add(change.point());
                continue;
            }
            for (var entity : level.getEntities(player, bounds, e -> true)) {
                if (!movable(entity)) {
                    if (blocked != null) {
                        blocked.add(change.point());
                        break;
                    }
                    throw new PreviewService.BlockedCell(change.point(), "Occupied by " + entity.getName().getString() + " at " + pos.toShortString());
                }
                if (blocked == null && affected.containsKey(entity)) continue;
                var shape = after.getCollisionShape(level, pos, CollisionContext.of(entity));
                if (dangerous(entity, after) || shape.toAabbs().stream().anyMatch(b -> b.move(pos).intersects(entity.getBoundingBox())))
                    affected.computeIfAbsent(entity, ignored -> new ArrayList<>()).add(change.point());
            }
        }
        // Remove fixed obstructions before looking for exits. A skipped cell may be a safe exit.
        if (affected.isEmpty() || blocked != null && !blocked.isEmpty()) return result;
        // Include removals and unchanged guard cells too. A later write could take the floor away.
        for (var change : plan.changes())
            result.finished.put(BuildService.World.pos(change.point()), WorkshopStates.decode(change.after().block()));
        for (var entry : affected.entrySet()) {
            var entity = entry.getKey();
            var delta = result.destination(entity);
            if (delta == null) {
                if (blocked != null) {
                    blocked.addAll(entry.getValue());
                    continue;
                }
                throw new PreviewService.BlockedCell(entry.getValue().getFirst(), "No safe place to move " + entity.getName().getString()
                        + " near " + entity.blockPosition().toShortString());
            }
            result.moves.add(new Move(entity, entity.position(), entity.position().add(delta), entity.getBoundingBox().move(delta)));
        }
        return result;
    }

    private static boolean loose(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb;
    }

    private static boolean movable(Entity entity) {
        return entity.isAlive() && !entity.isPassenger() && !entity.isVehicle()
                && !entity.getType().builtInRegistryHolder().is(EntityTypeTags.AQUATIC)
                && !(entity instanceof Shulker) && !(entity instanceof EnderDragon)
                && (loose(entity) || entity instanceof Mob mob && !mob.isLeashed() && !mob.isSleeping());
    }

    private static boolean barrier(BlockState state) {
        return state.getBlock() instanceof FenceBlock || state.getBlock() instanceof WallBlock
                || state.getBlock() instanceof FenceGateBlock;
    }

    private static boolean dangerous(Entity entity, BlockState state) {
        return !state.getFluidState().isEmpty() || entity.getType().isBlockDangerous(state)
                || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.LAVA_CAULDRON) || state.is(Blocks.POINTED_DRIPSTONE)
                || state.getBlock() instanceof CampfireBlock || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY);
    }

    private Vec3 destination(Entity entity) {
        // Prefer lifting onto raised terrain. For a tall narrow wall, try the nearest side first.
        var lift = exit(entity, Direction.UP, LIFT_LIMIT);
        if (lift != null && (lift.y <= 1 || broadTop(entity.position().add(lift)))) return lift;
        Vec3 nearest = null;
        for (var side : SIDES) {
            var delta = exit(entity, side, SIDE_LIMIT);
            if (delta != null && (nearest == null || delta.lengthSqr() < nearest.lengthSqr())) nearest = delta;
        }
        return nearest != null ? nearest : lift;
    }

    private boolean broadTop(Vec3 landing) {
        var floor = BlockPos.containing(landing.x, landing.y - EPSILON, landing.z);
        for (var side : SIDES) {
            var neighbor = floor.relative(side);
            var state = finished.get(neighbor);
            if (state == null || !state.isCollisionShapeFullBlock(level, neighbor)) return false;
        }
        return true;
    }

    /** Walk the actual faces of the proposed shapes until the entire body clears the build. */
    private Vec3 exit(Entity entity, Direction direction, int limit) {
        var start = entity.getBoundingBox();
        var context = CollisionContext.of(entity);
        double distance = 0;
        for (int step = 0; step < 64 && distance <= limit + EPSILON; step++) {
            var delta = new Vec3(direction.getStepX() * distance, direction.getStepY() * distance, direction.getStepZ() * distance);
            var body = start.move(delta);
            double advance = 0;
            for (var pos : cells(body)) {
                var state = finished.get(pos);
                if (state == null || state.isAir()) continue;
                var shapes = dangerous(entity, state) ? List.of(new AABB(pos))
                        : state.getCollisionShape(level, pos, context).move(pos.getX(), pos.getY(), pos.getZ()).toAabbs();
                for (var shape : shapes) {
                    if (!shape.intersects(body)) continue;
                    advance = Math.max(advance, switch (direction) {
                        case UP -> shape.maxY - body.minY;
                        case NORTH -> body.maxZ - shape.minZ;
                        case SOUTH -> shape.maxZ - body.minZ;
                        case WEST -> body.maxX - shape.minX;
                        case EAST -> shape.maxX - body.minX;
                        default -> throw new AssertionError(direction);
                    });
                }
            }
            if (advance == 0) return distance > 0 && safe(entity, start, body) ? delta : null;
            distance += advance + (direction == Direction.UP ? 0 : EPSILON);
        }
        return null;
    }

    // One extra row below the feet catches the top half of a fence or wall.
    private static Iterable<BlockPos> cells(AABB box) {
        return BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - 1, box.minZ),
                BlockPos.containing(box.maxX - EPSILON, box.maxY - EPSILON, box.maxZ - EPSILON));
    }

    private boolean safe(Entity entity, AABB start, AABB destination) {
        // Motion is axis aligned, so this is the exact swept volume. The old world still exists
        // when we move. Check it even where the edit will subsequently remove an obstacle.
        var sweep = start.minmax(destination);
        var border = level.getWorldBorder();
        if (!border.isWithinBounds(sweep.minX, sweep.minZ) || !border.isWithinBounds(sweep.maxX, sweep.maxZ)) return false;
        for (var pos : cells(sweep)) {
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) return false;
            var live = level.getBlockState(pos);
            var after = finished.getOrDefault(pos, live);
            // A shallow pool being filled under the animal is safe to leave. Never move
            // through another hazard, or land in the water held by a partial block.
            if (dangerous(entity, live) && !(PlacementCover.replaceable(live)
                    && finished.containsKey(pos) && start.intersects(new AABB(pos)))) return false;
            if (dangerous(entity, after)) return false;
        }
        if (level.getBlockCollisions(entity, sweep).iterator().hasNext()) return false;
        if (!level.getEntities(entity, sweep, other -> !loose(other)).isEmpty()) return false;
        for (var move : moves)
            if (!loose(move.entity) && move.destination.intersects(sweep)) return false;
        // A roof above an empty room cannot act as a stack of raised ground.
        for (double feet = destination.minY; feet > start.minY + 1 + EPSILON; feet--)
            if (!supported(sweep, feet - 1)) return false;
        return supported(sweep, destination.minY);
    }

    /** Require continuous footing across a sideways nudge, including the entire landing footprint. */
    private boolean supported(AABB sweep, double feet) {
        var min = BlockPos.containing(sweep.minX, feet - EPSILON, sweep.minZ);
        var max = BlockPos.containing(sweep.maxX - EPSILON, feet - EPSILON, sweep.maxZ - EPSILON);
        for (var pos : BlockPos.betweenClosed(min, max)) {
            var floor = finished.getOrDefault(pos, level.getBlockState(pos));
            if (barrier(floor)) return false;
            boolean supported = false;
            for (var shape : floor.getCollisionShape(level, pos).toAabbs()) {
                var box = shape.move(pos);
                if (Math.abs(box.maxY - feet) <= EPSILON
                        && box.minX <= Math.max(pos.getX(), sweep.minX) && box.maxX >= Math.min(pos.getX() + 1, sweep.maxX)
                        && box.minZ <= Math.max(pos.getZ(), sweep.minZ) && box.maxZ >= Math.min(pos.getZ() + 1, sweep.maxZ)) {
                    supported = true;
                    break;
                }
            }
            if (!supported) return false;
        }
        return true;
    }

    void apply() {
        for (var move : moves) {
            if (move.entity.level() != level || !movable(move.entity) || !move.entity.position().equals(move.from))
                throw new IllegalStateException("Occupants changed. Preview again");
            attempted++;
            // Keep the same entity, pose, owner, equipment and item components.
            move.entity.setPos(move.to);
            if (!move.entity.position().equals(move.to)) throw new IllegalStateException("Could not clear the build");
        }
    }

    void rollback() {
        IllegalStateException failure = null;
        while (attempted > 0) {
            var move = moves.get(--attempted);
            try {
                move.entity.setPos(move.from);
                if (!move.entity.position().equals(move.from)) throw new IllegalStateException("Position rejected");
            } catch (RuntimeException | Error error) {
                if (failure == null) failure = new IllegalStateException("Could not restore displaced entities");
                failure.addSuppressed(error);
            }
        }
        if (failure != null) throw failure;
    }
}
