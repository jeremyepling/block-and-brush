package net.j40climb.mallet;

import java.util.*;
import java.nio.charset.StandardCharsets;
import net.j40climb.mallet.edit.*;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.storage.LevelResource;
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
        return WorkshopStates.material(block);
    }

    static final class World implements Engine.World, PreviewService.World {
        private final ServerLevel level;
        private final ServerPlayer player;
        World(ServerLevel level, ServerPlayer player) {
            this.level = level;
            this.player = player;
        }

        ServerLevel level() { return level; }
        ServerPlayer player() { return player; }
        static BlockPos pos(Point p) { return new BlockPos(p.x(),p.y(),p.z()); }
        static List<BlockPos> positions(Collection<Point> points) {
            if (points.isEmpty()) return List.of();
            var result = new BlockPos[points.size()];
            int i = 0;
            for (Point point : points) result[i++] = pos(point);
            return List.of(result);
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
            return PlacementCover.open(level.getBlockState(p)) ? Extrusion.Space.AIR : Extrusion.Space.SOLID;
        }
        boolean blocksPlacement(Point point) {
            return !PlacementCover.open(level.getBlockState(loaded(point)));
        }
        Cell destination(Point point) {
            return blocksPlacement(point) ? engine(level).read(this,point) : EMPTY;
        }
        boolean occupied(Point point) {
            return !level.getBlockState(loaded(point)).isAir();
        }
        public String block(Point point) {
            return checkedMaterial(level.getBlockState(loaded(point)));
        }
        String checkedMaterial(BlockState state) {
            return WorkshopStates.encode(state);
        }
        public boolean matchesMember(Point point, String expected) {
            var state = level.getBlockState(loaded(point));
            if (expected.startsWith(PLANT)) return expected.equals(WorkshopStates.plantSnapshot(state));
            if (WorkshopStates.wetName(state) != null) return expected.equals(WorkshopStates.wetName(state));
            return WorkshopStates.supported(state) && WorkshopStates.encode(state).equals(expected);
        }
        public void validate(Plan plan) {
            PreviewService.validateCommit(this,plan,false);
        }

        @Override public void validateReplay(Plan plan) {
            PreviewService.validateCommit(this,plan,true);
        }

        private Set<BlockPos> changedCover = Set.of();

        @Override public Plan resolveConstruction(Plan plan, Set<Point> skipped) {
            // Always restart from the remaining intended blocks. A rejected destination must
            // not leave behind a cleared plant mate, a new fence link or a reserved landing.
            while (true) {
                var projected = resolveConnections(PlacementCover.capture(this,plan));
                var occupied = PlacementDisplacement.obstructions(level,player,projected);
                if (occupied.isEmpty()) return projected;
                var remaining = new ArrayList<Change>();
                boolean places = false;
                for (var change : plan.changes()) {
                    if (occupied.contains(change.point()) && !change.after().equals(EMPTY)) {
                        validateAccess(pos(change.point()));
                        skipped.add(change.point());
                        continue;
                    }
                    remaining.add(change);
                    if (!change.after().equals(EMPTY) && !change.after().block().equals(change.before().block()))
                        places = true;
                }
                // Effects on neighbors cannot be dropped independently of their source.
                // Leave an unresolved conflict for strict validation instead of retrying forever.
                if (remaining.size() == plan.changes().size()) return projected;
                if (!places) return null;
                plan = new Plan(plan.operation(),remaining);
            }
        }

        public Plan resolveConnections(Plan plan) {
            var resolved = BlockConnections.resolve(this,plan.changes());
            var cleared = new HashSet<BlockPos>();
            for (var change : resolved)
                if (change.before().block().startsWith(PLANT) || change.after().block().startsWith(PLANT))
                    cleared.add(pos(change.point()));
            changedCover = cleared;
            if (resolved.equals(plan.changes())) return plan;
            // Joining a painted face to its neighbors can restore its original state.
            // Move deliberately retains identical cells as replay guards.
            if (!plan.operation().equals("move"))
                resolved = resolved.stream().filter(c -> !c.before().equals(c.after())).toList();
            return new Plan(plan.operation(), resolved);
        }

        public void validateReach(Plan plan) {
            // Fresh Mallet and Chisel anchors are checked by ray when acquired.
            // The resulting geometry can extend across loaded chunks.
            if (Tool.CHISEL.modes.contains(plan.operation()) || Tool.MALLET.modes.contains(plan.operation()) || plan.operation().equals("wall")
                    || plan.operation().equals("edit") || plan.operation().equals("floor") || plan.operation().equals("fill")
                    || plan.operation().equals("paste") || plan.operation().equals("single")) return;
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

        static boolean sameGeometry(ServerLevel level, BlockPos p, BlockState before, BlockState after) {
            return !before.isAir() && !after.isAir()
                    && WorkshopStates.kind(before.getBlock()) == WorkshopStates.kind(after.getBlock())
                    && (before.getBlock() instanceof FenceBlock) == (after.getBlock() instanceof FenceBlock)
                    && (before.getBlock() instanceof IronBarsBlock) == (after.getBlock() instanceof IronBarsBlock)
                    && (before.getBlock().getClass() == after.getBlock().getClass()
                            || before.isCollisionShapeFullBlock(level,p) && after.isCollisionShapeFullBlock(level,p))
                    && after.getBlock().withPropertiesOf(before) == after;
        }

        @Override public void validateEntities(Plan plan) {
            PlacementDisplacement.plan(level,player,plan);
        }

        private void validateAccess(BlockPos p) {
            if (!level.isInWorldBounds(p) || !level.hasChunkAt(p)
                    || !level.getWorldBorder().isWithinBounds(p) || !level.mayInteract(player,p)
                    || player.blockActionRestricted(level, p, player.gameMode.getGameModeForPlayer()))
                throw new IllegalStateException("Protected or distant block " + p);
        }

        public void validateCell(Change change) {
            var p = pos(change.point());
            validateAccess(p);
            var before = WorkshopStates.decode(change.before().block());
            var after = WorkshopStates.decode(change.after().block());
            if (before.hasBlockEntity() && before != after)
                BlockContents.validate(level, p, player);
            if (after.hasProperty(TrapDoorBlock.POWERED)
                    && after.getValue(TrapDoorBlock.POWERED) != level.hasNeighborSignal(p))
                throw new IllegalStateException("Redstone power differs at " + p);
            // Mushroom connections only hide shared faces. They never alter support.
            if (before.getBlock() == after.getBlock() && before.getBlock() instanceof HugeMushroomBlock) return;
            if (sameGeometry(level,p,before,after)) {
                // Equal collision shapes can have different planting rules. Changing the soil could
                // uproot an adjacent plant and create a drop outside the transaction.
                if (before.getBlock() != after.getBlock()) {
                    var above = p.above();
                    if (!level.hasChunkAt(above)) throw new IllegalStateException("Unloaded neighbor");
                    var supported = level.getBlockState(above);
                    // Scaffolding stays supported when the sill keeps its sturdy top face.
                    if (supported.is(Blocks.SCAFFOLDING) && before.isFaceSturdy(level, p, Direction.UP)
                            && after.isFaceSturdy(level, p, Direction.UP)) return;
                    if (!supported.isAir() && !supported.isCollisionShapeFullBlock(level,above)
                            && !(WorkshopStates.supported(supported) && WorkshopStates.buildingMaterial(supported)))
                        throw new IllegalStateException("Remove the supported plant or attachment above " + p);
                }
                return;
            }
            if (!after.isAir() && player.getBoundingBox().intersects(PlacementDisplacement.bounds(p,after)))
                throw new IllegalStateException("Step out of the build");
            if (!stable(level, p, before, after, change.after().block().startsWith(PLANT)))
                throw new IllegalStateException("Check attachments, backing and nearby shapes at " + p);
        }

        // Only allow changes whose neighbors will keep their recorded states during sequential writes.
        private boolean stable(ServerLevel level, BlockPos p, BlockState before, BlockState after, boolean restorePlant) {
            for (Direction d : Direction.values()) {
                var neighbor = p.relative(d);
                if (!level.hasChunkAt(neighbor)) return false;
                var state = level.getBlockState(neighbor);
                if (BlockConnections.connector(state) || state.is(Blocks.WATER) || changedCover.contains(neighbor)) continue;
                if (!compatible(before, after, state, d)) return false;
                if (state.isAir() || WorkshopStates.kind(state.getBlock()) != 0) continue;
                // A nearby tuft depends on its soil, not the column beside it. Both halves
                // of a tall plant are guarded together and written without shape updates.
                if (d.getAxis().isHorizontal() && (state.getBlock() instanceof CropBlock
                        || state.getBlock() instanceof SaplingBlock)) continue;
                // Clearing a destination is different from removing a neighboring support.
                // Prevent an unjournaled break when a Move or Break takes away the backing.
                if (state.is(Blocks.HANGING_ROOTS) && d == Direction.DOWN) return false;
                if (state.is(Blocks.VINE) && (d == Direction.DOWN
                        || d.getAxis().isHorizontal() && state.getValue(VineBlock.getPropertyForFace(d.getOpposite()))))
                    return false;
                if (PlacementCover.replaceable(state) && d != Direction.UP) continue;
                // A falling block depends only on the block directly below it. Glass
                // has no support requirement. Keep unknown attachments conservative.
                if (state.is(Blocks.DIRT_PATH)) {
                    if (d == Direction.DOWN && !after.isAir()) return false;
                    continue;
                }
                // Projected operations already checked the final column, including whole stacks.
                if (state.getBlock() instanceof FallingBlock) continue;
                if (WorkshopStates.supported(state) && !BlockConnections.connector(state)) {
                    if (!WorkshopStates.buildingMaterial(state) && WorkshopStates.supportDirection(state) == d.getOpposite())
                        return false;
                } else if (!state.isSolidRender() && !state.is(Blocks.GLASS)
                        && !(state.getBlock() instanceof StainedGlassBlock) && !state.is(Blocks.TINTED_GLASS)) return false;
            }
            return (PlacementCover.replaceable(before) || Block.updateFromNeighbourShapes(before, level, p) == before)
                    && (restorePlant || BlockConnections.connector(after)
                        || Block.updateFromNeighbourShapes(after, level, p) == after);
        }

        static boolean compatible(BlockState before, BlockState after, BlockState neighbor, Direction direction) {
            if (WorkshopStates.kind(neighbor.getBlock()) == 0) return true;
            if (!neighbor.getFluidState().isEmpty() && WorkshopStates.wetName(neighbor) == null) return false;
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
        @Override public Engine.SideEffects stage(Plan plan) {
            var contents = BlockContents.stage(level, player, plan);
            // Preview never reserves an animal. Recheck the full destination after payment,
            // then move inside the engine's rollback boundary, before the first block write.
            var movement = PlacementDisplacement.plan(level,player,plan);
            return new Engine.SideEffects() {
                @Override public void beforeWrite() { movement.apply(); }
                @Override public void beforeSave() { contents.beforeSave(); }
                @Override public void rollback() {
                    try { contents.rollback(); }
                    finally { movement.rollback(); }
                }
            };
        }

        @Override public void committed(Plan plan) {
            // Notify circuits only after the journal and payment can no longer roll back.
            for (var change : plan.changes()) {
                var before = WorkshopStates.decode(change.before().block());
                var after = WorkshopStates.decode(change.after().block());
                // Restoring fire skips onPlace to avoid creating a portal outside the plan.
                // Resume normal fire ticks only after a successful transaction.
                if (after.is(Blocks.FIRE) && before != after)
                    level.scheduleTick(pos(change.point()), Blocks.FIRE, 30);
                if (before == after || !(WorkshopStates.shell(before) || WorkshopStates.shell(after))) continue;
                var p = pos(change.point());
                if (before.isSignalSource() || after.isSignalSource()) {
                    //? if >=26.1 {
                    level.updateNeighborsAt(p, before.getBlock(), null);
                    //?} else {
                    /*level.updateNeighborsAt(p, before.getBlock());
                    *///?}
                }
                if (before.hasAnalogOutputSignal() || after.hasAnalogOutputSignal())
                    level.updateNeighbourForOutputSignal(p, after.getBlock());
            }
        }

        private boolean reactiveNeighbor(BlockPos pos) {
            for (var direction : Direction.values()) {
                var neighbor = level.getBlockState(pos.relative(direction));
                if (neighbor.is(Blocks.TNT) || neighbor.is(Blocks.SPONGE) || neighbor.is(Blocks.DISPENSER)
                        || neighbor.is(Blocks.DROPPER) || neighbor.is(Blocks.CRAFTER)) return true;
            }
            return false;
        }

        public void set(Point point, String id) {
            var p = pos(point);
            var state = WorkshopStates.decode(id);
            var live = level.getBlockState(p);
            if (WorkshopStates.shell(state) && state.getBlock() == live.getBlock())
                state = WorkshopStates.orientShell(live, state);
            // Power belongs to the destination, including when history restores a lamp.
            if (state.is(Blocks.REDSTONE_LAMP))
                state = state.setValue(RedstoneLampBlock.LIT, level.hasNeighborSignal(p));
            int flags = Block.UPDATE_ALL;
            // A tool edit must not fire a dispenser, absorb water, assemble a golem or
            // prime TNT as a side effect of a speculative write. Stage inventory separately.
            if (state.getBlock() instanceof BaseFireBlock || WorkshopStates.shell(state)
                    || WorkshopStates.shell(live) || reactiveNeighbor(p)) {
                flags = BlockContents.writeFlags();
            }
            // The journal writes connected shapes itself, including neighboring wall heights.
            if (BlockConnections.touchesConnector(level,p,state) || PlacementCover.replaceable(state)
                    || PlacementCover.replaceable(live)) flags |= Block.UPDATE_KNOWN_SHAPE;
            if (!BlockContents.write(level, p, live, state, flags))
                throw new IllegalStateException("Rejected at " + point);
        }
    }

    static boolean canBuild(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.getAbilities().mayBuild;
    }

    static String replay(ServerPlayer player, boolean redo) {
        try {
            ServerLevel level = player.level();
            if (!canBuild(player))
                throw new IllegalStateException("Building unavailable");
            ToolItem.held(player);
            engine(level).replay(player.getUUID(),ToolItem.creativeBuilding(player),new World(level,player),
                    PlayerMaterials.resolve(player),redo);
        } catch (IllegalStateException error) {
            return error.getMessage();
        }
        // Only a successful replay invalidates the displayed edit and its selection.
        MalletService.reset(player);
        BrushService.clear(player);
        ChiselService.reset(player);
        return "OK";
    }
}
