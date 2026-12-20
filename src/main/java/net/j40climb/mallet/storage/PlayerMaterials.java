package net.j40climb.mallet.storage;

import net.j40climb.mallet.internal.toolkit.inventory.StackInsertion;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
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
import java.util.TreeMap;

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
        if (!player.isCreative()) {
            for (var provider : PROVIDERS) sources.addAll(provider.sources(player));
            sources.addAll(SophisticatedPacks.sources(player));
            var recovered = Recovery.open(player);
            if (!recovered.stock().isEmpty()) sources.add(recovered);
        }
        sources.add(new PlayerInventory(player.getInventory()));
        return Materials.fromSources(sources);
    }

    /** Collect failed provider debits without depending on the original link or its filters. */
    public static boolean recover(ServerPlayer player) {
        var recovery = Recovery.open(player);
        if (recovery.stock().isEmpty()) return false;
        // A large aborted build can exceed the entire player inventory. Plan only what fits,
        // using the same insertion order as the exchange, and leave all other credit on disk.
        var room = new InventoryDraft(player.getInventory());
        var refunds = new TreeMap<String,Integer>();
        var remainder = new TreeMap<>(recovery.stock());
        String firstAvailable = null;
        String unavailable = null;
        for (var entry : remainder.entrySet()) {
            String id = entry.getKey();
            // A save may outlive an optional mod. Keep its credit until that item returns.
            if (blockItem(id) == null) {
                unavailable = id;
                continue;
            }
            if (firstAvailable == null) firstAvailable = id;
            int amount = Math.toIntExact(room.insert(id, entry.getValue()));
            if (amount > 0) {
                refunds.put(id, -amount);
                entry.setValue(entry.getValue() - amount);
            }
        }
        if (refunds.isEmpty()) {
            if (firstAvailable == null) throw new IllegalStateException("Saved material unavailable: " + unavailable);
            throw new Materials.Shortage("No storage space for " + remainder.get(firstAvailable) + " " + firstAvailable);
        }
        remainder.values().removeIf(n -> n == 0);
        var local = Materials.fromSources(List.of(new PlayerInventory(player.getInventory())));
        local.exchange(refunds, () -> {
            if (!Recovery.read(recovery.identity()).equals(recovery.stock())) {
                throw new IllegalStateException("Recovery inventory changed");
            }
            Recovery.save(recovery.identity(), remainder);
        });
        String message = remainder.isEmpty() ? "Recovered Workshop materials"
                : "Recovered what fits. Use /mallet recover again for the remaining materials.";
        if (unavailable != null) message += " Saved material unavailable: " + unavailable;
        net.j40climb.mallet.ToolItem.feedback(player, message);
        return true;
    }

    private static ItemContainerContents shulker(ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof BlockItem block
                && block.getBlock() instanceof ShulkerBoxBlock ? stack.get(DataComponents.CONTAINER) : null;
    }

    private static java.util.stream.Stream<ItemStack> items(ItemContainerContents contents) {
        var slots = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(slots);
        // Never truncate an extended container supplied by another mod.
        if (!contents.equals(ItemContainerContents.fromItems(slots))) return java.util.stream.Stream.empty();
        return slots.stream();
    }

    private static void count(Map<String,Integer> result, ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)
                || !ItemStack.isSameItemSameComponents(stack, new ItemStack(item))) return;
        String id = BuiltInRegistries.ITEM.getKey(item).toString();
        if (id.length() <= 80) result.merge(id, stack.getCount(), Integer::sum);
    }

    private record PlayerInventory(Inventory inventory) implements InventorySource {
        @Override
        public Map<String,Integer> stock() {
            Map<String,Integer> result = new HashMap<>();
            for (int i = 0; i <= Inventory.INVENTORY_SIZE; i++) {
                var stack = inventory.getItem(InventoryDraft.slot(i));
                count(result, stack);
                var contents = shulker(stack);
                if (contents != null) items(contents).forEach(item -> count(result, item));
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
        private final Map<Integer, ItemStack[]> boxes = new HashMap<>();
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
            ItemStack sample = samples.computeIfAbsent(itemId, PlayerMaterials::defaultBlockItem);
            long remaining = count;
            // Keep the box and its contents in one slot draft. A failed edit restores both.
            for (int i = 0; i < draft.length && remaining > 0; i++) {
                var contents = shulker(draft[i]);
                if (contents == null) continue;
                var items = boxes.computeIfAbsent(i, ignored -> items(contents).toArray(ItemStack[]::new));
                long before = remaining;
                remaining = spend(items, 0, items.length, sample, remaining);
                if (remaining < before) {
                    draft[i] = draft[i].copy();
                    draft[i].set(DataComponents.CONTAINER, ItemContainerContents.fromItems(Arrays.asList(items)));
                }
            }
            remaining = spend(draft, 9, Inventory.INVENTORY_SIZE, sample, remaining);
            remaining = spend(draft, 0, 9, sample, remaining);
            remaining = spend(draft, Inventory.INVENTORY_SIZE, draft.length, sample, remaining);
            return count - remaining;
        }

        // Small stacks first within a tier so an exchange can reuse freed slots.
        private static long spend(ItemStack[] slots, int start, int end, ItemStack sample, long left) {
            if (left == 0) return 0;
            var matches = new ArrayList<Integer>();
            for (int i = start; i < end; i++) {
                if (!slots[i].isEmpty() && ItemStack.isSameItemSameComponents(slots[i], sample)) matches.add(i);
            }
            matches.sort(java.util.Comparator.comparingInt(i -> slots[i].getCount()));
            for (int i : matches) {
                var current = slots[i];
                int taken = (int) Math.min(left, current.getCount());
                slots[i] = current.copyWithCount(current.getCount() - taken);
                left -= taken;
                if (left == 0) break;
            }
            return left;
        }

        @Override
        public long insert(String itemId, long count) {
            ItemStack sample = samples.computeIfAbsent(itemId, PlayerMaterials::defaultBlockItem);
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

    }

    private static BlockItem blockItem(String itemId) {
        //? if >=26.1 {
        var id = Identifier.parse(itemId);
        //?} else {
        /*var id = ResourceLocation.parse(itemId);
        *///?}
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        return item instanceof BlockItem block ? block : null;
    }

    static ItemStack defaultBlockItem(String itemId) {
        var item = blockItem(itemId);
        if (item == null) throw new IllegalStateException("Unknown block item " + itemId);
        return new ItemStack(item);
    }
}
