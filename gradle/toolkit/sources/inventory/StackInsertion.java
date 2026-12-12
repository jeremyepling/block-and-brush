package net.j40climb.toolkit.inventory;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Slot ordering and capacity for a stack with a single effective stack limit. */
public record StackInsertion<S>(Predicate<S> empty, BiPredicate<S, S> compatible, ToIntFunction<S> count) {
    @FunctionalInterface
    public interface SlotWriter {
        /** Add exactly this many items to the given slot. */
        void add(int slot, int amount);
    }

    /**
     * Top up compatible stacks first, then fill empty slots in index order. Both writers must
     * update only the given slot. This lets a live buffer grow an existing stack in place while
     * a transaction draft can replace it with a copy. Returns the total accepted by the slots.
     */
    public long mergeThenFill(List<S> slots, S sample, long offered, int limit, SlotWriter merge, SlotWriter fill) {
        if (offered <= 0 || limit <= 0 || empty.test(sample)) return 0;
        long remaining = offered;
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            S current = slots.get(i);
            if (empty.test(current) || !compatible.test(current, sample)) continue;
            int space = limit - count.applyAsInt(current);
            if (space <= 0) continue;
            int added = (int) Math.min(remaining, space);
            merge.add(i, added);
            remaining -= added;
        }
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            if (!empty.test(slots.get(i))) continue;
            int added = (int) Math.min(remaining, limit);
            fill.add(i, added);
            remaining -= added;
        }
        return offered - remaining;
    }
}
