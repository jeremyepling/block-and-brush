package net.j40climb.toolkit.inventory;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Synchronous handoff to a destination that reports how many items it accepted. */
public final class StackTransfer {
    private StackTransfer() {}

    /**
     * The destination must leave the source untouched and report its committed count.
     * Remove only that count from the source, retaining the original stack on rejection.
     * A source debit must not fail once the destination has committed.
     */
    public static int move(int offered, IntSupplier insert, IntConsumer debit) {
        if (offered <= 0) return 0;
        int accepted = insert.getAsInt();
        if (accepted < 0 || accepted > offered) {
            throw new IllegalStateException("Destination accepted " + accepted + " of " + offered + " items");
        }
        if (accepted > 0) debit.accept(accepted);
        return accepted;
    }
}
