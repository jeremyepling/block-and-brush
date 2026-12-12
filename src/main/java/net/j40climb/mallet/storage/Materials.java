package net.j40climb.mallet.storage;

import java.util.List;
import java.util.Map;

@FunctionalInterface
public interface Materials {
    /**
     * Spend positive counts and refund negative counts of default block items, keyed by namespaced ID.
     * Run the edit exactly once if the whole exchange fits, otherwise throw before calling it.
     * Restore material changes if the edit throws. Returning from the edit commits the exchange.
     */
    void exchange(Map<String, Integer> costs, Runnable worldEdit);

    /** Signals a storage provider that failed to restore live counts. Do not retry automatically. */
    final class RollbackFailure extends IllegalStateException {
        RollbackFailure(Throwable cause) {
            super("Material rollback failed", cause);
        }
    }

    /** Use sources in the given order, visiting each physical storage identity once. */
    static Materials fromSources(List<? extends InventorySource> sources) {
        return new InventoryExchange(sources);
    }
}
