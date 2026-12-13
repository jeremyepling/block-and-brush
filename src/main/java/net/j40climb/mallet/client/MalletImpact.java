package net.j40climb.mallet.client;

/** World changes and material costs are independent, especially when moving a piece. */
record MalletImpact(int place, int remove, int skipped, int retained, int obstructed) {
    static MalletImpact of(String mode, int footprint, int placements, int removed, int blocked, String error) {
        // The preview also marks invalid cells as blocked. Only a valid partial build
        // or an explicitly occupied destination can be described as a skipped overlap.
        if (!error.isBlank() && !error.equals("Nothing to change")) {
            if (error.equals("All destinations occupied") || error.equals("Block occupied")
                    || error.equals("All " + blocked + " blocks occupied"))
                return new MalletImpact(0, 0, blocked, 0, 0);
            return new MalletImpact(0, 0, 0, 0, error.equals("Clear the highlighted blocks") ? blocked : 0);
        }
        // Edit and Move footprints are the destination shape. Removed blocks lie outside it.
        // Break and carving instead use the removed cells as their footprint.
        int retained = (mode.equals("edit") || mode.equals("move")) ? Math.max(0, footprint - placements - blocked) : 0;
        return new MalletImpact(placements, removed, blocked, retained, 0);
    }

    boolean hasDetails() {
        return skipped > 0 || retained > 0 || obstructed > 0;
    }

    boolean visible(boolean creative) {
        return !creative || place > 0 || remove > 0 || hasDetails();
    }
}
