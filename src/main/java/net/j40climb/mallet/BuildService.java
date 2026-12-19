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
    private static final Map<ServerLevel,JournalAccess> WORLDS = new WeakHashMap<>();

    static Engine engine(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, l -> new JournalAccess(journal(l))).open(level.getGameTime());
    }

    static FileStore journal(ServerLevel level) {
        String dimension = level.dimension().identifier().toString();
        var path = level.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve(ToolItem.MOD_ID)
                .resolve(UUID.nameUUIDFromBytes(dimension.getBytes(StandardCharsets.UTF_8))+".json");
        return new FileStore(path);
    }

    /** GameTests reopen the committed journal between edits on the server thread. */
    static void unloadForTest(ServerLevel level) {
        WORLDS.remove(level);
    }

    static String material(Block block) {
        if (WorkshopStates.kind(block) != 0) throw new IllegalStateException("Select a full block");
        String id = WorkshopStates.encode(block.defaultBlockState());
        if (ChiselMaterials.exclusive(id) || Pigments.brushOnly(id)) throw new IllegalStateException("Use the Sculptor's Chisel");
        return id;
    }

    static final class World implements Engine.World {
        private final ServerLevel level;
        private final ServerPlayer player;
        private enum Purpose { BUILD, SCULPT, PAINT, EDIT, REPLAY }
        private final Purpose purpose;
        private boolean projected;

        private World(ServerLevel level, ServerPlayer player, Purpose purpose) {
            this.level = level;
            this.player = player;
            this.purpose = purpose;
        }

        static World brush(ServerLevel level, ServerPlayer player) {
            return new World(level,player,Purpose.PAINT);
        }

        static World chisel(ServerLevel level, ServerPlayer player) {
            return new World(level,player,Purpose.SCULPT);
        }

        static World edit(ServerLevel level, ServerPlayer player) {
            return new World(level,player,Purpose.EDIT);
        }
        ServerLevel level() { return level; }
        ServerPlayer player() { return player; }
        World(ServerLevel level, ServerPlayer player) { this(level, player, Purpose.BUILD); }
        static BlockPos pos(Point p) { return new BlockPos(p.x(),p.y(),p.z()); }
        static List<BlockPos> positions(Collection<Point> points) {
            if (points.isEmpty()) return List.of();
            var result = new BlockPos[points.size()];
            int i = 0;
            for (Point point : points) result[i++] = pos(point);
            return List.of(result);
        }
        private void checkMaterial(String id) {
            if (id.equals(AIR)) return;
            // Stored pieces and history may include a legal Brush exchange such as bamboo.
            // New construction must still satisfy the Mallet's narrower material rules.
            if (purpose == Purpose.PAINT || purpose == Purpose.EDIT || purpose == Purpose.REPLAY) {
                if (Pigments.paintable(Plan.item(id),player.isCreative())) return;
                if (purpose == Purpose.PAINT)
                    throw new IllegalStateException("Unsupported paint material " + Plan.item(id));
            }
            boolean sculpting = purpose == Purpose.SCULPT || purpose == Purpose.REPLAY;
            if (sculpting && ChiselMaterials.wood(id)) return;
            if (!sculpting && (ChiselMaterials.exclusive(id) || Pigments.brushOnly(id)))
                throw new IllegalStateException("Use the Sculptor's Chisel");
            if (!player.isCreative() && Pigments.creativeOnly(id))
                throw new IllegalStateException("Creative-only material " + id);
        }
        private BlockPos loaded(Point point) {
            BlockPos p = pos(point);
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)) throw new IllegalStateException("Outside loaded world");
            return p;
        }
        Extrusion.Space space(Point point) {
            return fillSpace(point,null);
        }
        Extrusion.Space fillSpace(Point point, Direction direction) {
            var p = pos(point);
            if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p) || !level.hasChunkAt(p))
                return Extrusion.Space.OUTSIDE;
            // Once above the highest non-air block there is no need to walk to build height.
            if (direction == Direction.UP && p.getY() >= level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,p.getX(),p.getZ()))
                return Extrusion.Space.OUTSIDE;
            return level.getBlockState(p).isAir() ? Extrusion.Space.AIR : Extrusion.Space.SOLID;
        }
        boolean occupied(Point point) {
            return !level.getBlockState(loaded(point)).isAir();
        }
        public String block(Point point) {
            return checkedMaterial(level.getBlockState(loaded(point)));
        }
        String checkedMaterial(BlockState state) {
            String id = WorkshopStates.encode(state);
            checkMaterial(id);
            return id;
        }
        public boolean matchesMember(Point point, String expected) {
            // A glass skylight or other foreign block is a gap. Unloaded chunks still abort the scan.
            if (level.getBlockState(loaded(point)) != WorkshopStates.decode(expected)) return false;
            checkMaterial(expected);
            return true;
        }
        public void validate(Plan plan) {
            validateReach(plan);
            projected = ChiselConnections.applies(plan.operation()) || changesFenceFamily(plan);
            if (projected) validateConnections(plan);
            for (var change : plan.changes()) validateCell(change, projected);
        }

        // A wooden fence and a nether brick fence have different connection rules.
        // Apply an entire family change atomically or intermediate links would disappear.
        static boolean changesFenceFamily(Plan plan) {
            return net.j40climb.mallet.brush.BrushSettings.MODES.contains(plan.operation())
                    && plan.changes().stream().anyMatch(c -> c.after().block().startsWith("minecraft:nether_brick_fence[")
                            != c.before().block().startsWith("minecraft:nether_brick_fence["));
        }

        void validateConnections(Plan plan) {
            if (!ChiselConnections.resolve(this,plan.changes()).equals(plan.changes()))
                throw new IllegalStateException("Choose materials that keep the existing connections");
        }

        void validateReach(Plan plan) {
            // Mallet anchors are ray-checked when acquired. The resulting geometry and its
            // undo may extend across loaded chunks. validateCell still checks every position.
            if (Tool.CHISEL.modes.contains(plan.operation()) || Tool.MALLET.modes.contains(plan.operation()) || plan.operation().equals("wall")
                    || plan.operation().equals("edit") || plan.operation().equals("floor") || plan.operation().equals("fill")
                    || plan.operation().equals("single")) return; // Preserve replay of retired modes.
            // Brush sources are acquired by a server ray per stroke. The connected surface may
            // extend beyond the cursor reach. Still validate every changed cell and its chunk.
            if (net.j40climb.mallet.brush.BrushSettings.MODES.contains(plan.operation())
                    && plan.changes().stream().anyMatch(change -> ToolTarget.nearby(player,pos(change.point())))) return;
            // Other tools must independently reach each selected piece.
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
            for (var entry : distant.entrySet()) {
                // A new far row is still air. Resolve the existing structure by identity.
                if (engine(level).members(this,entry.getKey()).stream().noneMatch(q -> ToolTarget.nearby(player,pos(q))))
                    throw new IllegalStateException("Distant piece at " + pos(entry.getValue()));
            }
        }

        void validateCell(Change change) { validateCell(change, false); }

        void validateCell(Change change, boolean resolveConnections) {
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
                if (ChiselConnections.connector(after)) bounds = bounds.expandTowards(0, .5, 0);
                if (!level.getEntities(player, bounds).isEmpty()) throw new IllegalStateException("Occupied at " + p);
                if (player.getBoundingBox().intersects(bounds)) throw new IllegalStateException("Step out of the build");
            }
            if (!stable(level, p, before, after, resolveConnections))
                throw new IllegalStateException("Check attachments, backing and nearby shapes at " + p);
        }

        private static boolean soil(BlockState state) {
            return state.is(Blocks.DIRT) || state.is(Blocks.MOSS_BLOCK)
                    || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.DIRT_PATH)
                    || state.is(Blocks.MUD) || state.is(Blocks.GRASS_BLOCK);
        }

        // Only allow changes whose neighbors will keep their recorded states during sequential writes.
        static boolean stable(ServerLevel level, BlockPos p, BlockState before, BlockState after) {
            return stable(level,p,before,after,false);
        }

        private static boolean stable(ServerLevel level, BlockPos p, BlockState before, BlockState after,
                                      boolean resolveConnections) {
            for (Direction d : Direction.values()) {
                var neighbor = p.relative(d);
                if (!level.hasChunkAt(neighbor)) return false;
                var state = level.getBlockState(neighbor);
                if (resolveConnections && ChiselConnections.connector(state) && state.getFluidState().isEmpty()) continue;
                if (!compatible(before, after, state, d)) return false;
                if (state.isAir() || WorkshopStates.kind(state.getBlock()) != 0) continue;
                // A falling block depends only on the block directly below it. Glass
                // has no support requirement. Keep unknown attachments conservative.
                if (state.is(Blocks.DIRT_PATH)) {
                    if (d == Direction.DOWN && !after.isAir()) return false;
                    continue;
                }
                if (state.getBlock() instanceof LeavesBlock && state.getValue(LeavesBlock.PERSISTENT)
                        && state.getFluidState().isEmpty()) continue;
                if (state.getBlock() instanceof FallingBlock) {
                    if (d == Direction.UP && FallingBlock.isFree(before) != FallingBlock.isFree(after)) return false;
                } else if (!state.isSolidRender() && !state.is(Blocks.GLASS)
                        && !(state.getBlock() instanceof StainedGlassBlock) && !state.is(Blocks.TINTED_GLASS)) return false;
            }
            return Block.updateFromNeighbourShapes(before, level, p) == before
                    && (resolveConnections && ChiselConnections.connector(after)
                        || Block.updateFromNeighbourShapes(after, level, p) == after);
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
            var p = pos(point);
            var state = WorkshopStates.decode(id);
            int flags = Block.UPDATE_ALL;
            // The journal writes connected shapes itself, including neighboring wall heights.
            if (projected && ChiselConnections.touchesConnector(level,p,state)) flags |= Block.UPDATE_KNOWN_SHAPE;
            if (!level.setBlock(p,state,flags))
                throw new IllegalStateException("Rejected at " + point);
        }
    }

    static String replay(ServerPlayer player, boolean redo) {
        try {
            ServerLevel level = player.level();
            if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild)
                throw new IllegalStateException("Building unavailable");
            ToolItem.held(player);
            engine(level).replay(player.getUUID(),player.isCreative(),new World(level,player,World.Purpose.REPLAY),
                    PlayerMaterials.resolve(player),redo);
            MalletService.reset(player);
            return "OK";
        } catch (IllegalStateException error) {
            return error.getMessage();
        }
    }
}
