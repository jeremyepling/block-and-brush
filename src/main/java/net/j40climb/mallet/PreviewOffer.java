package net.j40climb.mallet;

import java.util.Objects;

/**
 * Server-owned, one-shot revision. An in-flight refresh may coexist with the last
 * displayed plan. Changing aim or taking that plan retires both, even if a late
 * acknowledgement arrives. The tool still validates the binding and world at use.
 */
class PreviewOffer<T> {
    private record Revision<T>(long id, T value) {}
    private Revision<T> offered, displayed;

    void offer(long id, T value) {
        if (id <= 0) throw new IllegalArgumentException("Invalid preview revision");
        offered = new Revision<>(id,Objects.requireNonNull(value));
    }

    T offered() { return offered == null ? null : offered.value(); }
    T displayed() { return displayed == null ? null : displayed.value(); }

    T display(long id) {
        if (id == 0) clear();
        if (offered == null || offered.id() != id) return null;
        displayed = offered;
        withdrawOffer();
        return displayed();
    }

    T take(long id) {
        if (displayed == null || displayed.id() != id) return null;
        T result = displayed();
        clear();
        return result;
    }

    void withdrawOffer() { offered = null; }
    void withdrawDisplay() { displayed = null; }
    void clear() { offered = displayed = null; }
}
