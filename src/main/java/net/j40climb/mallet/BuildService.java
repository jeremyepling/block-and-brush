package net.j40climb.mallet;

import java.util.*;
import java.nio.charset.StandardCharsets;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import static net.j40climb.mallet.edit.Plan.*;

public final class BuildService {
    private static final Map<ServerLevel,Engine> WORLDS = new WeakHashMap<>();
    private static final Map<String,Block> MATERIALS = new HashMap<>();

    private static Engine engine(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, l -> {
            String dimension = l.dimension().identifier().toString();
            var path = l.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve(ToolItem.MOD_ID)
                    .resolve(UUID.nameUUIDFromBytes(dimension.getBytes(StandardCharsets.UTF_8))+".json");
            return new Engine(new FileStore(path));
        });
    }

    // Explicit vanilla allowlist. No tile data, drops, arbitrary block state conversion or gravity.
    private static String material(Block block) {
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        if (!id.matches("minecraft:(air|[a-z_]+_(wool|planks|concrete|terracotta)|terracotta|dirt|cobblestone|bricks|stone_bricks|mud_bricks|moss_block|polished_andesite|polished_diorite|polished_granite|cobbled_deepslate|deepslate_bricks|deepslate_tiles)"))
                throw new IllegalStateException("Unsupported material " + id);
        if (block != Blocks.AIR && (!block.defaultBlockState().getProperties().isEmpty()
                || block.defaultBlockState().hasBlockEntity()
                || !(block.asItem() instanceof net.minecraft.world.item.BlockItem item) || item.getBlock() != block
                || !BuiltInRegistries.ITEM.getKey(item).toString().equals(id)))
            throw new IllegalStateException("This block cannot be exchanged safely: " + id);
        MATERIALS.put(id,block);
        return id;
    }

    private record World(ServerLevel level, ServerPlayer player) implements Engine.World {
        static BlockPos pos(Point p) { return new BlockPos(p.x(),p.y(),p.z()); }
        static Block resolve(String id) {
            if (id.equals(AIR)) return Blocks.AIR;
            if (!MATERIALS.containsKey(id)) {
                for (Block b : BuiltInRegistries.BLOCK)
                    if (BuiltInRegistries.BLOCK.getKey(b).toString().equals(id)) material(b);
            }
            if (!MATERIALS.containsKey(id)) throw new IllegalStateException("Missing block " + id);
            return MATERIALS.get(id);
        }
        public String block(Point point) {
            BlockPos p = pos(point);
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)) throw new IllegalStateException("Outside loaded world");
            var state = level.getBlockState(p);
            if (state != state.getBlock().defaultBlockState() || state.hasBlockEntity())
                throw new IllegalStateException("Unsupported block state at " + p);
            return material(state.getBlock());
        }
        public void validate(Change change) {
            var p = pos(change.point());
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)
                    || !level.getWorldBorder().isWithinBounds(p) || !level.mayInteract(player,p)
                    || player.blockActionRestricted(level, p, player.gameMode.getGameModeForPlayer())
                    || p.distSqr(player.blockPosition()) > 32*32)
                throw new IllegalStateException("Protected or distant block " + p);
            resolve(change.after().block());
            if (change.before().equals(EMPTY) && !level.getEntities(player,new AABB(p)).isEmpty())
                throw new IllegalStateException("Occupied at " + p);
            if (change.before().equals(EMPTY) && player.getBoundingBox().intersects(new AABB(p)))
                throw new IllegalStateException("Step out of the build");
            if (change.after().equals(EMPTY)) {
                for (Direction d : Direction.values()) {
                    var neighbor = p.relative(d);
                    if (!level.hasChunkAt(neighbor)) throw new IllegalStateException("Unloaded neighbor");
                    var state = level.getBlockState(neighbor);
                    if (!state.isAir() && (!state.isSolidRender() || state.getBlock() instanceof FallingBlock))
                        throw new IllegalStateException("Remove adjacent attachments or unstable blocks first");
                }
            }
        }
        public void set(Point point, String id) {
            if (!level.setBlock(pos(point),resolve(id).defaultBlockState(),Block.UPDATE_ALL))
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
                return "OK";
            }
            Tool tool = held.tool;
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
                plan = tool == Tool.BRUSH
                        ? Planner.paint(action,p,engine.members(world,p),id,level.getGameTime(),q -> engine.read(world,q))
                        : Planner.build(action,p,dx,dz,id,held.tier,q -> engine.read(world,q));
            }
            held.tier.check(plan.changes().size());
            engine.apply(owner,player.isCreative(),world,stock,plan);
            return "OK";
        } catch (IllegalStateException error) {
            return error.getMessage();
        }
    }
}
