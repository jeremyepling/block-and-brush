package net.j40climb.mallet.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.RectanglePlane;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.CirclePlanner;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Drag a rendered control on a pinned offer. The normal server request queue owns every change. */
final class DirectHandles {
    record Grip(String field, Vec3 point, Vec3 outward) {}
    private record Press(Grip grip, Vec3 eye, Vec3 up, boolean focused, MalletPreview original) {}
    private record Change(String field, int steps, ExtrudeStop restore) {}
    private final WorkshopSelection state;
    private final ArrayDeque<List<Change>> history = new ArrayDeque<>();
    private final WheelSteps wheel = new WheelSteps();
    private Object owner;
    private Press press;
    private boolean advanced;
    private boolean manual;
    private int sent, across;
    private MalletPreview generated;
    private List<Grip> grips = List.of();

    DirectHandles(WorkshopSelection state) { this.state = state; }

    void clear() {
        press = null;
        history.clear();
        advanced = false;
        owner = generated = null;
        grips = List.of();
        wheel.reset();
    }

    private boolean bound() {
        Object active = state.extruding() ? state.selection.surface() : state.anchor;
        if (active != owner) {
            clear();
            owner = active;
        }
        return active != null && (state.extruding() || state.adjusting() && state.shapeEditor() == null);
    }

    void advanced() {
        if (bound()) {
            advanced = true;
            history.clear();
        }
    }

    boolean grabbing() { return press != null; }
    boolean usingSettings() { return advanced; }

    private List<Grip> grips(MalletPreview p) {
        if (generated == p) return grips;
        generated = p;
        var result = new ArrayList<Grip>();
        if (p.mode().equals("circle") && !p.extension().isEmpty()) {
            var center = Vec3.atCenterOf(p.extension().getFirst());
            result.add(new Grip("center",center,MalletArrows.UP));
            for (var axis : Direction.Plane.HORIZONTAL) {
                var dir = MalletArrows.vector(axis);
                result.add(new Grip("radius",center.add(dir.scale(p.width())),dir));
            }
        } else if (p.mode().equals("extrude") && !p.selected().isEmpty() && !p.arrows().isEmpty()) {
            var arrow = p.arrows().entrySet().iterator().next();
            var axis = MalletArrows.vector(arrow.getValue());
            var base = Vec3.atCenterOf(arrow.getKey()).add(axis.scale(.5));
            result.add(new Grip("height",base.add(axis.scale(p.stop().manualDistance() ? Math.max(0,p.height()) : 0)),axis));
        } else if (!p.footprint().isEmpty() && (p.mode().equals("move") || p.roof() != null)) {
            var first = p.footprint().getFirst();
            int x0=first.getX(),y0=first.getY(),z0=first.getZ(),x1=x0,y1=y0,z1=z0;
            for (var point : p.footprint()) {
                x0=Math.min(x0,point.getX()); x1=Math.max(x1,point.getX());
                y0=Math.min(y0,point.getY()); y1=Math.max(y1,point.getY());
                z0=Math.min(z0,point.getZ()); z1=Math.max(z1,point.getZ());
            }
            BlockPos low = new BlockPos(x0,y0,z0), high = new BlockPos(x1,y1,z1);
            var box = new net.j40climb.mallet.CubeFrame(low,high);
            var center = Vec3.atCenterOf(low).add(Vec3.atCenterOf(high)).scale(.5);
            if (p.mode().equals("move")) {
                for (Direction face : Direction.values()) {
                    var dir = MalletArrows.vector(face);
                    result.add(new Grip("move"+face.getAxis().name(),center.add(dir.scale(box.size(face.getAxis())*.5)),dir));
                }
            } else {
                var ridge = new Vec3(center.x,high.getY()+1,center.z);
                result.add(new Grip(p.rise()==0 ? "elevation" : "rise",ridge,MalletArrows.UP));
                for (var face : Direction.Plane.HORIZONTAL) {
                    var dir = MalletArrows.vector(face);
                    var edge = new Vec3(center.x,low.getY()+.5,center.z).add(dir.scale(box.size(face.getAxis())*.5));
                    result.add(new Grip("overhang",edge,dir));
                }
                if (p.mode().equals("roof") && p.extension().size()==2) {
                    var end = p.extension().getLast();
                    var axis = p.facing().getAxis();
                    var side = Direction.fromAxisAndDirection(axis,end.get(axis) >= p.extension().getFirst().get(axis)
                            ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
                    var dir = MalletArrows.vector(side);
                    result.add(new Grip("end"+axis.name(),ridge.add(dir.scale(box.size(axis)*.5)),dir));
                }
            }
        }
        return grips = List.copyOf(result);
    }

    private Grip pick(Minecraft mc) {
        if (!bound()) return null;
        if (press != null) return press.grip();
        var p = state.view.visual;
        if (p == null) return null;
        var eye = mc.player.getEyePosition();
        var look = ToolTarget.look(mc.player).normalize();
        Grip best = null;
        double nearest = ToolTarget.REACH;
        for (var grip : grips(p)) {
            var delta = grip.point().subtract(eye);
            double t = delta.dot(look);
            if (t>0 && t<nearest && delta.subtract(look.scale(t)).lengthSqr() <= .23) {
                best = grip;
                nearest = t;
            } else if (!planar(grip) && t>0 && t<nearest) {
                // A visible arrow is itself a handle. Do not lose it on the way to the tip.
                var along = grip.outward().subtract(look.scale(grip.outward().dot(look)));
                var miss = delta.subtract(look.scale(t));
                if (along.lengthSqr() > .001 && miss.add(along.scale(Math.clamp(-miss.dot(along)/along.lengthSqr(),0,1)))
                        .lengthSqr()<.035) {
                    best = grip;
                    nearest = t;
                }
            }
        }
        if (best != null || grips.isEmpty()) return best;
        var end = eye.add(look.scale(ToolTarget.REACH));
        if (p.mode().equals("extrude")) {
            var handle = grips.getFirst();
            var normal = p.arrows().values().iterator().next();
            int distance = p.stop().manualDistance() ? Math.max(0,p.height()) : 0;
            for (var pos : p.selected()) {
                var hit = new AABB(pos.relative(normal,distance)).clip(eye,end);
                if (hit.isPresent()) return new Grip("height",hit.get(),handle.outward());
            }
        } else if (p.mode().equals("circle")) {
            var center = grips.getFirst().point();
            for (var pos : p.footprint()) {
                var hit = new AABB(pos).clip(eye,end);
                if (hit.isPresent()) return new Grip("radius",hit.get(),Vec3.atCenterOf(pos).subtract(center).normalize());
            }
        } else if (p.mode().equals("move")) {
            for (var pos : p.footprint()) {
                var hit = new AABB(pos).clip(eye,end);
                if (hit.isPresent()) return new Grip("body",hit.get(),MalletArrows.UP);
            }
        }
        return null;
    }

    boolean attack(Minecraft mc) {
        var grip = pick(mc);
        if (grip == null) return false;
        if (!mc.options.keyAttack.isDown() || !state.previewReady()) return true;
        boolean redraw = advanced;
        advanced = manual = false;
        if (redraw) state.view.refreshGhost();
        sent = across = 0;
        var eye = mc.player.getEyePosition();
        var delta = grip.point().subtract(eye);
        var look = ToolTarget.look(mc.player).normalize();
        // Preserve the exact mouse offset inside a grip, even near the edge of its hit area.
        grip = new Grip(grip.field(),eye.add(look.scale(delta.dot(look))),grip.outward());
        press = new Press(grip,eye,
                mc.player.calculateViewVector(mc.player.getXRot()-90,mc.player.getYRot()),
                mc.isWindowActive(),state.preview);
        return true;
    }

    static double travel(Vec3 axis, Vec3 point, Vec3 startEye, Vec3 eye, Vec3 look, Vec3 up) {
        var ray = look.normalize();
        var depth = RectanglePlane.towardEye(point.subtract(startEye));
        var normal = depth.getAxis();
        if (Math.abs(ray.get(normal)) < 1e-5) return Double.NaN;
        double t = (point.get(normal)-eye.get(normal))/ray.get(normal);
        if (t<=0 || t>ToolTarget.REACH) return Double.NaN;
        var delta = eye.add(ray.scale(t)).subtract(point);
        return Math.abs(axis.get(normal))>.98 ? -delta.dot(up)*axis.dot(MalletArrows.vector(depth)) : delta.dot(axis);
    }

    private boolean planar(Grip g) { return g.field().equals("center") || g.field().equals("body"); }

    private String field(Grip g, boolean second) {
        if (g.field().equals("center")) return second ? "circleZ" : "circleX";
        if (g.field().equals("body")) {
            var depth = RectanglePlane.towardEye(g.point().subtract(press.eye())).getAxis();
            return second ? depth == Axis.Y ? "moveZ" : "moveY" : depth == Axis.X ? "moveZ" : "moveX";
        }
        return g.field();
    }

    private int sign(Grip grip) {
        if (!grip.field().startsWith("move") && !grip.field().startsWith("end")) return 1;
        var v = grip.outward();
        return (int)(v.x+v.y+v.z);
    }

    private void drag(Minecraft mc, boolean second) {
        var g = press.grip();
        String name = field(g,second);
        Vec3 direction = planar(g) ? switch (name.charAt(name.length()-1)) {
            case 'X' -> new Vec3(1,0,0);
            case 'Y' -> MalletArrows.UP;
            default -> new Vec3(0,0,1);
        } : g.outward();
        var ray = ToolTarget.look(mc.player);
        var eye = mc.player.getEyePosition();
        double amount = travel(direction,g.point(),press.eye(),eye,ray,press.up());
        if (!Double.isFinite(amount)) return;
        int before = second ? across : sent;
        int next = Math.clamp(Math.round(amount)*sign(g),-30,30);
        var p = press.original();
        next = bounded(p,name,next);
        if (before == next) return;
        boolean switchStop = !manual && name.equals("height") && !p.stop().manualDistance();
        send(name,next-before,switchStop);
        manual |= switchStop;
        if (second) across = next; else sent = next;
    }

    void tick(Minecraft mc) {
        if (!bound() || press == null) return;
        if (press.focused() && !mc.isWindowActive()) { back(); return; }
        drag(mc,false);
        if (planar(press.grip())) drag(mc,true);
        if (!mc.options.keyAttack.isDown()) {
            var undo = inverse();
            if (!undo.isEmpty()) remember(undo);
            press = null;
        }
    }

    private List<Change> inverse() {
        var result = new ArrayList<Change>();
        var g = press.grip();
        if (sent != 0 || manual) result.add(new Change(field(g,false),-sent,g.field().equals("height") ? press.original().stop() : null));
        if (across != 0) result.add(new Change(field(g,true),-across,null));
        return result;
    }

    private void remember(List<Change> inverse) {
        if (history.size()==128) history.removeFirst();
        history.addLast(inverse);
    }

    private void send(String field,int count,boolean manual) {
        if (manual) state.controls.manual(ExtrudeStop.MANUAL);
        if (count != 0) state.controls.translate(field,count);
        state.withdraw();
        state.queries.expedite();
    }

    boolean back() {
        if (!bound() || press == null && history.isEmpty()) return false;
        var undo = press != null ? inverse() : history.removeLast();
        press = null;
        for (var change : undo) {
            send(change.field(),change.steps(),change.field().equals("height"));
            if (change.restore()!=null) state.controls.manual(change.restore());
        }
        return true;
    }

    private int bounded(MalletPreview p,String field,int delta) {
        return switch (field) {
            case "radius" -> limit(p.width(),delta,1,CirclePlanner.MAX_RADIUS);
            case "circleX","endX" -> limit(p.moveX(),delta,-30,30);
            case "circleZ","endZ" -> limit(p.moveZ(),delta,-30,30);
            case "overhang" -> limit(p.roof().overhang(),delta,0,(int)Math.sqrt(Plan.MAX_CELLS/Math.PI));
            case "rise" -> limit(p.roof().rise(),delta,1,Plan.MAX_HEIGHT-1);
            case "elevation" -> limit(p.roof().elevation(),delta,1-Plan.MAX_HEIGHT,Plan.MAX_HEIGHT-1);
            case "height" -> limit(p.height(),delta,-state.level.getHeight(),state.level.getHeight());
            default -> delta;
        };
    }

    static int limit(int current,int delta,int min,int max) {
        return Math.clamp((long)current+delta,min,max)-current;
    }

    boolean scroll(Minecraft mc,double delta) {
        if (!bound()) return false;
        if (grabbing()) return true;
        var p = state.view.visual;
        if (p==null) return false;
        if (mc.options.keyShift.isDown()) {
            if (p.roof()!=null || p.mode().equals("move")) {
                String name = p.roof()!=null ? "style" : "turn";
                int n = wheel.steps(name,delta);
                if (n!=0) {
                    history.clear();
                    send(name,n,false);
                }
                return true;
            }
            if (state.extruding()) {
                int n = wheel.steps("stop",delta);
                if (n!=0) {
                    var stops = ExtrudeStop.choices();
                    if (state.controls.adjusting()) return true;
                    remember(List.of(new Change("stop",0,p.stop())));
                    state.controls.manual(stops.get(Math.floorMod(stops.indexOf(p.stop())+n,stops.size())));
                    state.withdraw();
                }
                return true;
            }
        }
        if (advanced) return false;
        var grip = pick(mc);
        if (grip==null || planar(grip)) return false;
        if (state.controls.adjusting()) return true;
        int n = bounded(p,grip.field(),wheel.steps(grip.field(),delta)*sign(grip));
        if (n==0) return true;
        boolean extrude = grip.field().equals("height");
        send(grip.field(),n,extrude && !p.stop().manualDistance());
        remember(List.of(new Change(grip.field(),-n,extrude ? p.stop() : null)));
        return true;
    }

    ShapeEditor.Hint hint(Minecraft mc) {
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson() || mc.options.keyAttack.isUnbound()) return null;
        var grip = pick(mc);
        if (grip==null) return null;
        var dir = grip.outward();
        var right = mc.player.calculateViewVector(0,mc.player.getYRot()+90);
        var up = mc.player.calculateViewVector(mc.player.getXRot()-90,mc.player.getYRot());
        boolean depth = Math.abs(dir.dot(ToolTarget.look(mc.player)))>.8;
        return new ShapeEditor.Hint(depth ? 2 : RectangleCursor.direction(dir.dot(right),-dir.dot(up)),
                planar(grip) ? "drag_move" : depth && dir.dot(ToolTarget.look(mc.player)) < 0 ? "pull_face" : "drag_face",grabbing());
    }

    List<Line> lines(Minecraft mc,List<Line> base) {
        if (!bound() || base.isEmpty() || state.view.visual==null) return base;
        var options = grips(state.view.visual);
        if (options.isEmpty()) return base;
        var hot = pick(mc);
        var lines = new ArrayList<>(base);
        for (var g : options) {
            boolean active = hot != null && g.field().equals(hot.field())
                    && (g.field().equals("height") || g.outward().dot(hot.outward())>.7);
            int color = active ? grabbing() ? MalletArrows.GRAB : MalletArrows.GOLD : MalletArrows.IDLE;
            Vec3 a = g.outward().cross(Math.abs(g.outward().y)>.95 ? new Vec3(1,0,0) : MalletArrows.UP).normalize().scale(.14);
            Vec3 b = a.cross(g.outward());
            for (int sign=-1;sign<=1;sign+=2) {
                var edge = g.point().add(a.scale(sign));
                MalletArrows.stroke(lines,edge.add(b),edge.subtract(b),color);
                edge = g.point().add(b.scale(sign));
                MalletArrows.stroke(lines,edge.add(a),edge.subtract(a),color);
            }
            if ((active && !advanced || g.field().equals("height")) && !planar(g))
                MalletArrows.arrow(lines,g.point(),g.outward(),color);
        }
        return lines;
    }
}
