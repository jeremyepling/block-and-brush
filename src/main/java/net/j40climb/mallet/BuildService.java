package net.j40climb.mallet;

import java.util.*;
import java.nio.charset.StandardCharsets;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import static net.j40climb.mallet.edit.Plan.*;

public final class BuildService {
    private static final Map<ServerLevel,Engine> WORLDS = new WeakHashMap<>();

    static Engine engine(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, l -> {
            String dimension = l.dimension().identifier().toString();
            var path = l.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve(ToolItem.MOD_ID)
                    .resolve(UUID.nameUUIDFromBytes(dimension.getBytes(StandardCharsets.UTF_8))+".json");
            return new Engine(new FileStore(path));
        });
    }

    static String material(Block block) {
        if (WorkshopStates.kind(block) != 0) throw new IllegalStateException("Select a full block");
        return WorkshopStates.encode(block.defaultBlockState());
    }

    record World(ServerLevel level, ServerPlayer player) implements Engine.World {
        static BlockPos pos(Point p) { return new BlockPos(p.x(),p.y(),p.z()); }
        private void checkMaterial(String id) {
            if (!player.isCreative() && Pigments.creativeOnly(id))
                throw new IllegalStateException("Creative-only material " + id);
        }
        public String block(Point point) {
            BlockPos p = pos(point);
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)) throw new IllegalStateException("Outside loaded world");
            String id = WorkshopStates.encode(level.getBlockState(p));
            checkMaterial(id);
            return id;
        }
        public void validate(Plan plan) {
            // A floor or roof may run away from a reachable anchor. Check each piece
            // separately so adding one nearby surface cannot authorize a distant one.
            var near = new HashSet<Piece>();
            var distant = new HashMap<Piece,Point>();
            for (var change : plan.changes()) {
                var piece = change.before().piece() != null ? change.before().piece() : change.after().piece();
                if (ToolTarget.nearby(player,pos(change.point()))) {
                    if (piece != null) near.add(piece);
                } else if (piece == null) {
                    throw new IllegalStateException("Distant block " + pos(change.point()));
                } else {
                    distant.putIfAbsent(piece,change.point());
                }
            }
            distant.keySet().removeAll(near);
            for (var point : distant.values()) {
                // A sparse treatment may leave the reachable part unchanged.
                if (engine(level).members(this,point).stream().noneMatch(q -> ToolTarget.nearby(player,pos(q))))
                    throw new IllegalStateException("Distant piece at " + pos(point));
            }
            for (var change : plan.changes()) validateCell(change);
        }

        void validateCell(Change change) {
            checkMaterial(change.after().block());
            var p = pos(change.point());
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)
                    || !level.getWorldBorder().isWithinBounds(p) || !level.mayInteract(player,p)
                    || player.blockActionRestricted(level, p, player.gameMode.getGameModeForPlayer()))
                throw new IllegalStateException("Protected or distant block " + p);
            var before = WorkshopStates.decode(change.before().block());
            var after = WorkshopStates.decode(change.after().block());
            boolean sameGeometry = !before.isAir() && !after.isAir()
                    && WorkshopStates.kind(before.getBlock()) == WorkshopStates.kind(after.getBlock())
                    && after.getBlock().withPropertiesOf(before) == after;
            if (sameGeometry) {
                // Equal collision shapes can have different planting rules. Changing the soil could
                // uproot an adjacent plant and create a drop outside the transaction.
                if (before.getBlock() != after.getBlock() && (soil(before) || soil(after))) {
                    var above = p.above();
                    if (!level.hasChunkAt(above)) throw new IllegalStateException("Unloaded neighbor");
                    var supported = level.getBlockState(above);
                    if (!supported.isAir() && !supported.isCollisionShapeFullBlock(level,above)
                            && WorkshopStates.kind(supported.getBlock()) == 0)
                        throw new IllegalStateException("Remove the supported plant or attachment above " + p);
                }
                return;
            }
            if (!after.isAir()) {
                var bounds = new AABB(p);
                if (after.getBlock() instanceof WallBlock) bounds = bounds.expandTowards(0, .5, 0);
                if (!level.getEntities(player, bounds).isEmpty()) throw new IllegalStateException("Occupied at " + p);
                if (player.getBoundingBox().intersects(bounds)) throw new IllegalStateException("Step out of the build");
            }
            if (!stable(level, p, before, after))
                throw new IllegalStateException("Check attachments, backing and nearby shapes at " + p);
        }

        private static boolean soil(BlockState state) {
            return state.is(Blocks.DIRT) || state.is(Blocks.MOSS_BLOCK)
                    || state.is(Blocks.MUD) || state.is(Blocks.GRASS_BLOCK);
        }

        // Only allow changes whose neighbors will keep their recorded states during sequential writes.
        static boolean stable(ServerLevel level, BlockPos p, BlockState before, BlockState after) {
            for (Direction d : Direction.values()) {
                var neighbor = p.relative(d);
                if (!level.hasChunkAt(neighbor)) return false;
                var state = level.getBlockState(neighbor);
                if (!compatible(before, after, state, d)) return false;
                if (!state.isAir() && WorkshopStates.kind(state.getBlock()) == 0
                        && (state.getBlock() instanceof FallingBlock || !state.isSolidRender())
                        && !before.isAir()) return false;
            }
            return Block.updateFromNeighbourShapes(before, level, p) == before
                    && Block.updateFromNeighbourShapes(after, level, p) == after;
        }

        static boolean compatible(BlockState before, BlockState after, BlockState neighbor, Direction direction) {
            if (WorkshopStates.kind(neighbor.getBlock()) == 0) return true;
            if (!neighbor.getFluidState().isEmpty()) return false;
            if (neighbor.getBlock() instanceof WallBlock) {
                if (direction.getAxis() == Direction.Axis.Y) return direction == Direction.UP;
                // Horizontal wall connections are unchanged by replacing a cube with another wall.
                return connects(before) && connects(after);
            }
            if (neighbor.getBlock() instanceof StairBlock && direction.getAxis() != Direction.Axis.Y) {
                var stair = before.getBlock() instanceof StairBlock ? before : after;
                if (stair.getBlock() instanceof StairBlock)
                    return stair.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT
                            && neighbor.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT
                            && stair.getValue(StairBlock.FACING).getAxis() == neighbor.getValue(StairBlock.FACING).getAxis();
            }
            return true;
        }

        private static boolean connects(BlockState state) {
            return !state.isAir() && (WorkshopStates.kind(state.getBlock()) == 0 || state.getBlock() instanceof WallBlock);
        }
        public void set(Point point, String id) {
            if (!level.setBlock(pos(point),WorkshopStates.decode(id),Block.UPDATE_ALL))
                throw new IllegalStateException("Rejected at " + point);
        }
    }

    public static String perform(ServerPlayer player, String action, BlockPos origin, Direction facing) {
        try {
            ServerLevel level = player.level();
            if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild)
                throw new IllegalStateException("Building unavailable");
            var held = ToolItem.held(player);
            var world = new World(level,player);
            var engine = engine(level);
            var stock = PlayerMaterials.of(player);
            var owner = player.getUUID();
            if (action.equals("undo") || action.equals("redo")) {
                engine.replay(owner,player.isCreative(),world,stock,action.equals("redo"));
                MalletService.reset(player);
                return "OK";
            }
            Tool tool = held.tool;
            if (tool == Tool.BRUSH) throw new IllegalStateException("Confirm the Paintbrush preview first");
            tool.select(action,action);
            Point p = new Point(origin.getX(),origin.getY(),origin.getZ());
            int dx = facing.getStepX(), dz = facing.getStepZ();
            Plan plan;
            if (action.equals("break") || action.equals("opening")) {
                plan = Planner.cut(p,dx,dz,action.equals("opening"),q -> engine.read(world,q));
            } else {
                if (!(player.getOffhandItem().getItem() instanceof net.minecraft.world.item.BlockItem item))
                    throw new IllegalStateException("Hold a building block in your offhand");
                String id = material(item.getBlock());
                if (tool == Tool.SHEARS && !id.equals("minecraft:moss_block"))
                    throw new IllegalStateException("Hold moss blocks in your offhand");
                plan = Planner.build(action,p,dx,dz,id,held.tier,q -> engine.read(world,q));
            }
            held.tier.check(plan.changes().size());
            engine.apply(owner,player.isCreative(),world,stock,plan);
            return "OK";
        } catch (IllegalStateException error) {
            return error.getMessage();
        }
    }
}
