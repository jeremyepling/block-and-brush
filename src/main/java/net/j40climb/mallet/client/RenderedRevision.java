package net.j40climb.mallet.client;

import java.util.function.LongConsumer;

/** Receiving geometry never authorizes a click. Only the outline pass calls rendered(). */
final class RenderedRevision {
    private long offered, rendered, displayed;

    void offer(long id) { offer(id, false); }

    void offer(long id, boolean unchanged) {
        offered = id;
        // Keep the already acknowledged plan usable between a periodic refresh
        // and the next frame. Never acknowledge the replacement before drawing it.
        if (!unchanged || rendered != displayed) rendered = 0;
    }

    void rendered(Runnable discardEarlyUse) {
        if (offered == 0 || rendered == offered) return;
        // A key press can be queued before a reply but dispatched after this draw.
        if (rendered == 0) discardEarlyUse.run();
        rendered = offered;
    }

    boolean ready() { return rendered != 0; }

    /** Called from the tick or the click, whichever first follows the draw. */
    long acknowledge(LongConsumer send) {
        if (rendered == 0) return 0;
        if (displayed != rendered) {
            displayed = rendered;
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
        offered = rendered = displayed = 0;
        return withdraw;
    }
}
