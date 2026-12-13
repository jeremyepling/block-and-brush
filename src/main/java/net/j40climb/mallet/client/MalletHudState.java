package net.j40climb.mallet.client;

/** Describes the current gesture without predicting the next adjustment. */
record MalletHudState(String stage, String use, boolean enabled, boolean cycle, String scroll, boolean cancel, boolean breakBox) {
    static String cornerAction(boolean anchored, int points, boolean cone) {
        if (anchored) return "change_end";
        if (points == 0) return "pick_start";
        return cone ? "roof_edge" : "pick_end";
    }

    static MalletHudState of(String mode, boolean anchored, int points, int selected, int height,
                            boolean adjustable, boolean ready) {
        boolean drawing = mode.equals("line") && points > 0;
        boolean extruding = mode.equals("extrude") && selected > 0;
        boolean corner = MalletControls.usesCorners(mode) && points > 0;
        boolean cycle = anchored && adjustable;
        String scroll = cycle ? "scroll_setting" : extruding ? "scroll_extrude"
                : anchored && mode.equals("circle") ? "scroll_circle" : "";
        String stage = anchored ? scroll.isEmpty() ? "locked" : "adjusting"
                : drawing ? "drawing" : extruding ? "selection" : corner ? "first_set" : "aiming";
        String use = switch (mode) {
            case "line" -> "build_line";
            case "break" -> MalletControls.finishBreak(mode, anchored, points) ? "finish_break" : "break_blocks";
            case "extrude" -> height < 0 ? "carve" : "extend";
            case "edit" -> "apply_edit";
            default -> "build";
        };
        boolean enabled = ready && MalletControls.canUse(mode, anchored, points, selected, height);
        return new MalletHudState(stage, use, enabled, cycle, scroll, anchored || drawing || extruding || corner,
                mode.equals("break") && corner);
    }
}
