package net.j40climb.mallet.storage;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;

final class InventoryExchange implements Materials.Resolved {
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private final List<InventorySource> sources;

    InventoryExchange(List<? extends InventorySource> sources) {
        var seen = new HashSet<>();
        this.sources = new ArrayList<>();
        for (InventorySource source : sources) {
            if (seen.add(Objects.requireNonNull(source.identity(), "Storage identity"))) {
                this.sources.add(source);
            }
        }
    }

    @Override
    public void exchange(Map<String, Integer> costs, Runnable worldEdit) {
        run(costs, Objects.requireNonNull(worldEdit));
    }

    @Override
    public Map<String,Integer> stock() {
        return stock(null);
    }

    @Override
    public Map<String,Integer> stock(java.util.Set<String> keys) {
        var result = new TreeMap<String,Integer>();
        for (var source : sources) {
            var balances = keys == null ? source.stock() : source.stock(keys);
            balances.forEach((id,n) -> {
                if (n < 0 || !ITEM_ID.matcher(id).matches())
                    throw new IllegalStateException("Invalid material balance for " + id);
                if (n > 0) result.merge(id,n,(a,b) -> (int) Math.min(Integer.MAX_VALUE,(long) a + b));
            });
        }
        return Map.copyOf(result);
    }

    /** Stage on private drafts and release without applying any source. */
    @Override
    public void check(Map<String, Integer> costs) {
        run(costs, null);
    }

    private void run(Map<String, Integer> costs, Runnable worldEdit) {
        Map<String, Integer> ordered = new TreeMap<>();
        costs.forEach((itemId, count) -> {
            if (!ITEM_ID.matcher(itemId).matches()) {
                throw new IllegalStateException("Invalid material ID " + itemId);
            }
            if (count != 0) {
                ordered.put(itemId, count);
            }
        });
        if (ordered.isEmpty()) {
            if (worldEdit != null) worldEdit.run();
            return;
        }

        var transactions = new ArrayList<InventorySource.Transaction>();
        int started = 0;
        try {
            for (InventorySource source : sources) {
                transactions.add(Objects.requireNonNull(source.begin(), "Storage transaction"));
            }
            for (var entry : ordered.entrySet()) {
                if (entry.getValue() > 0) {
                    stage(transactions, entry.getKey(), entry.getValue(), true);
                }
            }
            // Spending can free space for refunds in the same exchange.
            for (var entry : ordered.entrySet()) {
                if (entry.getValue() < 0) {
                    stage(transactions, entry.getKey(), -(long) entry.getValue(), false);
                }
            }
            if (worldEdit == null) return;
            for (var transaction : transactions) {
                started++;
                transaction.apply();
            }
            worldEdit.run();
        } catch (RuntimeException | Error failure) {
            boolean restored = true;
            for (int i = started - 1; i >= 0; i--) {
                try {
                    transactions.get(i).rollback();
                } catch (RuntimeException | Error rollbackFailure) {
                    restored = false;
                    if (rollbackFailure != failure) {
                        failure.addSuppressed(rollbackFailure);
                    }
                }
            }
            if (!restored) throw new Materials.RollbackFailure(failure);
            throw failure;
        } finally {
            for (int i = transactions.size() - 1; i >= 0; i--) {
                try {
                    transactions.get(i).close();
                } catch (RuntimeException releaseFailure) {
                    // A provider violating close's contract must not undo a committed world edit.
                    System.getLogger(InventoryExchange.class.getName()).log(System.Logger.Level.ERROR,
                            "Failed to release storage reservation", releaseFailure);
                }
            }
        }
    }

    private static void stage(List<InventorySource.Transaction> transactions, String itemId, long count, boolean spend) {
        long remaining = count;
        for (var transaction : transactions) {
            long staged = spend ? transaction.extract(itemId, remaining) : transaction.insert(itemId, remaining);
            if (staged < 0 || staged > remaining) {
                throw new IllegalStateException("Invalid storage response for " + itemId);
            }
            remaining -= staged;
            if (remaining == 0) {
                return;
            }
        }
        String reason = spend ? "Missing " : "No storage space for ";
        throw new Materials.Shortage(reason + remaining + " " + itemId);
    }
}
