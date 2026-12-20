//? if has_sophisticated_backpacks {
package net.j40climb.mallet.storage;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
//? if <=1.21.1 {
/*import net.minecraft.resources.ResourceLocation;
*///?} else {
import net.minecraft.resources.Identifier;
//?}
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
//? if <=1.21.1 {
/*import net.neoforged.neoforge.capabilities.Capabilities;
import net.p3pp3rf1y.sophisticatedcore.inventory.IInventoryPartHandler;
import net.p3pp3rf1y.sophisticatedcore.inventory.ITrackedContentsItemHandler;
*///?} else {
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.p3pp3rf1y.sophisticatedcore.inventory.ITrackedContentsItemResourceHandler;
//?}
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.upgrades.inception.InceptionUpgradeWrapper;
import net.p3pp3rf1y.sophisticatedcore.api.IIOFilterUpgrade;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.FilteredItemHandler;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.FilterLogic;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

final class SophisticatedBackpackAccess {
    private SophisticatedBackpackAccess() {}

    static List<InventorySource> sources(ServerPlayer player) {
        //? if <=1.21.1 {
        /*var linkedType = BuiltInRegistries.DATA_COMPONENT_TYPE.get(
                ResourceLocation.fromNamespaceAndPath("sophisticatedcore", "linked_storage_endpoint"));
        *///?} else {
        var linkedType = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(
                Identifier.fromNamespaceAndPath("sophisticatedcore", "linked_storage_endpoint"));
        //?}
        var sources = new ArrayList<InventorySource>();
        var seen = new HashSet<BackpackIdentity>();
        Consumer<Supplier<ItemStack>> discover = slot -> {
            ItemStack backpack = slot.get();
            if (backpack.isEmpty() || !(backpack.getItem() instanceof BackpackItem) || isLinked(backpack, linkedType)) {
                return;
            }
            UUID contents = backpack.get(ModCoreDataComponents.STORAGE_UUID);
            if (contents == null) return;

            var identity = new BackpackIdentity(contents);
            if (!seen.add(identity)) return;
            var storage = open(backpack);
            if (storage == null) return;

            sources.add(new WithdrawalSource(player, identity, () -> stock(storage), (sample, count, simulate, progress) -> {
                if (slot.get() != backpack || backpack.isEmpty() || isLinked(backpack, linkedType)
                        || !contents.equals(backpack.get(ModCoreDataComponents.STORAGE_UUID))) {
                    return 0;
                }
                var current = open(backpack);
                return current == null ? 0 : current.take(sample, count, simulate, progress);
            }));
        };

        discover.accept(player::getOffhandItem);
        var inventory = player.getInventory();
        for (int index = 0; index < Inventory.INVENTORY_SIZE; index++) {
            int slot = index;
            discover.accept(() -> inventory.getItem(slot));
        }
        discover.accept(() -> player.getItemBySlot(EquipmentSlot.CHEST));
        if (ModList.get().isLoaded("curios")) CuriosSlots.discover(player, discover);
        return sources;
    }

    private record BackpackIdentity(UUID contents) {}

    private static boolean isLinked(ItemStack stack, DataComponentType<?> linkedType) {
        return linkedType != null && stack.has(linkedType);
    }

    private static Map<String, Integer> stock(BackpackStorage storage) {
        Map<String, Integer> stock = new HashMap<>();
        for (int slot = 0; slot < storage.slots(); slot++) {
            ItemStack stack = storage.stack(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)
                    || !ItemStack.isSameItemSameComponents(stack, new ItemStack(item))) {
                continue;
            }
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            if (id.length() > 80) continue;
            int count = storage.count(slot, stack);
            if (count > 0) stock.merge(id, count, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
        }
        return stock;
    }

    private static BackpackStorage open(ItemStack backpack) {
        var wrapper = BackpackWrapper.fromStack(backpack);
        var inventory = wrapper.getInventoryHandler();
        var upgrades = wrapper.getUpgradeHandler();
        if (upgrades.getWrappersThatImplementFromMainStorage(InceptionUpgradeWrapper.class).isEmpty()) {
            //? if <=1.21.1 {
            /*return backpack.getCapability(Capabilities.ItemHandler.ITEM) instanceof ITrackedContentsItemHandler handler
                    ? new BackpackStorage(handler, inventory) : null;
            *///?} else {
            return new BackpackStorage(wrapper.getInventoryForInputOutput(), inventory);
            //?}
        }

        // Inception's I/O handler can expose nested slots. Keep the primary inventory and the effective output filters.
        var output = new ArrayList<FilterLogic>();
        for (var filter : upgrades.getWrappersThatImplement(IIOFilterUpgrade.class)) {
            filter.getOutputFilter().ifPresent(output::add);
        }
        var handler = output.isEmpty() ? inventory : new FilteredItemHandler.Modifiable(inventory, List.of(), output);
        return new BackpackStorage(handler, inventory);
    }

    private static boolean hasFiniteStock(InventoryHandler inventory, int slot) {
        return inventory.isSlotAccessible(slot) && !inventory.isInfinite(slot);
    }

    //? if <=1.21.1 {
    /*private record BackpackStorage(ITrackedContentsItemHandler handler, InventoryHandler inventory) {
        int slots() {
            return handler.getSlots();
        }

        ItemStack stack(int slot) {
            return hasFiniteStock(inventory, slot) ? handler.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        int count(int slot, ItemStack available) {
            var extracted = handler.extractItem(slot, available.getCount(), true);
            if (!ItemStack.isSameItemSameComponents(available, extracted)) return 0;
            // Default slots cap one extraction at a vanilla stack even when an upgrade holds more.
            if (extracted.getCount() == available.getMaxStackSize()
                    && inventory.getInventoryPartitioner().getPartBySlot(slot).getClass()
                        == IInventoryPartHandler.Default.class) {
                return available.getCount();
            }
            return extracted.getCount();
        }

        long take(ItemStack sample, long amount, boolean simulate, IntConsumer progress) {
            long remaining = amount;
            for (int slot = 0; slot < slots() && remaining > 0; slot++) {
                var available = stack(slot);
                if (!ItemStack.isSameItemSameComponents(sample, available)) continue;
                if (simulate) {
                    remaining -= Math.min(remaining, count(slot, available));
                    continue;
                }
                while (remaining > 0 && ItemStack.isSameItemSameComponents(sample, stack(slot))) {
                    int taken = handler.extractItem(slot, (int) Math.min(Integer.MAX_VALUE, remaining), false)
                            .getCount();
                    if (taken == 0) break;
                    remaining -= taken;
                    // Legacy handlers commit each call independently, even when the next slot throws.
                    progress.accept(Math.toIntExact(amount - remaining));
                }
            }
            return amount - remaining;
        }
    }
    *///?} else {
    private record BackpackStorage(ITrackedContentsItemResourceHandler handler, InventoryHandler inventory) {
        int slots() {
            return handler.size();
        }

        ItemStack stack(int slot) {
            return hasFiniteStock(inventory, slot) ? handler.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        int count(int slot, ItemStack available) {
            try (var transaction = Transaction.openRoot()) {
                var resource = ItemResource.of(available);
                int count = available.getCount();
                int remaining = count;
                while (remaining > 0) {
                    int taken = handler.extract(slot, resource, remaining, transaction);
                    if (taken == 0) break;
                    remaining -= taken;
                }
                return count - remaining;
            }
        }

        long take(ItemStack sample, long amount, boolean simulate, IntConsumer progress) {
            var resource = ItemResource.of(sample);
            long remaining = amount;
            try (var transaction = Transaction.openRoot()) {
                for (int slot = 0; slot < slots() && remaining > 0; slot++) {
                    if (!hasFiniteStock(inventory, slot)) continue;
                    while (remaining > 0 && resource.equals(handler.getResource(slot))) {
                        int taken = handler.extract(slot, resource, (int) Math.min(Integer.MAX_VALUE, remaining),
                                transaction);
                        if (taken == 0) break;
                        remaining -= taken;
                    }
                }
                if (!simulate) transaction.commit();
            }
            return amount - remaining;
        }
    }
    //?}

    private static final class CuriosSlots {
        static void discover(ServerPlayer player, Consumer<Supplier<ItemStack>> discover) {
            CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
                for (var identifier : inventory.getCurios().keySet().stream().sorted().toList()) {
                    int slots = inventory.getCurios().get(identifier).getStacks().getSlots();
                    for (int index = 0; index < slots; index++) {
                        int slot = index;
                        discover.accept(() -> inventory.getStacksHandler(identifier)
                                .map(handler -> handler.getStacks())
                                .filter(current -> slot < current.getSlots() && inventory.isSlotActive(identifier, slot))
                                .map(current -> current.getStackInSlot(slot))
                                .orElse(ItemStack.EMPTY));
                    }
                }
            });
        }
    }
}
//?}
