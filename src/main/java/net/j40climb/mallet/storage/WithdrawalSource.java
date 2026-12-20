package net.j40climb.mallet.storage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A provider can extract exact items but insertion may route them into a void upgrade. */
record WithdrawalSource(ServerPlayer player, Object identity, Supplier<Map<String,Integer>> balances,
                        Access access) implements InventorySource {
    interface Access {
        /** Report cumulative committed debits before each subsequent fallible batch. Atomic providers just return the total. */
        long take(ItemStack sample, long request, boolean simulate, IntConsumer progress);

        default long simulate(ItemStack sample, int request) {
            return take(sample, request, true, ignored -> { throw new IllegalStateException("Withdrawal during preview"); });
        }
    }

    @Override public Map<String,Integer> stock() { return balances.get(); }

    // The Mallet and Chisel usually need only one or two keys from a large storage network.
    @Override public Map<String,Integer> stock(Set<String> keys) {
        if (keys.size() > 16) return stock();
        var result = new LinkedHashMap<String,Integer>();
        for (String id : keys) {
            int available = checked(access.simulate(PlayerMaterials.defaultBlockItem(id), Integer.MAX_VALUE),
                    Integer.MAX_VALUE);
            if (available > 0) result.put(id, available);
        }
        return result;
    }

    @Override
    public Transaction begin() {
        return new Transaction() {
            private final Map<String,Integer> staged = new LinkedHashMap<>();
            private final Map<String,Integer> taken = new LinkedHashMap<>();

            @Override public long extract(String id, long count) {
                // InventoryExchange combines costs by item before staging.
                int request = Math.toIntExact(count);
                int available = checked(access.simulate(PlayerMaterials.defaultBlockItem(id), request), request);
                if (available > 0) staged.put(id, available);
                return available;
            }

            @Override public long insert(String id, long count) { return 0; }

            @Override public void apply() {
                staged.forEach((id, amount) -> {
                    int actual = checked(access.take(PlayerMaterials.defaultBlockItem(id), amount, false,
                            total -> taken.put(id, checked(total, amount))), amount);
                    if (actual > 0) taken.put(id, actual);
                    if (actual != amount) throw new Materials.Shortage("Storage changed. Preview again");
                });
            }

            @Override public void rollback() {
                if (!taken.isEmpty()) Recovery.reserve(player, taken);
            }
        };
    }

    private static int checked(long result, int requested) {
        if (result < 0 || result > requested) throw new IllegalStateException("Invalid storage withdrawal");
        return (int) result;
    }
}
