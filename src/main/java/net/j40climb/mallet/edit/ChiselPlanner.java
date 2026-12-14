package net.j40climb.mallet.edit;

import java.util.*;
import static net.j40climb.mallet.edit.ChiselSettings.*;
import static net.j40climb.mallet.edit.Plan.*;

/** Pure geometry. Trail heights are hints for terrain projection, never world reads. */
public final class ChiselPlanner {
    private ChiselPlanner() {}

    public enum Band { CENTER, INTERIOR, EDGE }
    public record Voxel(Point point, String axis, Band band, Profile section) {
        public Voxel(Point point, String axis, Band band) { this(point,axis,band,Profile.SOLID); }
    }

    public static List<Voxel> plan(ChiselSettings s, List<Point> points) {
        if (points.isEmpty() || points.size() > MAX_POINTS)
            throw new IllegalStateException("Choose 1 to " + MAX_POINTS + " points");
        var output = new Output(s.profile() == Profile.TAPERED);
        switch (s.mode()) {
            case FORM -> {
                if (points.size() != 1) throw new IllegalStateException("Choose one form center");
                form(output,s,points.getFirst());
            }
            case FOLIAGE -> {
                for (Point center : new LinkedHashSet<>(points)) foliage(output,s,center);
            }
            case BRANCH, TRAIL -> route(output,s,points);
        }
        return List.copyOf(output.cells.values());
    }

    private static final class Output {
        final Map<Point,Voxel> cells = new LinkedHashMap<>();
        private final Map<Point,Double> nearest = new HashMap<>();
        // Bound overlapping stamps and sparse candidates independently of the number of changed blocks.
        private int remaining = 64 * MAX_CELLS;
        private final boolean tapered;

        Output(boolean tapered) { this.tapered = tapered; }

        void reserve(int count) {
            if (count > remaining) throw new IllegalStateException("Choose a smaller shape or shorter route");
            remaining -= count;
        }

        void add(Point p, String axis) {
            cells.putIfAbsent(p,new Voxel(p,axis,Band.CENTER));
            checkSize(cells.size());
        }

        void branch(Point p, String axis, Profile section, double distance) {
            // Keep the original first-stamp axes on uniform branches. On a tapered branch a wide
            // stamp can reach several steps ahead, so use the closest center for each section.
            if (!tapered) cells.putIfAbsent(p,new Voxel(p,axis,Band.CENTER,section));
            else if (distance < nearest.getOrDefault(p,Double.POSITIVE_INFINITY)) {
                cells.put(p,new Voxel(p,axis,Band.CENTER,section));
                nearest.put(p,distance);
            }
            checkSize(cells.size());
        }

        // Vanilla walls and fences don't attach sideways. A full block joins both.
        // Keep the fence tip even on a three-cell twig. Vertical joins need no spacer.
        void joinSections(Point tip) {
            for (var fence : cells.values()) {
                if (fence.section() != Profile.FENCE) continue;
                Point p = fence.point();
                for (var q : List.of(p.offset(1,0,0),p.offset(-1,0,0),p.offset(0,0,1),p.offset(0,0,-1))) {
                    var wall = cells.get(q);
                    if (wall == null || wall.section() != Profile.WALL) continue;
                    var joint = p.equals(tip) ? wall : fence;
                    cells.put(joint.point(),new Voxel(joint.point(),joint.axis(),Band.CENTER));
                    if (joint == fence) break;
                }
            }
        }

        void trail(Point p, Band band, double distance) {
            Point column = new Point(p.x(),0,p.z());
            Voxel current = cells.get(column);
            // Prefer the center at bends and crossings. Within a band, project the closest
            // sample's height so the outside lane of a slope doesn't lag behind its center.
            if (current == null || current.band().ordinal() > band.ordinal()
                    || current.band() == band && distance < nearest.get(column)) {
                cells.put(column,new Voxel(p,"y",band));
                nearest.put(column,distance);
            }
            checkSize(cells.size());
        }
    }

    private static Random shapeRandom(Point center, int seed) {
        return new Random(Double.doubleToLongBits(Noise.random(center,seed)));
    }

    /** Intersect a box with four leaning corner cuts and a set of tilted upper and lower faces. */
    private record Plane(double x, double y, double z, double limit) {
        boolean clips(double u, double height, double v) {
            return x*u + y*height + z*v > limit;
        }
    }

    private static List<Plane> facets(Point center, int seed, double rough) {
        var random = shapeRandom(center,seed);
        var planes = new ArrayList<Plane>(12);
        for (int x : List.of(-1,1)) for (int z : List.of(-1,1)) {
            double tilt = random.nextDouble(-.3,.3) * (1 + rough);
            planes.add(new Plane(x,tilt,z * random.nextDouble(.75,1.25),
                    random.nextDouble(1.15,1.65) - .25 * rough));
            for (int y : List.of(-1,1)) {
                planes.add(new Plane(x * random.nextDouble(.15,.75),y,z * random.nextDouble(.15,.75),
                        random.nextDouble(.95,1.35) - .15 * rough));
            }
        }
        return planes;
    }

    private static boolean insideRock(List<Plane> planes, double u, double height, double v) {
        for (Plane plane : planes) if (plane.clips(u,height,v)) return false;
        return true;
    }

    /** Three uneven tufts around the pin. Variation blends a smooth oval into their union. */
    private record Tuft(double x, double y, double z, double radius) {
        double distance(double u, double height, double v) {
            double dx = x-u, dy = y-height, dz = z-v;
            return (dx*dx + dy*dy + dz*dz) / (radius*radius);
        }
    }

    private static void foliage(Output out, ChiselSettings s, Point center) {
        int w = s.width(), h = s.height(), d = s.depth();
        out.reserve(w*h*d);
        if (s.density() == 0) return;
        var random = shapeRandom(center,s.seed());
        double start = random.nextDouble(2*Math.PI);
        var tufts = new Tuft[3];
        for (int i = 0; i < tufts.length; i++) {
            double angle = start + i * 2*Math.PI/tufts.length + random.nextDouble(-.45,.45);
            double reach = random.nextDouble(.4,.7);
            tufts[i] = new Tuft(reach * Math.cos(angle),random.nextDouble(-.4,.4),
                    reach * Math.sin(angle),random.nextDouble(.55,.85));
        }
        double rough = s.irregularity() / 100.0;
        var available = new HashSet<Point>();
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            double u = (2.0*x + 1 - w) / w, v = (2.0*z + 1 - d) / d;
            double radial = u*u + v*v;
            // On an even, narrow brush the pin sits half a block from the middle.
            // Keep the central columns anchored even at full droop.
            boolean middle = Math.abs(2*x+1-w) <= 1 && Math.abs(2*z+1-d) <= 1;
            int drop = middle ? 0 : (int) Math.round(Math.min(1,radial) * h * s.droop() / 100.0);
            for (int y = 0; y < h; y++) {
                double height = (2.0*y + 1 - h) / h;
                double oval = radial + height*height;
                double tuft = Double.POSITIVE_INFINITY;
                for (Tuft t : tufts) tuft = Math.min(tuft,t.distance(u,height,v));
                if (oval * (1-rough) + tuft * rough <= 1.0000001)
                    available.add(offset(center,x-(w-1)/2,y-(h-1)/2-drop,z-(d-1)/2));
            }
        }

        // Grow in a fixed order from the pin. Density extends the same connected cluster, leaving
        // gaps in both the interior and the outline where the patch noise is high.
        record Bud(Point point, double score) {}
        var fringe = new PriorityQueue<>(Comparator.comparingDouble(Bud::score)
                .thenComparingInt(b -> b.point().x()).thenComparingInt(b -> b.point().y())
                .thenComparingInt(b -> b.point().z()));
        available.remove(center);
        fringe.add(new Bud(center,0));
        int count = (int) Math.ceil((available.size()+1) * s.density() / 100.0);
        int scale = Math.max(2,Math.max(w,d)/5);
        while (count-- > 0 && !fringe.isEmpty()) {
            Point p = fringe.remove().point();
            out.add(p,"y");
            for (int sign : List.of(-1,1)) {
                for (Point q : List.of(p.offset(sign,0,0),p.offset(0,sign,0),p.offset(0,0,sign))) {
                    if (available.remove(q)) {
                        double score = Noise.field(q,s.seed()+11L,scale) + Noise.random(q,s.seed()+17L);
                        fringe.add(new Bud(q,score));
                    }
                }
            }
        }
    }

    /** Rotate the sample back to the shape's local axes. Even sizes straddle the positive half block. */
    private static void form(Output out, ChiselSettings s, Point center) {
        Form shape = s.form();
        int w = s.width(), h = shape == Form.SPHERE ? w : s.height(), d = shape == Form.SPHERE ? w : s.depth();
        int rotation = shape == Form.SPHERE ? 0 : s.rotation();
        double angle = Math.toRadians(rotation);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        // Align half-block centers with the nearest quarter turn, including narrow mixed-parity shapes.
        boolean swapped = (rotation + 45) / 90 % 2 == 1;
        double shiftX = (swapped ? d : w) % 2 == 0 ? .5 : 0;
        double shiftZ = (swapped ? w : d) % 2 == 0 ? .5 : 0;
        int rx = (int) Math.ceil((Math.abs(w * cos) + Math.abs(d * sin)) / 2);
        int rz = (int) Math.ceil((Math.abs(w * sin) + Math.abs(d * cos)) / 2);
        int row = 2 * rx + 1, layer = row * (2 * rz + 1);
        out.reserve(layer * h);
        // A padded mask lets hollow forms keep exactly the exposed blocks, including caps and noisy edges.
        boolean[] mask = s.hollow() ? new boolean[layer * (h + 2)] : null;
        double rough = s.irregularity() / 100.0;
        List<Plane> planes = shape == Form.IRREGULAR ? facets(center,s.seed(),rough) : List.of();
        int bottom = -(h - 1) / 2;
        for (int z = -rz; z <= rz; z++) for (int x = -rx; x <= rx; x++) {
            double dx = x - shiftX, dz = z - shiftZ;
            double u = (cos * dx + sin * dz) * 2 / w, v = (cos * dz - sin * dx) * 2 / d;
            double radial = u * u + v * v;
            if (shape == Form.IRREGULAR) {
                if (Math.max(Math.abs(u),Math.abs(v)) > 1.0000001) continue;
            } else if (radial > 1.0000001) continue;
            // Chip the same patch of the rock through a whole column so cuts cannot
            // leave floating layers. Sample in local coordinates so chips rotate with the form.
            double chip = 0;
            if (shape == Form.IRREGULAR && rough > 0) {
                var local = center.offset((int)Math.round(u*w*.5),0,(int)Math.round(v*d*.5));
                int scale = Math.max(2, Math.min(w,d)/3);
                chip = rough * (.85 * (Noise.field(local,s.seed()+41L,scale) - .4)
                        + .5 * u - .16 * v);
            }
            for (int y = 0; y < h; y++) {
                double vertical = (2.0 * y + 1 - h) / h;
                if (shape == Form.IRREGULAR && !insideRock(planes,u,vertical + chip,v + .24 * rough * u)) continue;
                double distance = switch (shape) {
                    case IRREGULAR -> 0; // The planes already account for variation.
                    case CYLINDER -> radial;
                    case CONE -> radial / Math.pow(1 - (double) y / h,2);
                    default -> radial + vertical * vertical;
                };
                boolean tip = shape == Form.CONE && Math.abs(dx) <= .5 && Math.abs(dz) <= .5;
                if (distance > 1.0000001 && !tip) continue;
                Point p = offset(center,x,y + bottom,z);
                if (rough > 0 && !tip && distance > .5 &&
                        distance > 1 - rough * .5 * Noise.field(p,s.seed(),Math.max(2,w / 4))) continue;
                if (mask == null) out.add(p,"y");
                else mask[(y + 1) * layer + (z + rz) * row + x + rx] = true;
            }
        }
        if (mask == null) return;
        for (int i = layer; i < mask.length - layer; i++) {
            if (!mask[i]) continue;
            int x = i % row - rx, z = i % layer / row - rz;
            if (Math.abs(x) == rx || Math.abs(z) == rz || !mask[i-1] || !mask[i+1]
                    || !mask[i-row] || !mask[i+row] || !mask[i-layer] || !mask[i+layer])
                out.add(offset(center,x,i / layer - 1 + bottom,z),"y");
        }
    }

    private static Point offset(Point p, int dx, int dy, int dz) {
        try {
            return new Point(Math.addExact(p.x(),dx),Math.addExact(p.y(),dy),Math.addExact(p.z(),dz));
        } catch (ArithmeticException ex) {
            throw new IllegalStateException("Shape outside world bounds");
        }
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(Math.hypot((double) b.x()-a.x(),(double) b.z()-a.z()),(double) b.y()-a.y());
    }

    private record BranchStep(Point point, String axis, double widthProgress, boolean bridge) {}

    /** Sample a cardinal spline through the pins. Taper by distance so adding a nearby pin is local. */
    private static void route(Output out, ChiselSettings s, List<Point> points) {
        boolean trail = s.mode() == Mode.TRAIL;
        double total = 0;
        for (int i = 1; i < points.size(); i++) total += distance(points.get(i-1),points.get(i));
        if (total == 0) throw new IllegalStateException("Choose another point");
        if (total > MAX_CELLS) throw new IllegalStateException("Route too long");
        var strand = new ArrayList<BranchStep>();
        double travelled = 0;
        Point previous = null;
        for (int i = 1; i < points.size(); i++) {
            Point a = points.get(i-1), b = points.get(i);
            double length = distance(a,b);
            if (length == 0) continue;
            Point before = points.get(Math.max(0,i-2)), after = points.get(Math.min(points.size()-1,i+1));
            double ease = s.curvature() / 100.0;
            int steps = (int) Math.ceil(3 * length);
            for (int j = 0; j <= steps; j++) {
                double t = j / (double) steps;
                double left = t * (1-t) * (1-t) * ease * length / Math.max(length,distance(before,b));
                double right = -t * t * (1-t) * ease * length / Math.max(length,distance(a,after));
                double along = t + ease * t * (1-t) * (2*t-1);
                double x = interpolate(before.x(),a.x(),b.x(),after.x(),left,right,along);
                double y = interpolate(before.y(),a.y(),b.y(),after.y(),left,right,along);
                double z = interpolate(before.z(),a.z(),b.z(),after.z(),left,right,along);
                if (!trail && points.size() == 2) {
                    // A two-pin branch can bow even before an intermediate bend is pinned.
                    double bow = t * (1-t) * ease * length * .55;
                    if (Math.abs(b.y() - a.y()) > length * .8) x += bow;
                    else y += bow;
                }
                Point p = new Point(rounded(x),rounded(y),rounded(z));
                if (p.equals(previous)) continue;
                Point from = previous == null ? a : previous;
                // Bridge simultaneous grid crossings, including diagonal one-block twigs.
                while (!from.equals(p)) {
                    int dx = Integer.compare(p.x(),from.x()), dy = Integer.compare(p.y(),from.y());
                    int dz = Integer.compare(p.z(),from.z());
                    from = dx != 0 ? from.offset(dx,0,0) : dy != 0 ? from.offset(0,dy,0) : from.offset(0,0,dz);
                    if (!from.equals(p) && !trail)
                        strand.add(new BranchStep(from,dx != 0 ? "x" : dy != 0 ? "y" : "z",0,true));
                    if (!from.equals(p) && trail) out.trail(from,Band.CENTER,Double.POSITIVE_INFINITY);
                }
                double progress = (travelled + t * length) / total;
                if (trail) trail(out,s,p,a,b,x,z);
                else {
                    int dx = Math.abs(b.x()-a.x()), dy = Math.abs(b.y()-a.y()), dz = Math.abs(b.z()-a.z());
                    String axis = dy >= dx && dy >= dz ? "y" : dx >= dz ? "x" : "z";
                    strand.add(new BranchStep(p,axis,progress,false));
                }
                previous = p;
            }
            travelled += length;
        }
        // Each face-connected step is one block along the actual strand, including diagonal bridges.
        // Measure before expanding width, deduplicating bends or skipping occupied blocks.
        for (int i = 0; i < strand.size(); i++) {
            var step = strand.get(i);
            var section = s.profile();
            if (section == Profile.TAPERED) {
                double progress = i / (double) (strand.size()-1);
                section = progress < 1.0 / 3 ? Profile.SOLID : progress < 2.0 / 3 ? Profile.WALL : Profile.FENCE;
            }
            if (step.bridge()) out.branch(step.point(),step.axis(),section,0);
            else branch(out,s,step,section);
        }
        if (s.profile() == Profile.TAPERED) out.joinSections(points.getLast());
    }

    private static double interpolate(int before, int a, int b, int after, double left, double right, double along) {
        return a + along * (b - (double) a) + left * (b - (double) before) + right * (after - (double) a);
    }

    private static int rounded(double value) {
        long result = Math.round(value);
        if (result < Integer.MIN_VALUE || result > Integer.MAX_VALUE)
            throw new IllegalStateException("Route outside world bounds");
        return (int) result;
    }

    private static void branch(Output out, ChiselSettings s, BranchStep step, Profile section) {
        Point p = step.point();
        String axis = step.axis();
        double taper = Math.pow(step.widthProgress(),Math.pow(2,(50 - s.taper()) / 50.0));
        double size = s.width() + (s.endWidth() - s.width()) * taper;
        if (size > 1 && s.irregularity() > 0)
            size += (Noise.field(p,s.seed(),3) - .5) * s.irregularity() / 100.0 * Math.max(2,size * .55);
        int width = Math.clamp(Math.round(size),1,MAX_DIMENSION);
        int radius = width / 2;
        double shift = width % 2 == 0 ? .5 : 0;
        out.reserve((2*radius+1) * (2*radius+1) * (2*radius+1));
        for (int x = -radius; x <= radius; x++) for (int y = -radius; y <= radius; y++)
            for (int z = -radius; z <= radius; z++) {
                double u = x - (axis.equals("x") ? 0 : shift);
                double v = y - (axis.equals("y") ? 0 : shift);
                double w = z - (axis.equals("z") ? 0 : shift);
                if (u*u + v*v + w*w <= width * width / 4.0)
                    out.branch(offset(p,x,y,z),axis,section,x*x + y*y + z*z);
            }
    }

    private static void trail(Output out, ChiselSettings s, Point p, Point a, Point b, double cx, double cz) {
        double radius = s.width() / 2.0;
        double variation = s.width() == 1 ? 0 : s.irregularity() / 100.0 * Math.min(3,radius);
        int bound = (int) Math.ceil(radius + variation);
        out.reserve((2*bound+1) * (2*bound+1));
        boolean eastWest = Math.abs(b.x()-a.x()) >= Math.abs(b.z()-a.z());
        double shift = s.width() % 2 == 0 ? .5 : 0;
        for (int x = -bound; x <= bound; x++) for (int z = -bound; z <= bound; z++) {
            double distance = Math.hypot(x - (eastWest ? 0 : shift),z - (eastWest ? shift : 0));
            if (distance > radius + variation) continue;
            Point q = offset(p,x,0,z);
            double edge = radius;
            if (variation > 0) edge += variation * (2 * Noise.random(new Point(q.x(),0,q.z()),s.seed()) - 1);
            double proximity = Math.hypot(q.x()-cx,q.z()-cz);
            if (distance <= .5) out.trail(q,Band.CENTER,proximity);
            else if (distance < edge) out.trail(q,distance < radius - 1 ? Band.INTERIOR : Band.EDGE,proximity);
        }
    }
}
