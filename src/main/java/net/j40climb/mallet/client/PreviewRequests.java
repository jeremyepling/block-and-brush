package net.j40climb.mallet.client;

/**
 * One request at a time, except for consecutive ordered sidebar edits.
 * Replies need their own identity even before a server revision exists.
 */
final class PreviewRequests {
    private long sequence;
    private long first, last;

    long begin() { return begin(sequence + 1); }

    long begin(long ticket) {
        if (pending() || ticket <= sequence) throw new IllegalStateException("Invalid preview request");
        return first = last = sequence = ticket;
    }

    long append() {
        last = ++sequence;
        if (first == 0) first = last;
        return last;
    }

    boolean pending() { return first != 0; }

    boolean complete(long ticket) {
        if (!pending() || ticket != first) return false;
        first = first == last ? 0 : first + 1;
        return true;
    }

    void clear() { first = 0; }
}
