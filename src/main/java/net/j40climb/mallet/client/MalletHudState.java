package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;

/** Describes the current gesture without predicting the next adjustment. */
record MalletHudState(String stage, String use, boolean enabled, boolean cycle, String scroll, boolean cancel, boolean cornerBox) {
    enum FillSetting {
        DIRECTION, ROWS;

        static List<FillSetting> options(int maxRows) {
            return maxRows > 1 ? List.of(DIRECTION, ROWS) : List.of(DIRECTION);
        }

        String scroll(int rows) {
            if (this == DIRECTION) return "scroll_fill";
            return rows == 0 ? "scroll_start_strip" : rows == 1 ? "scroll_one_row" : "scroll_rows";
        }
    }

    static MalletHudState brush(BrushPreview preview, boolean ready, boolean comparing, int settings) {
        if (preview == null)
            return new MalletHudState("aiming", "preview_surface", true, false, "", false, false);
        boolean canApply = ready && !comparing && preview.message().isBlank() && !preview.blocks().isEmpty();
        String stage = comparing ? "original" : canApply ? "ready"
                : preview.message().isBlank() ? "updating" : "selection";
        return new MalletHudState(stage, "apply_edit", canApply, settings > 1,
                settings > 0 ? "scroll_setting" : "", true, false);
    }

    static String brushValue(BrushSettings settings, String key) {
        return switch (key) {
            case "intensity" -> settings.intensity() + "%";
            case "depth" -> settings.depth() + "%";
            case "size" -> Integer.toString(settings.size());
            case "reach" -> Integer.toString(settings.reach());
            default -> throw new IllegalArgumentException("Unknown brush setting " + key);
        };
    }

    static String cornerAction(boolean anchored, int points) {
        if (anchored) return "change_end";
        if (points == 0) return "pick_start";
        return "pick_end";
    }

    static MalletHudState of(String mode, boolean anchored, int points, int selected, int height,
                            boolean adjustable, boolean ready, boolean offset) {
        boolean drawing = mode.equals("line") && points > 0;
        boolean extruding = net.j40climb.mallet.Tool.usesSurface(mode) && selected > 0;
        boolean moving = mode.equals("move");
        boolean corner = MalletControls.usesCorners(mode) && points > 0;
        boolean cycle = anchored && adjustable;
        String scroll = moving && anchored ? "scroll_move"
                : extruding ? (mode.equals("fill") ? "scroll_fill" : "scroll_extrude")
                : cycle ? "scroll_setting"
                : anchored && mode.equals("circle") ? "scroll_circle" : "";
        String stage = moving && anchored ? "moving" : anchored ? scroll.isEmpty() ? "locked" : "adjusting"
                : drawing ? "drawing" : extruding ? "selection" : corner ? "first_set" : "aiming";
        String use = switch (mode) {
            case "line" -> "build_line";
            case "break" -> MalletControls.finishBreak(mode, anchored, points) ? "finish_break" : "break_blocks";
            case "fill" -> "fill";
            case "extrude" -> height < 0 ? "carve" : "extend";
            case "move" -> "move_blocks";
            case "edit" -> "apply_edit";
            default -> "build";
        };
        boolean enabled = ready && (!moving || offset) && MalletControls.canUse(mode, anchored, points, selected, height);
        return new MalletHudState(stage, use, enabled, cycle, scroll, anchored || drawing || extruding || corner,
                (mode.equals("break") || moving) && corner);
    }
}
