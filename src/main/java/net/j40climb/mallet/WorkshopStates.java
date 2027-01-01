package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.GameMasterBlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Registry-backed, one-item catalog shared by construction, painting, sculpting and history. */
public final class WorkshopStates {
    private WorkshopStates() {}

    private static final Map<String, Block> BLOCKS = new TreeMap<>();
    private static final Map<BlockState, String> NAMES = new IdentityHashMap<>();
    private static final Map<BlockState, String> WET = new IdentityHashMap<>();
    private static final Map<BlockState, String> PLANTS = new IdentityHashMap<>();
    private static final Map<String, BlockState> STATES = new HashMap<>();
    private static final Map<String, Map<String, BlockState>> ROTATIONS = new HashMap<>();
    private static final List<String> MATERIALS;
    // Full vanilla building blocks whose state can change independently of their shell.
    // Unknown block entities and world-progression blocks require their own custody rules.
    private static final Set<Block> SHELLS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<String> ENTITIES = Set.of("barrel", "furnace", "blast_furnace", "smoker",
            "dispenser", "dropper", "crafter", "beehive", "bee_nest", "beacon", "jukebox", "chiseled_bookshelf",
            "sculk_catalyst", "creaking_heart", "potent_sulfur");

    private static boolean shell(Block block, BlockState state, String id) {
        if (!id.startsWith("minecraft:")) return false;
        if (state.hasBlockEntity()) return ENTITIES.contains(id.substring("minecraft:".length()));
        return block == Blocks.HONEY_BLOCK || block instanceof SpongeBlock || block instanceof WetSpongeBlock
                || block instanceof InfestedBlock || block instanceof CarvedPumpkinBlock || block instanceof TntBlock
                || block instanceof CoralBlock || block == Blocks.ICE || block == Blocks.BUDDING_AMETHYST
                || block == Blocks.REDSTONE_BLOCK || block == Blocks.REDSTONE_LAMP || block == Blocks.OBSERVER
                || block == Blocks.NOTE_BLOCK || block == Blocks.TARGET || block == Blocks.RESPAWN_ANCHOR
                || id.endsWith("_copper_bulb") || id.equals("minecraft:copper_bulb") || id.equals("minecraft:potent_sulfur");
    }

    static boolean shell(BlockState state) {
        return SHELLS.contains(state.getBlock());
    }


    static {
        register(Blocks.AIR.defaultBlockState(), Plan.AIR);
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            var base = block.defaultBlockState();
            // A reversible snapshot does not make cover a selectable building material.
            for (var state : block.getStateDefinition().getPossibleStates()) {
                if (!PlacementCover.replaceable(state)) continue;
                String snapshot = Plan.PLANT + exactState(id,state,false);
                PLANTS.put(state,snapshot);
                STATES.put(snapshot,state);
            }
            boolean shell = shell(block, base, id);
            // Item IDs and exact states must fit the same bounded packets as the preview.
            if (id.length() > 80 || (!shell && (base.hasBlockEntity() || base.isSignalSource())) || !base.getFluidState().isEmpty()
                    || base.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0
                    || block == Blocks.STRUCTURE_VOID || block instanceof GameMasterBlock
                    || !(block.asItem() instanceof BlockItem item) || item.getBlock() != block
                    || item instanceof GameMasterBlockItem
                    || !BuiltInRegistries.ITEM.getKey(item).toString().equals(id)) continue;
            // Leaf distance follows nearby logs even on player-placed leaves.
            if (block instanceof LeavesBlock) {
                // 1.21.1 returns a fresh collection wrapper with identity equality on each call.
                var leafProperties = Blocks.OAK_LEAVES.defaultBlockState().getProperties();
                if (base.getProperties().size() != leafProperties.size()
                        || !leafProperties.stream().allMatch(base::hasProperty)) continue;
                BlockState persistent = base.setValue(LeavesBlock.PERSISTENT, true);
                register(persistent, id);
                BLOCKS.put(id, block);
                for (BlockState state : block.getStateDefinition().getPossibleStates())
                    if (state.getValue(LeavesBlock.PERSISTENT) && state.getFluidState().isEmpty())
                        NAMES.put(state, id);
                continue;
            }
            if (shell) SHELLS.add(block);
            boolean shaped = shaped(block);
            var keys = base.getProperties();
            boolean rotatable = (shell || keys.size() == 1) && (keys.contains(BlockStateProperties.AXIS)
                    || keys.contains(BlockStateProperties.HORIZONTAL_AXIS)
                    || keys.contains(BlockStateProperties.FACING)
                    || keys.contains(BlockStateProperties.HORIZONTAL_FACING) || keys.contains(BlockStateProperties.ORIENTATION));
            if (!shell && !shaped && !ordinary(base)) continue;
            var rotations = new LinkedHashMap<String, BlockState>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (shell && state != shellState(state)) continue;
                if (state.hasBlockEntity() && !shell || !state.getFluidState().isEmpty()
                        || block instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                        || block instanceof CandleBlock && state.getValue(CandleBlock.CANDLES) != 1
                        || block instanceof SnowLayerBlock && state.getValue(SnowLayerBlock.LAYERS) != 1) continue;
                String exact = exactState(id,state,shell);
                if (exact.length() > 256) continue;
                // Preserve bare default IDs and the original fully qualified shaped states.
                register(state, !shaped && state == base ? id : exact);
                if (state == base) STATES.put(exact,state);
                BLOCKS.put(id, block);
                if (rotatable && (!Pigments.timber(id) || isLog(base)))
                    rotations.put(exact, state);
            }
            if (!rotations.isEmpty()) ROTATIONS.put(id, Collections.unmodifiableMap(rotations));
        }
        // Generated wet destinations must decode for previews and replay, but stay out of
        // the material catalog, rotation choices, and normal source/target reads.
        for (var dry : NAMES.keySet()) {
            if (!dry.hasProperty(BlockStateProperties.WATERLOGGED) || dry.hasBlockEntity()) continue;
            var canonical = STATES.get(NAMES.get(dry));
            var wet = canonical.setValue(BlockStateProperties.WATERLOGGED,true);
            String name = exactState(BuiltInRegistries.BLOCK.getKey(dry.getBlock()).toString(),wet,false);
            if (name.length() <= 256) {
                WET.put(dry.setValue(BlockStateProperties.WATERLOGGED,true),name);
                STATES.put(name,wet);
            }
        }
        // Manual choices and existing world cells are independent of the suggested palette.
        MATERIALS = BLOCKS.entrySet().stream().filter(entry -> buildingMaterial(entry.getValue().defaultBlockState()))
                .map(Map.Entry::getKey).toList();
    }

    private static boolean shaped(Block block) {
        return kind(block) != 0 || block instanceof FenceBlock || block instanceof IronBarsBlock
                || block instanceof TrapDoorBlock || block instanceof FenceGateBlock;
    }

    static boolean buildingMaterial(BlockState state) {
        Block block = state.getBlock();
        return shell(state) || shaped(block) || block instanceof LeavesBlock || block == Blocks.DIRT_PATH
                || block == Blocks.MUD || block == Blocks.SOUL_SAND
                || state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Direction from a small decoration to its backing. Rods and chains can float. */
    static Direction supportDirection(BlockState state) {
        var block = state.getBlock();
        if (block instanceof ChainBlock || block instanceof EndRodBlock) return null;
        if (block instanceof HangingRootsBlock || block == Blocks.SPORE_BLOSSOM
                || state.hasProperty(BlockStateProperties.HANGING) && state.getValue(BlockStateProperties.HANGING))
            return Direction.UP;
        if (block instanceof LadderBlock) return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        if (block instanceof AmethystClusterBlock) return state.getValue(BlockStateProperties.FACING).getOpposite();
        return Direction.DOWN;
    }

    private static boolean ordinary(BlockState state) {
        Block block = state.getBlock();
        // These blocks consume neighbors, spawn entities, store a disguised block or turn into fluid.
        if (block instanceof SpongeBlock || block instanceof WetSpongeBlock || block instanceof InfestedBlock
                || block instanceof CarvedPumpkinBlock || block instanceof TntBlock || block instanceof CoralBlock
                || block == Blocks.ICE || block == Blocks.BUDDING_AMETHYST) return false;
        // A partial collision box need not contain extra items or data. Include decorations
        // and their orientations, checking support at the destination before committing.
        return block instanceof HugeMushroomBlock || block instanceof RedStoneOreBlock || block instanceof CandleBlock || block instanceof SnowLayerBlock
                || block == Blocks.GRASS_BLOCK || block == Blocks.PODZOL || block == Blocks.MYCELIUM
                || state.getProperties().stream().allMatch(key -> key == BlockStateProperties.WATERLOGGED
                        || key == BlockStateProperties.HANGING || key == BlockStateProperties.FACING
                        || key == BlockStateProperties.HORIZONTAL_FACING || key == BlockStateProperties.AXIS
                        || key == BlockStateProperties.HORIZONTAL_AXIS);
    }

    public static List<String> materials() { return MATERIALS; }

    public static boolean supported(BlockState state) { return state.isAir() || NAMES.containsKey(shell(state) ? shellState(state) : state); }

    static String material(Block block) {
        var base = block.defaultBlockState();
        if (block instanceof LeavesBlock) base = base.setValue(LeavesBlock.PERSISTENT, true);
        return encode(base);
    }

    private static void register(BlockState state, String name) {
        STATES.put(name, state);
        NAMES.put(state, name);
    }

    static String wetName(BlockState state) { return WET.get(state); }

    static String waterlog(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? wetName(state.setValue(BlockStateProperties.WATERLOGGED,true)) : null;
    }

    static String plantSnapshot(BlockState state) { return PLANTS.get(state); }

    private static String exactState(String id, BlockState state, boolean shell) {
        var properties = new StringJoiner(",", "[", "]").setEmptyValue("");
        state.getProperties().stream().filter(key -> !shell || orientation(key))
                .sorted(Comparator.comparing(Property::getName))
                .forEach(key -> properties.add(property(state, key)));
        return id + properties;
    }

    private static <T extends Comparable<T>> String property(BlockState state, Property<T> key) {
        return key.getName() + "=" + key.getName(state.getValue(key));
    }

    static int kind(Block block) {
        if (block instanceof StairBlock) return 1;
        if (block instanceof WallBlock) return 2;
        if (block instanceof SlabBlock) return 4;
        return 0;
    }

    static Block block(String id) { return BLOCKS.get(id); }

    /** Only registry-backed orientations of an eligible cube can be chosen explicitly. */
    public static Map<String, BlockState> rotations(String item) {
        return ROTATIONS.getOrDefault(item, Map.of());
    }

    public static boolean validSwatch(String choice) {
        return choice.indexOf('[') < 0 ? BLOCKS.containsKey(choice) : rotations(Plan.item(choice)).containsKey(choice);
    }

    /** A saved treatment can outlive the mod that supplied one of its blocks. */
    public static String unavailable(BrushPreset preset) {
        var controls = preset.controls();
        if (controls != null) {
            if (!validSwatch(controls.start())) return controls.start();
            String face = controls.pick().face();
            if (!face.isEmpty() && !validSwatch(face)) return face;
        }
        return unavailable(preset.settings());
    }

    public static String unavailable(BrushSettings settings) {
        for (String id : settings.mix()) if (!validSwatch(id)) return id;
        return null;
    }

    /** Bind unqualified rotations to the same first cell that supplies the sidebar sprite. */
    record SwatchOrigin(String source, Direction face) {
        Map<String, BlockState> orientations(List<String> mix) {
            var resolved = new HashMap<String, BlockState>();
            for (var id : mix) {
                if (!rotations(id).isEmpty()) resolved.put(id, swatchState(source, id, face));
            }
            return resolved;
        }

        BlockState paint(String before, String choice, Direction normal, BlockState displayed) {
            // Explicit rotations already encode their face. Shapes and connections retain local properties.
            if (displayed == null) return swatchState(before, choice, normal);
            if (!isLog(displayed)) return displayed;
            var axis = BlockStateProperties.AXIS;
            var preferred = displayed.getValue(axis);
            if (preferred == face.getAxis()) return displayed.setValue(axis, normal.getAxis());

            // Preserve a receiving log's axis only if it already shows side grain here.
            var existing = decode(before);
            if (isLog(existing) && existing.getValue(axis) != normal.getAxis())
                return displayed.setValue(axis, existing.getValue(axis));
            return sideGrain(displayed, normal);
        }
    }

    private static BlockState sideGrain(BlockState log, Direction face) {
        if (log.getValue(BlockStateProperties.AXIS) != face.getAxis()) return log;
        return log.setValue(BlockStateProperties.AXIS, face.getAxis().isVertical() ? Direction.Axis.X : Direction.Axis.Y);
    }

    /** Resolve the same legal state for the swatch, hover preview and committed stroke. */
    static BlockState paintedState(BlockState source, Block block, Direction face, String choice) {
        if (choice.indexOf('[') >= 0) {
            var rotated = rotations(Plan.item(choice)).get(choice);
            if (rotated == null || !rotated.is(block)) throw new IllegalArgumentException("Invalid paint orientation");
            // A saved side-grain swatch can be reused on a surface with a different normal.
            return isLog(rotated) ? sideGrain(rotated, face) : rotated;
        }
        // The high half of a stair is on its FACING side. Put the lower tread toward open air.
        if (block instanceof StairBlock && !(source.getBlock() instanceof StairBlock)) {
            var stair = block.defaultBlockState();
            return face.getAxis().isVertical() ? stair : stair.setValue(StairBlock.FACING, face.getOpposite());
        }
        if (block instanceof SlabBlock && !(source.getBlock() instanceof SlabBlock))
            return block.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        // Mushroom faces are connections, never copy unrelated directional flags from a fence.
        if (block instanceof HugeMushroomBlock) return block.defaultBlockState();
        var painted = shell(block.defaultBlockState()) ? shellState(block.withPropertiesOf(source)) : block.withPropertiesOf(source);
        if (block instanceof LeavesBlock) return painted.setValue(LeavesBlock.PERSISTENT, true);
        if (isLog(painted) && !isLog(source)) {
            return painted.setValue(BlockStateProperties.AXIS, face.getAxis());
        }
        return painted;
    }

    public static BlockState swatchState(String source, String choice, Direction face) {
        return paintedState(decode(source), block(Plan.item(choice)), face, choice);
    }

    private static boolean isLog(BlockState state) {
        if (!state.hasProperty(BlockStateProperties.AXIS)) return false;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return Pigments.log(path);
    }

    // Only orientation belongs to the new shell. Burning, open, occupied and triggered
    // properties describe live contents or machinery and cannot travel through history.
    private static boolean orientation(Property<?> key) {
        return key == BlockStateProperties.FACING || key == BlockStateProperties.HORIZONTAL_FACING
                || key == BlockStateProperties.AXIS || key == BlockStateProperties.ORIENTATION;
    }

    private static BlockState shellState(BlockState state) {
        return orientShell(state.getBlock().defaultBlockState(), state);
    }

    /** Same-shell rotations must retain live slot flags, charges, and other non-geometric state. */
    static BlockState orientShell(BlockState base, BlockState state) {
        for (var key : List.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING))
            if (state.hasProperty(key)) return base.setValue(key, state.getValue(key));
        if (state.hasProperty(BlockStateProperties.ORIENTATION))
            return base.setValue(BlockStateProperties.ORIENTATION, state.getValue(BlockStateProperties.ORIENTATION));
        if (state.hasProperty(BlockStateProperties.AXIS))
            return base.setValue(BlockStateProperties.AXIS, state.getValue(BlockStateProperties.AXIS));
        return base;
    }

    static String encode(BlockState state) {
        // An in-bounds cave is empty space just like the open sky.
        if (state.isAir()) return Plan.AIR;
        String name = NAMES.get(shell(state) ? shellState(state) : state);
        if (name == null) throw new IllegalStateException("Cannot safely edit " + BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        return name;
    }

    public static BlockState decode(String name) {
        BlockState state = STATES.get(name);
        if (state == null) throw new IllegalStateException("Unsupported block state " + name);
        return state;
    }
}
