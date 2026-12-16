package net.j40climb.mallet.client;

/** A blocked saved view stays selected for deletion, but cannot be edited in place. */
record CameraHudState(boolean active, boolean flying, int selected, boolean freeSlot, boolean views, boolean lenses) {
    String action() {
        if (flying) return "camera_save";
        if (active) return "camera_edit";
        return freeSlot ? "camera_enter" : "";
    }

    String status() {
        if (flying) return "cancel";
        return selected > 0 ? "camera_exit" : "";
    }

    boolean cycle() { return !flying && views; }

    String wheel() {
        if (cycle()) return lenses ? "camera_wheel" : "camera_views";
        return lenses ? "camera_lens" : "";
    }
}
