package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.client.WorkshopTargeting.Aim;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Correlate preview replies, acknowledge rendered revisions and batch hover and adjustment requests. */
final class WorkshopQueries {
    private final WorkshopSelection state;

    WorkshopQueries(WorkshopSelection state) { this.state = state; }

    String brushMode;
    private long serial, pending;
    private int age, delay;
    private boolean requested;
    private Aim chiselRequest;

    void clearAim() {
        chiselRequest = null;
        brushMode = null;
        pending = 0;
        age = 0;
        requested = false;
    }

    void crossSeam(boolean changed) {
        pending = 0;
        if (changed) {
            requested = false;
            age = 0;
        }
    }

    void refresh() {
        age = 10;
        delay = 0;
    }

    void retarget() { age = delay = 0; }
    void expedite() { delay = 0; }

    long acknowledge() {
        return state.revision.acknowledge(id -> action(id,Action.DISPLAY));
    }

    long consume() {
        return state.revision.consume(id -> action(id,Action.DISPLAY));
    }

    void action(long id, Action action) {
        var mc = Minecraft.getInstance();
        if (mc.level == state.level && mc.getConnection() != null) BrushNetwork.mallet(id,action);
    }

    void receive(long id, MalletPreview value) {
        boolean aimed = state.target.aimingMallet();
        // Even after a miss, retire height changes that the server processed before the ray moved.
        if (!state.controls.complete(id, value != null) || !aimed) return;
        // A drag, scroll or Escape can supersede a request before its reply arrives.
        var editor = state.shapeEditor();
        if (editor != null && editor.changed()) return;
        if (value == null) {
            // The server still has an older ray or was busy. Only retry a rejected batch.
            state.withdraw();
            delay = 1;
            return;
        }
        if (value.chisel() != null) {
            if (!state.aim.equals(chiselRequest)) {
                if (value.vertices().isEmpty() || !value.chisel().mode().fixedVolume()) {
                    state.retarget();
                    return;
                }
                value = value.withoutCandidate();
            }
            state.chisel.accept(value.chisel());
        }
        if (state.owner.item().tool.usesMalletPreview()) {
            state.modeChanged(value.mode());
            if (state.aim == null) return;
        }
        state.accept(id,value);
    }

    void receive(long id, List<BlockPos> blocks, String mode) {
        if (pending != id || state.aim == null) return;
        pending = 0;
        if (!mode.isEmpty()) state.modeChanged(mode);
        brushMode = mode;
        state.view.hover(blocks);
    }

    void tick() {
        if (state.aim == null) return;
        if (delay > 0) delay--;
        age++;
        if (state.owner.item().tool != Tool.BRUSH) {
            acknowledge();
            if (state.recenter != null && state.recenter.equals(state.aim) && state.previewReady()) {
                state.recenter = null;
                if (state.preview.shape().equals("circle") || state.preview.mode().equals("paste")) state.input.toggleAnchor();
                if (state.aim == null) return;
            }
            // No hover may replace a pending adjustment. A stream of detents costs at most one batch per tick.
            boolean scrolling = state.selection != null && state.selection.capturesScroll() && state.controls.adjusting();
            if (!state.controls.pending() && (state.controls.adjusting() ? !scrolling || delay == 0
                    : delay == 0 && (state.preview == null || state.revision.ready() && age >= 10))) {
                long id = ++serial;
                var steps = state.controls.begin(id);
                var editor = state.shapeEditor();
                if (editor != null) steps = editor.request();
                if (state.owner.item().tool == Tool.CHISEL) {
                    chiselRequest = state.aim;
                    BrushNetwork.chisel(id,state.aim.pos(),state.aim.side(),state.chisel.settings());
                } else BrushNetwork.mallet(id,state.aim.pos(),state.aim.side(),steps,
                        state.anchor != null ? state.anchor.id() : state.aim.miss() ? state.selection.surface().id() : 0,
                        state.choice.alternate(),state.choice.air());
                // Coalesce a fast wheel into at most ten geometry rebuilds per second.
                delay = !scrolling && state.selection != null && state.selection.capturesScroll() ? 1 : 2;
                age = 0;
            }
        } else if ((BrushClient.boxStart() != null || !state.view.brushSelection.contains(state.aim.pos()))
                && delay == 0 && age >= (!requested ? 2 : pending != 0 ? 7 : 22)) {
            requested = true;
            if (pending == 0) pending = ++serial;
            delay = 3;
            age = 0;
            BrushNetwork.target(state.choice.box() ? "box_hover" : "hover",pending,state.aim.pos(),state.aim.side());
        }
    }
}
