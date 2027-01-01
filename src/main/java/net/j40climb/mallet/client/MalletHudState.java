package net.j40climb.mallet.client;

import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.brush.BrushPreview;

/** Describes the displayed plan. Only the input handlers check whether it can be committed this tick. */
record MalletHudState(String stage, String use, boolean enabled, boolean cycle, String scroll, boolean cancel, boolean cornerBox) {
    static MalletHudState brush(BrushPreview preview) {
        if (preview == null)
            return new MalletHudState("aiming", "preview_surface", true, false, "", false, false);
        boolean canApply = preview.message().isBlank() && !preview.blocks().isEmpty();
        String stage = canApply ? "ready" : "selection";
        return new MalletHudState(stage, "apply_edit", canApply, false, "", true, false);
    }

    static MalletHudState chisel(boolean pinned, boolean path, boolean valid) {
        String stage = valid ? "ready" : pinned ? "adjusting" : "aiming";
        return new MalletHudState(stage, path ? "build_line" : "apply_edit", valid, pinned,
                pinned ? "scroll_setting" : "", pinned, false);
    }

    String useHint() {
        return enabled || use.equals("no_change") ? use : "";
    }

    static String cornerAction(boolean anchored, int points) {
        if (anchored) return "change_end";
        if (points == 0) return "pick_start";
        return "pick_end";
    }

    static MalletHudState of(String mode, boolean anchored, int points, int selected, int height,
                            boolean adjustable, boolean valid, boolean offset) {
        return of(mode, anchored, points, selected, height, adjustable, valid, offset, ExtrudeStop.MANUAL);
    }

    static MalletHudState of(String mode, boolean anchored, int points, int selected, int height,
                            boolean adjustable, boolean valid, boolean offset, ExtrudeStop stop) {
        return of(mode, anchored, points, selected, height, adjustable, valid, offset, stop, false);
    }

    static MalletHudState of(String mode, boolean anchored, int points, int selected, int height,
                            boolean adjustable, boolean valid, boolean offset, ExtrudeStop stop, boolean alternate) {
        boolean drawing = mode.equals("line") && !alternate && points > 0;
        boolean extruding = net.j40climb.mallet.Tool.usesSurface(mode) && selected > 0;
        boolean moving = MalletControls.transforms(mode);
        boolean corner = net.j40climb.mallet.Tool.usesCorners(mode, alternate) && points > 0;
        boolean cycle = anchored && adjustable;
        String scroll = moving && anchored ? "scroll_move"
                : extruding ? (stop.manualDistance() ? "scroll_extrude" : "scroll_stop")
                : cycle ? "scroll_setting"
                : anchored && mode.equals("cube") ? "scroll_cube"
                : anchored && mode.equals("circle") ? "scroll_circle" : "";
        String stage = moving && anchored ? "moving" : anchored ? scroll.isEmpty() ? "locked" : "adjusting"
                : drawing ? "drawing" : extruding ? "selection" : corner ? "first_set" : "aiming";
        String use = switch (mode) {
            case "line" -> alternate ? "build" : "build_line";
            case "break" -> MalletControls.finishBreak(mode, anchored, points) ? "finish_break" : "break_blocks";
            case "extrude" -> stop.manualDistance() && height < 0 ? "carve" : "extend";
            case "move", "copy", "cut", "paste" -> mode + "_blocks";
            case "edit" -> "apply_edit";
            default -> "build";
        };
        boolean enabled = valid && (!mode.equals("move") || offset) && MalletControls.canUse(mode, anchored, points, selected, height, stop, alternate);
        if (valid && !enabled && (extruding || moving && anchored)) use = "no_change";
        return new MalletHudState(stage, use, enabled, cycle, scroll, anchored || drawing || extruding || corner,
                (mode.equals("break") || moving || net.j40climb.mallet.Tool.capturing(mode)) && corner);
    }
}
