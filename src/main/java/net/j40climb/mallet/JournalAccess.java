package net.j40climb.mallet;

import net.j40climb.mallet.edit.Engine;

/** One per level. A broken journal must never be replaced by a new blank one. */
final class JournalAccess {
    static final class Unavailable extends IllegalStateException {
        final boolean firstAttempt;

        Unavailable(RuntimeException cause) {
            super("Block & Brush history unavailable. Check the server log and restore the journal from backup.",cause);
            firstAttempt = cause != null;
        }
    }

    private final Engine.Store store;
    private Engine engine;
    private long retryAt = Long.MIN_VALUE;

    JournalAccess(Engine.Store store) { this.store = store; }

    Engine open(long tick) {
        if (engine != null) return engine;
        if (tick < retryAt) throw new Unavailable(null);
        try {
            return engine = new Engine(store);
        } catch (RuntimeException error) {
            retryAt = tick + 200;
            org.slf4j.LoggerFactory.getLogger(JournalAccess.class).error("Cannot load Block & Brush journal {}",store,error);
            throw new Unavailable(error);
        }
    }
}
