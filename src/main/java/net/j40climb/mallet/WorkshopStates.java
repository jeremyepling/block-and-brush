package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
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
            boolean flat = block.defaultBlockState().getProperties().isEmpty();
            if (flat ? !Pigments.supports(id) : kind(block) == 0 || !Pigments.supports(DepthPlanner.full(id))) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (state.hasBlockEntity() || !state.getFluidState().isEmpty()
                        || block instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) continue;
                var properties = new StringJoiner(",", "[", "]").setEmptyValue("");
                state.getProperties().stream().sorted(Comparator.comparing(Property::getName))
                        .forEach(key -> properties.add(property(state, key)));
                register(state, id + properties);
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

    static Block shape(String id, int kind) {
        Block block = BLOCKS.get(id);
        return kind(block) == kind ? block : null;
    }

    static String encode(BlockState state) {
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
