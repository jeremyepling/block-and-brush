package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** The renderer reads a completed immutable outline. Only the tick thread sends hover queries. */
public final class WorkshopTarget {
    public record Line(double x1, double y1, double z1, double x2, double y2, double z2) {}
    private record Aim(BlockPos pos, Direction side, BlockState state) {}
    private static ClientLevel level;
    private static MalletWheelInput.Context owner;
    private static Aim aim;
    private static List<Line> hover = List.of(), locked = List.of();
    private static long serial, pending;
    private static int age, delay;
    private static boolean requested;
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
        if (!current.equals(aim)) {
            resetAim();
            aim = current;
            hover = blockLines(current);
        }
        if (owner.item().tool != Tool.BRUSH) return;
        // Wait for a stable pick. Retry a missed reply, and recheck stationary targets for world edits.
        age++;
        if (delay == 0 && age >= (!requested ? 2 : pending != 0 ? 7 : 22)) {
            requested = true;
            if (pending == 0) pending = ++serial;
            delay = 3;
            age = 0;
            BrushNetwork.target("hover",pending,pos,current.side);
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
        var points = new ArrayList<net.j40climb.mallet.edit.Plan.Point>(blocks.size());
        for (var p : blocks) points.add(new net.j40climb.mallet.edit.Plan.Point(p.getX(),p.getY(),p.getZ()));
        var result = new ArrayList<Line>();
        for (var edge : OutlineEdges.trace(points)) {
            int axis = edge.axis();
            double x = edge.start().x(), y = edge.start().y(), z = edge.start().z();
            double a = edge.offsetA() * PAD, b = edge.offsetB() * PAD;
            int n = edge.length();
            result.add(switch (axis) {
                case 0 -> new Line(x-PAD,y+a,z+b,x+n+PAD,y+a,z+b);
                case 1 -> new Line(x+b,y-PAD,z+a,x+b,y+n+PAD,z+a);
                default -> new Line(x+a,y+b,z-PAD,x+a,y+b,z+n+PAD);
            });
        }
        return List.copyOf(result);
    }
}
