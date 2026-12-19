package net.j40climb.mallet.client;

import java.util.function.LongConsumer;

/** Receiving geometry never authorizes a click. Only the outline pass calls rendered(). */
final class RenderedRevision {
    private long revision, displayed;
    private boolean rendered;

    void offer(long id) {
        revision = id;
        rendered = false;
    }

    void rendered(Runnable discardEarlyUse) {
        if (revision == 0 || rendered) return;
        // KeyMapping can queue Use before the server replies and dispatch it after this draw.
        // A periodic refresh keeps the previous acknowledgement until a real withdrawal.
        if (displayed == 0) discardEarlyUse.run();
        rendered = true;
    }

    boolean ready() { return rendered; }

    /** Called from the tick or the click, whichever first follows the draw. */
    long acknowledge(LongConsumer send) {
        if (!rendered) return 0;
        if (displayed != revision) {
            displayed = revision;
            send.accept(displayed);
        }
        return displayed;
    }

    /** Retire a gesture immediately, including when vanilla sends the actual Use. */
    long consume(LongConsumer send) {
        long id = acknowledge(send);
        if (id != 0) clear();
        return id;
    }

    /** Return whether an earlier acknowledgement must be revoked on the server. */
    boolean clear() {
        boolean withdraw = displayed != 0;
        revision = displayed = 0;
        rendered = false;
        return withdraw;
    }
}
