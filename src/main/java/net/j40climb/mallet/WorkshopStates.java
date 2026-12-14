package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Closed, one-item catalog shared by preview, execution and history. No arbitrary state parsing. */
public final class WorkshopStates {
    private WorkshopStates() {}

    private static final Map<String, Block> BLOCKS = new TreeMap<>();
    private static final Map<BlockState, String> NAMES = new IdentityHashMap<>();
    private static final Map<String, BlockState> STATES = new HashMap<>();

    static {
        register(Blocks.AIR.defaultBlockState(), Plan.AIR);
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            if (!id.startsWith("minecraft:") || block instanceof FallingBlock
                    || !(block.asItem() instanceof BlockItem item) || item.getBlock() != block
                    || !BuiltInRegistries.ITEM.getKey(item).toString().equals(id)) continue;
            // The Chisel trades one ordinary item per block. Leaf distance follows
            // nearby logs and changes on scheduled ticks, even on persistent leaves.
            if (block instanceof LeavesBlock) {
                BlockState persistent = block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                register(persistent, id);
                BLOCKS.put(id, block);
                for (BlockState state : block.getStateDefinition().getPossibleStates())
                    if (state.getValue(LeavesBlock.PERSISTENT) && state.getFluidState().isEmpty())
                        NAMES.put(state, id);
                continue;
            }
            if (block == Blocks.GRASS_BLOCK || block == Blocks.COARSE_DIRT || block == Blocks.DIRT_PATH) {
                register(block.defaultBlockState(), id);
                continue;
            }
            var propertiesOfBlock = block.defaultBlockState().getProperties();
            boolean flat = propertiesOfBlock.isEmpty() || propertiesOfBlock.size() == 1
                    && propertiesOfBlock.contains(BlockStateProperties.AXIS);
            if (!(block instanceof FenceBlock) && !Pigments.paintable(id,true)
                    && (flat || kind(block) == 0 || !Pigments.supports(DepthPlanner.full(id)))) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (state.hasBlockEntity() || !state.getFluidState().isEmpty()
                        || block instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) continue;
                var properties = new StringJoiner(",", "[", "]").setEmptyValue("");
                state.getProperties().stream().sorted(Comparator.comparing(Property::getName))
                        .forEach(key -> properties.add(property(state, key)));
                // A pigment names the default upright pillar. Rotated variants keep their
                // exact axis for preview, stale-world checks, undo and redo.
                register(state, flat && state == block.defaultBlockState() ? id : id + properties);
                BLOCKS.put(id, block);
            }
        }
    }

    private static void register(BlockState state, String name) {
        STATES.put(name, state);
        NAMES.put(state, name);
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

    public static List<String> shapes(int mask) {
        return BLOCKS.entrySet().stream().filter(entry -> (kind(entry.getValue()) & mask) != 0)
                .map(Map.Entry::getKey).toList();
    }

    static Block block(String id) { return BLOCKS.get(id); }

    static Block shape(String id, int kind) {
        Block block = BLOCKS.get(id);
        return kind(block) == kind ? block : null;
    }

    static String encode(BlockState state) {
        // An in-bounds cave is empty space just like the open sky.
        if (state.isAir()) return Plan.AIR;
        String name = NAMES.get(state);
        if (name == null) throw new IllegalStateException("Unsupported block state " + state);
        return name;
    }

    public static BlockState decode(String name) {
        BlockState state = STATES.get(name);
        if (state == null) throw new IllegalStateException("Unsupported block state " + name);
        return state;
    }
}
