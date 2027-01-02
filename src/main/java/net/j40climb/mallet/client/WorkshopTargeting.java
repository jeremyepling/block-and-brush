package net.j40climb.mallet.client;

import net.j40climb.mallet.ChiselService;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.ChiselSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Resolve the live crosshair and invalidate the old aim when its support or owner changes. */
final class WorkshopTargeting {
    private final WorkshopSelection state;

    WorkshopTargeting(WorkshopSelection state) { this.state = state; }

    record Aim(BlockPos pos, Direction side, BlockState state, boolean miss) {}
    private ItemStack material = ItemStack.EMPTY;

    boolean aimingAtBlock() {
        if (state.anchor == null) return state.aim != null && !state.aim.miss();
        var editor = state.shapeEditor();
        if (editor != null) return editor.hover(Minecraft.getInstance()) != null;
        // The ruler checks the live block ray. Air can reposition only to a new empty target.
        return state.choice.air() || Tool.buildsBox(state.choice.mode())
                ? placementRay(Minecraft.getInstance()) != null : state.view.ruler.hasHit();
    }

    BlockHitResult placementRay(Minecraft mc) {
        if (Tool.buildsBox(state.choice.mode()))
            return ToolTarget.corner(mc.player,state.choice.mode().equals("rectangle"),
                    state.selection == null ? null : state.selection.plane());
        return state.choice.air() ? ToolTarget.air(mc.player)
                : ToolTarget.pick(mc.player, Tool.aimsThroughCover(state.choice.mode()));
    }

    /** Input may arrive after the ray changed and before the next client tick. */
    boolean aimingMallet() {
        Minecraft mc = Minecraft.getInstance();
        var next = MalletWheelInput.Context.capture(mc.player);
        if (next == null || next.item().tool == Tool.BRUSH || MalletWheelInput.screen(mc) != null) return false;
        updateAim(mc, next);
        return state.aim != null;
    }

    private boolean usesOffhand() {
        if (state.owner.item().tool == Tool.CHISEL) return state.chisel.settings().usesOffhand();
        if (state.anchor != null) return Tool.usesOffhand(state.anchor.mode());
        if (state.selection != null) return Tool.usesOffhand(state.selection.mode());
        return state.view.visual == null || Tool.usesOffhand(state.view.visual.mode());
    }

    private boolean matches(ItemStack offhand) {
        return !usesOffhand() || ItemStack.matches(material,offhand);
    }

    void updateAim(Minecraft mc, MalletWheelInput.Context next) {
        if (state.selection != null && (state.level != mc.level || next == null || !next.equals(state.owner)
                || mc.player.getMainHandItem() != state.selection.stack()
                || usesOffhand() && mc.player.getOffhandItem().getItem() != material.getItem()))
            state.discardSelection();
        if (next == null || !next.equals(state.owner) || mc.level != state.level) {
            // The server already withdrew the old level's offer. Never send its withdrawal in the new level.
            if (state.level != mc.level) state.forgetAnchor();
            state.bind(mc, next);
            state.chisel.reset();
            state.view.clearLocked();
            state.resetAim();
        }
        if (state.owner == null || state.level == null) return;
        // Even with a stationary ray or a sky target, crossing a block boundary changes a Player stop.
        if (state.extruding() && state.selection.surface().cycle().planeChanged(state.input.extrusionFace,mc.player.getBoundingBox()))
            state.retarget();
        if (state.anchor != null) {
            if (state.adjusting() && matches(mc.player.getOffhandItem())
                    && state.level.hasChunkAt(state.aim.pos()) && state.level.getBlockState(state.aim.pos()) == state.aim.state()) return;
            state.resetAim();
        }
        var hit = state.owner.item().tool == Tool.CHISEL ? ChiselService.pick(mc.player,state.chisel.settings()) : placementRay(mc);
        if (MalletWheelInput.screen(mc) == null && state.selection != null) {
            if (hit == null && state.selection.plane() != null) {
                // No reachable plane. Keep the first marker and withdraw the previous offer.
                if (state.aim != null) state.resetAim();
                state.view.firstCorner(state.selection.plane().first());
                return;
            }
            if (hit == null && state.selection.surface() != null) {
                if (state.aim != state.selection.surface().aim() || !matches(mc.player.getOffhandItem())) {
                    state.retarget();
                    state.aim = state.selection.surface().aim();
                    material = mc.player.getOffhandItem().copy();
                    state.view.ruler.tick(state.level,null,null,state.view.visual);
                    if (state.view.visual != null && !state.view.visual.candidate().isEmpty()) {
                        state.view.visual = state.view.visual.withoutCandidate();
                        state.view.refreshGhost(state.view.visual);
                    }
                }
                return;
            }
            // A pinned Trail has no new endpoint in air. Do not restart its request on each camera turn.
            if (hit != null && hit.getType() == HitResult.Type.MISS && state.aim != null
                    && state.owner.item().tool == Tool.CHISEL && state.chisel.settings().mode() == ChiselSettings.Mode.TRAIL
                    && matches(mc.player.getOffhandItem())) {
                if (state.aim.miss()) return;
                state.queries.acknowledge(); // Preserve the last rendered ground endpoint before withdrawing it.
            }
        }
        if (hit == null && state.selection != null && state.view.visual != null && !MalletGhost.leftRoof(state.view.visual,null)
                && state.owner.item().tool.usesMalletPreview()
                && MalletWheelInput.screen(mc) == null && matches(mc.player.getOffhandItem())) {
            // Only a deliberate selection can survive a miss. Reacquiring even
            // the same block must request and render a fresh server offer.
            if (state.aim != null) {
                state.retarget();
                state.aim = null;
            }
            return;
        }
        if (hit == null || MalletWheelInput.screen(mc) != null) {
            state.resetAim();
            return;
        }
        var pos = hit.getBlockPos();
        var current = new Aim(pos,hit.getDirection(),state.level.getBlockState(pos),hit.getType() == HitResult.Type.MISS);
        boolean mallet = state.owner.item().tool != Tool.BRUSH;
        var offhand = mc.player.getOffhandItem();
        if (!current.equals(state.aim) || mallet && (mc.player.getDirection() != state.facing || !matches(offhand))) {
            if (state.sculpting() && state.chisel.settings().mode().fixedVolume() && matches(offhand)) {
                // The pins own the volume. Keep its pending adjustment, but never offer the old
                // cursor as the new point. Ask for a fresh cursor on the next available tick.
                if (state.view.visual != null && !state.view.visual.candidate().isEmpty()) {
                    state.view.visual = state.view.visual.withoutCandidate();
                    if (state.preview != null) state.preview = state.view.visual;
                    state.view.refreshGhost(state.view.visual);
                }
                state.aim = current;
                state.facing = mc.player.getDirection();
                state.queries.refresh();
                return;
            }
            if (!mallet && BrushClient.boxStart() == null && state.view.brushSelection.contains(pos)) {
                state.queries.crossSeam(false);
                state.view.clearHover();
                state.aim = current;
                return;
            }
            if (!mallet && !state.choice.box() && state.view.surface.contains(pos) && state.aim != null && current.side() == state.aim.side()) {
                // Crossing a seam doesn't change the confirmed outline. Keep refreshing it
                // in the background, and resolve a different face or changed block promptly.
                state.queries.crossSeam(current.pos().equals(state.aim.pos()) && current.state() != state.aim.state());
                state.aim = current;
                return;
            }
            // A saved roof hover belongs only to the pointed piece. Keep it across seams.
            if (mallet && state.view.visual != null && !MalletGhost.leftRoof(state.view.visual,pos)
                    && matches(offhand)) state.retarget();
            else state.resetAim();
            state.aim = current;
            if (mallet) {
                // No provisional border. The server reply supplies both lines and material faces.
                material = offhand.copy();
                state.facing = mc.player.getDirection();
            }
        }
    }
}
