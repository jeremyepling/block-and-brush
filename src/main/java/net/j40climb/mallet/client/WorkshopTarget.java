package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** The renderer reads a completed immutable outline. Only the tick thread sends hover queries. */
public final class WorkshopTarget {
    public record Line(double x1, double y1, double z1, double x2, double y2, double z2, int color) {
        Line(double x1, double y1, double z1, double x2, double y2, double z2) {
            this(x1, y1, z1, x2, y2, z2, MalletGhost.CYAN);
        }
    }
    private record Aim(BlockPos pos, Direction side, BlockState state) {}
    private static ClientLevel level;
    private static MalletWheelInput.Context owner;
    private static Aim aim;
    private static List<Line> hover = List.of(), locked = List.of();
    private static long serial, pending;
    private static int age, delay;
    private static boolean requested;
    private static final MalletControls controls = new MalletControls();
    private static MalletPreview preview;
    private static List<MalletGhost.Face> faces = List.of();
    private static ItemStack material = ItemStack.EMPTY;
    private static Direction facing;
    private static boolean moving;
    private static final double PAD = .003;

    private WorkshopTarget() {}

    public static List<Line> lines() {
        Minecraft mc = Minecraft.getInstance();
        if (owner == null || level != mc.level || !owner.equals(MalletWheelInput.Context.capture(mc.player)))
            return List.of();
        var screen = MalletWheelInput.screen(mc);
        if (screen != null && !(screen instanceof BrushScreen)) return List.of();
        return locked.isEmpty() ? hover : locked;
    }

    private static void resetAim() {
        aim = null;
        pending = 0;
        hover = List.of();
        age = 0;
        requested = false;
        preview = null;
        faces = List.of();
        controls.reset();
    }

    public static void invalidateMallet() {
        if (owner != null && owner.item().tool == Tool.MALLET) {
            resetAim();
            delay = 0;
            moving = false;
        }
    }

    public static MalletPreview preview() {
        if (preview == null) return null;
        Minecraft mc = Minecraft.getInstance();
        return level == mc.level && owner.equals(MalletWheelInput.Context.capture(mc.player))
                && MalletWheelInput.screen(mc) == null ? preview : null;
    }

    public static List<MalletGhost.Face> faces() {
        return preview() == null ? List.of() : faces;
    }

    public static void receive(long id, MalletPreview value) {
        if (id == 0 || pending != id || aim == null || owner.item().tool != Tool.MALLET) return;
        pending = 0;
        if (!value.mode().equals("edit")) moving = false;
        if (value.equals(preview)) return;
        preview = value;
        var ghost = MalletGhost.build(value);
        hover = ghost.lines().isEmpty() ? blockLines(aim) : ghost.lines();
        faces = ghost.faces();
    }

    static boolean moving() { return moving; }

    private static boolean stillAiming() {
        if (preview() == null) return false;
        var hit = ToolTarget.pick(owner.player());
        return hit != null && aim.pos.equals(hit.getBlockPos()) && aim.side == hit.getDirection()
                && facing == owner.player().getDirection();
    }

    public static boolean toggleMove() {
        if (!stillAiming() || !preview.mode().equals("edit") || !MalletControls.adjustable(preview.shape()))
            return false;
        controls.reset();
        moving = !moving;
        return true;
    }

    public static boolean scroll(double delta) {
        if (preview == null) return false;
        //? if >=26.1 {
        Minecraft mc = Minecraft.getInstance();
        return scroll(delta, mc.hasShiftDown(), mc.hasControlDown(), mc.hasAltDown());
        //?} else {
        /*return scroll(delta, net.minecraft.client.gui.screens.Screen.hasShiftDown(),
                net.minecraft.client.gui.screens.Screen.hasControlDown(), net.minecraft.client.gui.screens.Screen.hasAltDown());
        *///?}
    }

    static boolean scroll(double delta, boolean shift, boolean control, boolean alt) {
        if (delta == 0 || !stillAiming()) return false;
        String axis = MalletControls.axis(preview.shape(), moving, shift, control, alt);
        if (axis.isEmpty()) return false;
        int steps = controls.steps(axis, delta);
        if (steps != 0) {
            age = 0;
            pending = ++serial;
            BrushNetwork.mallet(pending, aim.pos, aim.side, axis, steps);
        }
        return true;
    }

    public static void lock(List<BlockPos> blocks) {
        var mc = Minecraft.getInstance();
        resetAim();
        level = mc.level;
        owner = MalletWheelInput.Context.capture(mc.player);
        locked = linesFor(blocks);
    }

    public static void receive(long id, List<BlockPos> blocks) {
        if (pending != id || aim == null || !locked.isEmpty()) return;
        pending = 0;
        hover = blocks.size() > 1 ? linesFor(blocks) : blockLines(aim);
    }

    static void tick(Minecraft mc) {
        var next = MalletWheelInput.Context.capture(mc.player);
        if (next == null || !next.equals(owner) || mc.level != level) {
            level = mc.level;
            owner = next;
            locked = List.of();
            moving = false;
            resetAim();
        }
        if (owner == null || level == null || !locked.isEmpty()) return;
        if (delay > 0) delay--;
        var hit = ToolTarget.pick(mc.player);
        if (hit == null || MalletWheelInput.screen(mc) != null) {
            resetAim();
            return;
        }
        var pos = hit.getBlockPos();
        var current = new Aim(pos,hit.getDirection(),level.getBlockState(pos));
        boolean mallet = owner.item().tool == Tool.MALLET;
        var offhand = mc.player.getOffhandItem();
        if (!current.equals(aim) || mallet && (mc.player.getDirection() != facing || !ItemStack.matches(material, offhand))) {
            resetAim();
            aim = current;
            hover = blockLines(current);
            if (mallet) {
                material = offhand.copy();
                facing = mc.player.getDirection();
            }
        }
        // Wait for a stable pick. Retry a missed reply, and recheck stationary targets for world edits.
        age++;
        if (delay == 0 && age >= (!requested ? (mallet ? 1 : 2) : pending != 0 ? 7 : mallet ? 10 : 22)) {
            requested = true;
            if (pending == 0) pending = ++serial;
            delay = mallet ? 2 : 3;
            age = 0;
            if (mallet) BrushNetwork.mallet(pending,pos,current.side,"hover",0);
            else BrushNetwork.target("hover",pending,pos,current.side);
        }
    }

    private static List<Line> blockLines(Aim hit) {
        var p = hit.pos;
        var shape = hit.state.getShape(level,p);
        if (shape.isEmpty()) return List.of();
        var result = new ArrayList<Line>();
        shape.forAllEdges((x,y,z,u,v,w) -> result.add(new Line(
                p.getX()+expand(x),p.getY()+expand(y),p.getZ()+expand(z),
                p.getX()+expand(u),p.getY()+expand(v),p.getZ()+expand(w))));
        return List.copyOf(result);
    }

    private static double expand(double v) { return v + (v - .5) * (2 * PAD); }

    private static List<Line> linesFor(List<BlockPos> blocks) {
        if (blocks.isEmpty()) return List.of();
        if (blocks.size() == 1 && level != null) {
            var pos = blocks.getFirst();
            var state = level.getBlockState(pos);
            if (!state.getShape(level,pos).isEmpty()) return blockLines(new Aim(pos,Direction.UP,state));
        }
        var result = new ArrayList<Line>();
        trace(result,blocks,MalletGhost.CYAN);
        return List.copyOf(result);
    }

    static void trace(List<Line> result, Collection<BlockPos> blocks, int color) {
        if (blocks.isEmpty()) return;
        var points = new ArrayList<net.j40climb.mallet.edit.Plan.Point>(blocks.size());
        for (var p : blocks) points.add(new net.j40climb.mallet.edit.Plan.Point(p.getX(),p.getY(),p.getZ()));
        for (var edge : OutlineEdges.trace(points)) {
            int axis = edge.axis();
            double x = edge.start().x(), y = edge.start().y(), z = edge.start().z();
            double a = edge.offsetA() * PAD, b = edge.offsetB() * PAD;
            int n = edge.length();
            result.add(switch (axis) {
                case 0 -> new Line(x-PAD,y+a,z+b,x+n+PAD,y+a,z+b,color);
                case 1 -> new Line(x+b,y-PAD,z+a,x+b,y+n+PAD,z+a,color);
                default -> new Line(x+a,y+b,z-PAD,x+a,y+b,z+n+PAD,color);
            });
        }
    }
}
