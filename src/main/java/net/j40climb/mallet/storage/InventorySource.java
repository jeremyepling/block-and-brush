package net.j40climb.mallet.storage;

/**
 * A player-accessible inventory, backpack or storage network. Adapters must enforce their own access
 * rules when opening the transaction and reserve or otherwise isolate changes for the duration of
 * the synchronous exchange. A provider that cannot restore accepted changes cannot participate.
 */
public interface InventorySource {
    /** Equal keys identify the same backing inventory, including different links to one network. */
    Object identity();

    /** Spendable ordinary block items under the same access rules as begin(). */
    java.util.Map<String,Integer> stock();

    /** Optional fast path for small previews. Callers filter any extra balances. */
    default java.util.Map<String,Integer> stock(java.util.Set<String> keys) { return stock(); }

    /** Open a draft without changing live item counts. */
    Transaction begin();

    interface Transaction extends AutoCloseable {
        /** Stage removal of up to count default items. Return how many were staged. */
        long extract(String itemId, long count);

        /** Stage insertion of up to count default items. Return how many were staged. */
        long insert(String itemId, long count);

        /** Publish the draft. Report a rejected transfer or stale inventory by throwing. */
        void apply();

        /** Restore this transaction's live changes, including writes made by a failed apply. */
        void rollback();

        /** Release reservations without changing live counts. This method must not throw. */
        @Override
        default void close() {
        }
    }
}
