package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.j40climb.mallet.client.WorkshopTargeting.Aim;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Cached drawing data may outlive a withdrawn preview. Only real outline draws mark it rendered. */
final class WorkshopRender {
    private final WorkshopSelection state;

    WorkshopRender(WorkshopSelection state) { this.state = state; }

    private List<Line> hover = List.of(), locked = List.of();
    private final OutlineEdges.Cache brushOutline = new OutlineEdges.Cache();
    private final FirstPoint cursor = new FirstPoint();
    private final RectangleGuides guides = new RectangleGuides();
    private final CubeGuides cubeGuides = new CubeGuides();
    final MalletRuler ruler = new MalletRuler();
    Set<BlockPos> surface = Set.of(), brushSelection = Set.of();
    private List<Line> combined = List.of();
    private final OutlineEdges.Cache lockedOutline = new OutlineEdges.Cache();
    // The last drawn geometry is visual only. A retarget revokes preview immediately.
    MalletPreview visual;
    private MalletGhost ghost;
    private final MalletGhost.Mesh mesh = new MalletGhost.Mesh();

    void resetAim() {
        ruler.clear();
        guides.clear();
        cubeGuides.clear();
        clearHover();
        brushOutline.clear();
        visual = null;
        ghost = null;
        mesh.clear();
    }

    void clearHover() {
        surface = Set.of();
        hover = combined = List.of();
    }

    void firstCorner(BlockPos pos) {
        hover = cursor.lines(pos);
    }

    void clearLocked() {
        locked = List.of();
        lockedOutline.clear();
        brushSelection = Set.of();
    }

    List<Line> lines() {
        Minecraft mc = Minecraft.getInstance();
        if (state.owner == null || state.level != mc.level || !state.owner.equals(MalletWheelInput.Context.capture(mc.player)))
            return List.of();
        var screen = MalletWheelInput.screen(mc);
        if (screen != null && !(screen instanceof BrushScreen)) return List.of();
        if (locked.isEmpty()) {
            if (state.cube.active() && visual != null && (visual.mode().equals("cube") || visual.mode().equals("break"))
                    && !visual.extension().isEmpty()) {
                var eye = mc.player.getEyePosition();
                var lines = cubeGuides.overlay(hover,visual.extension(),state.cube.hover(mc),state.cube.grabbing(),eye);
                if (!state.cube.grabbing()) return lines;
                var ends = visual.extension();
                var t = state.cube.tether(mc,net.j40climb.mallet.CubeFrame.between(ends.getFirst(),ends.getLast()));
                if (t == null) return lines;
                var overlay = new ArrayList<>(lines);
                MalletArrows.tether(overlay,t,eye);
                return overlay;
            }
            var pin = state.anchored != null ? state.anchored : state.selection;
            if (pin != null && pin.plane() != null && visual != null && visual.mode().equals("rectangle")
                    && !visual.vertices().isEmpty())
                return guides.overlay(hover,visual,pin.plane(),state.rectangle,mc);
            return state.outline.lines(mc,state.handles.lines(mc,hover));
        }
        if (screen != null || hover.isEmpty()) return locked;
        if (combined.isEmpty()) {
            var both = new ArrayList<>(locked);
            both.addAll(hover);
            combined = List.copyOf(both);
        }
        return combined;
    }

    /** Only the outline pass can mark a ghost as drawn. A network reply or HUD read is insufficient. */
    List<Line> renderLines() {
        var result = lines();
        if (!locked.isEmpty() && !result.isEmpty() && MalletWheelInput.screen(Minecraft.getInstance()) == null)
            BrushClient.rendered();
        // Render-only prediction. Never acknowledge a server offer using a local marker.
        if (!result.isEmpty() && visual != null && state.aim != null && state.selection == null && state.anchor == null
                && visual.vertices().isEmpty() && FirstPoint.supports(visual.mode()) && ghost.faces().isEmpty()) {
            var hit = ToolTarget.pick(Minecraft.getInstance().player);
            if (hit != null && (state.preview == null || !hit.getBlockPos().equals(state.aim.pos()) || hit.getDirection() != state.aim.side())) {
                var point = cursor.lines(hit.getBlockPos());
                return hit.getBlockPos().equals(state.aim.pos()) && !measure().runs().isEmpty() ? ruler.overlay(point) : point;
            }
        }
        if (state.preview != null && !result.isEmpty()) state.revision.rendered(WorkshopClicks::discardEarlyUse);
        // Add centers only after checking the real outline. A measurement alone cannot acknowledge an offer.
        return measure().runs().isEmpty() ? result : ruler.overlay(result);
    }

    MalletPreview preview() {
        return state.preview == null ? null : visualPreview();
    }

    MalletPreview visualPreview() {
        return visual != null && visible() ? visual : null;
    }

    MalletMeasure measure() {
        return state.owner != null && state.owner.item().tool.usesMalletPreview() && visible() ? ruler.measure() : MalletMeasure.NONE;
    }

    private boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return state.owner != null && state.level == mc.level && state.owner.equals(MalletWheelInput.Context.capture(mc.player))
                && MalletWheelInput.screen(mc) == null;
    }

    List<MalletGhost.Face> faces() {
        return visualPreview() == null ? List.of() : ghost.faces();
    }

    List<MalletGhost.Face> faces(Vec3 camera) {
        return visualPreview() == null ? List.of() : mesh.nearestFirst(camera);
    }

    void refreshGhost() {
        if (state.preview != null) refreshGhost(state.preview);
    }

    void refreshGhost(MalletPreview value) {
        if (value.mode().equals("extrude") || ruler.measure().height() != null) ruler.project(state.level, value);
        ghost = MalletGhost.build(value, state.input.arrowDirection(value), mesh, state.anchor != null);
        hover = ghost.lines().isEmpty() && !state.aim.miss() ? blockLines(state.aim) : ghost.lines();
    }

    void lock(List<BlockPos> blocks) {
        brushSelection = OutlineEdges.snapshot(blocks);
        var lines = new ArrayList<Line>();
        var selectionView = BrushClient.selection();
        if (selectionView == null || selectionView.blocked().isEmpty()) {
            lockedOutline.trace(lines,brushSelection,WorkshopOutline.PREVIEW);
        } else {
            var blocked = new HashSet<BlockPos>();
            for (var p : selectionView.blocked()) blocked.add(new BlockPos(p.x(),p.y(),p.z()));
            var valid = new HashSet<>(brushSelection);
            valid.removeAll(blocked);
            lockedOutline.trace(lines,valid,WorkshopOutline.PREVIEW);
            OutlineEdges.trace(lines,blocked,MalletGhost.BLOCKED);
        }
        locked = List.copyOf(lines);
    }

    void hover(List<BlockPos> blocks) {
        surface = OutlineEdges.snapshot(blocks);
        combined = List.of();
        if (locked.isEmpty()) hover = linesFor(surface);
        else {
            var extra = new HashSet<>(surface);
            extra.removeAll(brushSelection);
            var lines = new ArrayList<Line>();
            brushOutline.trace(lines,extra,WheelPalette.HONEY);
            hover = List.copyOf(lines);
        }
    }

    void tick(Minecraft mc) {
        if (state.owner != null && state.owner.item().tool.usesMalletPreview() && state.level != null && MalletWheelInput.screen(mc) == null) {
            if (state.shapeEditor() != null || state.selection != null && state.selection.plane() != null) {
                ruler.clear();
                return;
            }
            // A pinned edit keeps its original aim. The ruler still follows the crosshair.
            var pos = state.aim == null || state.aim.miss() || state.choice.air() ? null : state.aim.pos();
            var side = pos == null ? null : state.aim.side();
            if (state.anchor != null) {
                var hit = ToolTarget.pick(mc.player);
                pos = hit == null ? null : hit.getBlockPos();
                side = hit == null ? null : hit.getDirection();
            }
            ruler.tick(state.level, pos, side, visual);
        }
    }

    private List<Line> blockLines(Aim hit) {
        var p = hit.pos();
        var shape = hit.state().getShape(state.level,p);
        if (shape.isEmpty()) return List.of();
        var result = new ArrayList<Line>();
        int color = state.owner != null && state.owner.item().tool != Tool.BRUSH ? MalletGhost.BORDER : WorkshopOutline.PREVIEW;
        shape.forAllEdges((x,y,z,u,v,w) -> result.add(new Line(
                p.getX()+expand(x),p.getY()+expand(y),p.getZ()+expand(z),
                p.getX()+expand(u),p.getY()+expand(v),p.getZ()+expand(w),color)));
        return List.copyOf(result);
    }

    private double expand(double v) { return v + (v - .5) * (2 * OutlineEdges.PAD); }

    private List<Line> linesFor(Set<BlockPos> blocks) {
        if (blocks.isEmpty()) return List.of();
        if (blocks.size() == 1 && state.level != null) {
            var pos = blocks.iterator().next();
            var block = state.level.getBlockState(pos);
            if (!block.getShape(state.level,pos).isEmpty()) return blockLines(new Aim(pos,Direction.UP,block,false));
        }
        var result = new ArrayList<Line>();
        brushOutline.trace(result,blocks,WorkshopOutline.PREVIEW);
        return List.copyOf(result);
    }
}
