package net.j40climb.mallet.client;

/**
 * A brush can start an edit before a server selection exists. Keep the gesture's
 * owner until its reply, including a rejection, or an interruption. Only sidebar
 * updates can legitimately replace a stack while saving settings.
 */
final class BrushRequests<C> {
    private final PreviewRequests tickets = new PreviewRequests();
    private C owner;
    private Object stack;
    private boolean editing, cancelled, closing;

    // A known selection disappears locally on Escape. Its ordered cancellation can still
    // receive a reply, but it must not consume the next gesture while waiting for one.
    boolean pending() { return owner != null && !closing; }
    boolean editing() { return editing; }
    boolean cancelled() { return cancelled; }

    boolean stale(C current, Object held) {
        return owner != null && (!owner.equals(current) || !editing && stack != held);
    }

    long begin(C context, Object held) {
        if (closing) clear();
        long ticket = tickets.begin();
        bind(context,held);
        return ticket;
    }

    long close(C context, Object held) {
        long ticket = begin(context,held);
        closing = true;
        return ticket;
    }

    long editor(C context, Object held) {
        bind(context,held);
        editing = true;
        return tickets.append();
    }

    // Mode changes still travel as commands. Only unsolicited snapshots carry ticket zero.
    void bind(C context, Object held) {
        if (closing) clear();
        owner = context;
        stack = held;
    }

    void cancel() { cancelled = true; }

    enum Reply { IGNORE, CANCEL, ACCEPT }

    Reply reply(long ticket, boolean empty, C current, Object held) {
        if (ticket == 0 ? tickets.pending() : !tickets.complete(ticket)) return Reply.IGNORE;
        boolean reject = cancelled || stale(current,held);
        if (empty || reject || !tickets.pending()) clear();
        return reject && !empty ? Reply.CANCEL : Reply.ACCEPT;
    }

    void clear() {
        tickets.clear();
        owner = null;
        stack = null;
        editing = cancelled = closing = false;
    }
}
