package net.j40climb.mallet.storage;

import net.j40climb.mallet.internal.toolkit.inventory.StackInsertion;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=26.1 {
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
*///?}
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlayerMaterials {
    private PlayerMaterials() {
    }

    /** Register once at mod initialization. Resolve links anew for every operation. */
    @FunctionalInterface
    public interface Provider {
        List<? extends InventorySource> sources(ServerPlayer player);
    }

    private static final List<Provider> PROVIDERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void register(Provider provider) {
        PROVIDERS.add(java.util.Objects.requireNonNull(provider));
    }

    public static Materials.Resolved resolve(ServerPlayer player) {
        var sources = new ArrayList<InventorySource>();
        sources.add(new PlayerInventory(player.getInventory()));
        for (var provider : PROVIDERS) sources.addAll(provider.sources(player));
        return Materials.fromSources(sources);
    }

    private record PlayerInventory(Inventory inventory) implements InventorySource {
        @Override
        public Map<String,Integer> stock() {
            Map<String,Integer> result = new HashMap<>();
            for (int i = 0; i <= Inventory.INVENTORY_SIZE; i++) {
                var stack = inventory.getItem(InventoryDraft.slot(i));
                if (!stack.isEmpty() && stack.getItem() instanceof BlockItem item
                        && ItemStack.isSameItemSameComponents(stack,new ItemStack(item))) {
                    String id = BuiltInRegistries.ITEM.getKey(item).toString();
                    if (id.startsWith("minecraft:") && id.length() <= 80)
                        result.merge(id,stack.getCount(),Integer::sum);
                }
            }
            return result;
        }

        @Override
        public Object identity() {
            return inventory;
        }

        @Override
        public Transaction begin() {
            return new InventoryDraft(inventory);
        }
    }

    private static final class InventoryDraft implements InventorySource.Transaction {
        private static final StackInsertion<ItemStack> INSERTION = new StackInsertion<>(
                ItemStack::isEmpty, ItemStack::isSameItemSameComponents, ItemStack::getCount);

        private final Inventory inventory;
        private final ItemStack[] original = new ItemStack[Inventory.INVENTORY_SIZE + 1];
        private final ItemStack[] draft;
        private final Map<String, ItemStack> samples = new HashMap<>();
        private final List<Integer> written = new ArrayList<>();

        InventoryDraft(Inventory inventory) {
            this.inventory = inventory;
            for (int index = 0; index < original.length; index++) {
                original[index] = inventory.getItem(slot(index)).copy();
            }
            draft = original.clone();
        }

        @Override
        public long extract(String itemId, long count) {
            ItemStack sample = samples.computeIfAbsent(itemId, InventoryDraft::defaultBlockItem);
            long remaining = count;
            // Spend the smallest matching stacks first so an exchange can reuse freed slots.
            var matches = new ArrayList<Integer>();
            for (int index = 0; index < draft.length; index++) {
                ItemStack current = draft[index];
                if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, sample)) matches.add(index);
            }
            matches.sort(java.util.Comparator.comparingInt(index -> draft[index].getCount()));
            for (int index : matches) {
                if (remaining == 0) break;
                ItemStack current = draft[index];
                int taken = (int) Math.min(remaining, current.getCount());
                draft[index] = current.copyWithCount(current.getCount() - taken);
                remaining -= taken;
            }
            return count - remaining;
        }

        @Override
        public long insert(String itemId, long count) {
            ItemStack sample = samples.computeIfAbsent(itemId, InventoryDraft::defaultBlockItem);
            int limit = Math.min(sample.getMaxStackSize(), inventory.getMaxStackSize());
            return INSERTION.mergeThenFill(Arrays.asList(draft), sample, count, limit,
                    (slot, amount) -> draft[slot] = draft[slot].copyWithCount(draft[slot].getCount() + amount),
                    (slot, amount) -> draft[slot] = sample.copyWithCount(amount));
        }

        @Override
        public void apply() {
            for (int index = 0; index < draft.length; index++) {
                if (ItemStack.matches(original[index], draft[index])) {
                    continue;
                }
                int slot = slot(index);
                if (!ItemStack.matches(original[index], inventory.getItem(slot))) {
                    throw new IllegalStateException("Player inventory changed during material exchange");
                }
                // Record the attempt before writing so rollback can restore a partial write.
                written.add(index);
                inventory.setItem(slot, draft[index].copy());
                if (!ItemStack.matches(draft[index], inventory.getItem(slot))) {
                    throw new IllegalStateException("Player inventory rejected material exchange");
                }
            }
            if (!written.isEmpty()) {
                inventory.setChanged();
            }
        }

        @Override
        public void rollback() {
            IllegalStateException failure = null;
            for (int index = written.size() - 1; index >= 0; index--) {
                int restored = written.get(index);
                try {
                    inventory.setItem(slot(restored), original[restored].copy());
                    if (!ItemStack.matches(original[restored], inventory.getItem(slot(restored)))) {
                        throw new IllegalStateException("Player inventory rejected restored stack");
                    }
                } catch (RuntimeException error) {
                    if (failure == null) failure = new IllegalStateException("Cannot restore player inventory");
                    failure.addSuppressed(error);
                }
            }
            if (!written.isEmpty()) {
                inventory.setChanged();
            }
            if (failure != null) throw failure;
        }

        private static int slot(int index) {
            return index == Inventory.INVENTORY_SIZE ? Inventory.SLOT_OFFHAND : index;
        }

        private static ItemStack defaultBlockItem(String itemId) {
            //? if >=26.1 {
            var id = Identifier.parse(itemId);
            //?} else {
            /*var id = ResourceLocation.parse(itemId);
            *///?}
            var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (!(item instanceof BlockItem)) {
                throw new IllegalStateException("Unknown block item " + itemId);
            }
            return new ItemStack(item);
        }
    }
}
