package net.j40climb.mallet.edit;

import java.util.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.j40climb.mallet.Tool.Tier;
import static net.j40climb.mallet.edit.Plan.*;

/** Pure Mallet plan shared by aiming, placement and edits to remembered pieces. */
public final class MalletPlanner {
    private MalletPlanner() {}
    // Largest distance between two packed BlockPos coordinates on each axis.
    private static final int HORIZONTAL_SPAN = (1 << 26) - 1;
    private static final int VERTICAL_SPAN = MAX_HEIGHT - 1;

    /** Zero dimensions inherit the tier preset, or the existing geometry when editing. */
    public record Settings(int width, int height, int length, int rise, int moveX, int moveY, int moveZ) {
        public static final Settings DEFAULT = new Settings(0,0,0,0,0,0,0);

        private Settings resolve(Settings base) {
            int w = width == 0 ? base.width : width;
            int r = rise == 0 ? Math.min(base.rise, (w - 1) / 2) : rise;
            return new Settings(w, height == 0 ? base.height : height, length == 0 ? base.length : length,
                    r, moveX,moveY,moveZ);
        }

        /** Placement keeps its signed distance from the aimed block when the player turns. */
        public Settings reorient(int oldX, int oldZ, int dx, int dz) {
            int forward = moveX * oldX + moveZ * oldZ;
            return new Settings(width,height,length,rise,dx * forward,0,dz * forward);
        }

        public Settings withoutMove() {
            return new Settings(width,height,length,rise,0,0,0);
        }

        private boolean fits(String shape, Tier tier) {
            if (width < 1 || width > MAX_CELLS || height < 1 || height > MAX_HEIGHT
                    || length < 1 || length > MAX_CELLS || (long) width * height * length > MAX_CELLS
                    || Math.abs((long) moveX) > HORIZONTAL_SPAN || Math.abs((long) moveZ) > HORIZONTAL_SPAN
                    || Math.abs((long) moveY) > VERTICAL_SPAN) return false;
            if (!canMove(shape) && (moveX != 0 || moveY != 0 || moveZ != 0)) return false;
            return switch (shape) {
                case "wall", "opening" -> length == 1 && rise == 0;
                case "floor" -> height == 1 && rise == 0;
                case "roof" -> height == 1 && rise >= 1 && rise <= Math.min(VERTICAL_SPAN,(width - 1) / 2);
                default -> equals(defaults(shape,tier));
            };
        }
    }

    public static boolean canMove(String shape) {
        return shape.equals("wall") || shape.equals("floor") || shape.equals("roof");
    }

    public record Preview(String shape, Settings resolved, Set<Point> footprint, Set<Point> removed,
                          Set<Point> blocked, Map<Point,String> placements, Map<String,Integer> costs, Plan plan, String error) {
        public Preview {
            footprint = Set.copyOf(footprint);
            removed = Set.copyOf(removed);
            blocked = Set.copyOf(blocked);
            placements = Map.copyOf(placements);
            costs = Map.copyOf(costs);
        }
        public boolean valid() { return plan != null; }
        public Plan requirePlan() {
            if (!valid()) throw new IllegalStateException(error);
            return plan;
        }
    }

    public static Settings defaults(String shape, Tier tier) {
        return switch (shape) {
            case "wall" -> new Settings(tier.width,tier.wallHeight,1,0,0,0,0);
            case "floor" -> new Settings(tier.width,1,tier.width,0,0,0,0);
            case "roof" -> new Settings(tier.width,1,tier.width,tier.width / 2,0,0,0);
            case "opening" -> new Settings(3,2,1,0,0,0,0);
            case "single", "break" -> new Settings(1,1,1,0,0,0,0);
            case "grow" -> new Settings(tier.gardenWidth,1,tier.gardenWidth,0,0,0,0);
            case "edit", "move" -> Settings.DEFAULT;
            default -> throw new IllegalArgumentException("Unknown Mallet mode");
        };
    }

    private static Settings preset(String shape, Tier tier, Settings current, int steps) {
        var full = defaults(shape,tier);
        var compact = switch (shape) {
            case "wall" -> new Settings(3,2,1,0,0,0,0);
            case "floor" -> new Settings(3,1,3,0,0,0,0);
            case "roof" -> new Settings(3,1,3,1,0,0,0);
            case "opening" -> new Settings(1,2,1,0,0,0,0);
            default -> full;
        };
        int width = (compact.width + full.width) / 2;
        var medium = new Settings(width, (compact.height + full.height) / 2, (compact.length + full.length) / 2,
                shape.equals("roof") ? (width - 1) / 2 : 0, 0,0,0);
        var presets = List.of(compact,medium,full);
        int index = presets.indexOf(current.withoutMove());
        if (index < 0 && steps < 0) index = 0;
        var next = presets.get(Math.floorMod((long) index + steps, presets.size()));
        return new Settings(next.width,next.height,next.length,next.rise,current.moveX,current.moveY,current.moveZ);
    }

    /** Scroll one resolved dimension. All offsets are in world coordinates. */
    public static Settings adjust(String shape, Tier tier, Settings resolved, String field, int steps) {
        if (steps == 0 || shape.equals("edit") || shape.equals("single") || shape.equals("break")) return resolved;
        var s = resolved.resolve(defaults(shape,tier));
        int w = s.width, h = s.height, l = s.length, r = s.rise;
        int x = s.moveX, y = s.moveY, z = s.moveZ;
        boolean roof = shape.equals("roof");
        switch (field) {
            case "preset" -> { return preset(shape,tier,s,steps); }
            case "width" -> {
                w = Math.clamp((long) w + steps, roof ? 3 : 1, MAX_CELLS);
                if (roof) r = Math.min(r, (w - 1) / 2);
            }
            case "height" -> { if (shape.equals("wall") || shape.equals("opening"))
                h = Math.clamp((long) h + steps, 1, MAX_HEIGHT); }
            case "length" -> { if (roof || shape.equals("floor")) l = Math.clamp((long) l + steps, 1, MAX_CELLS); }
            case "rise" -> { if (roof) r = Math.clamp((long) r + steps, 1, Math.min(VERTICAL_SPAN,(w - 1) / 2)); }
            case "moveX" -> x = Math.clamp((long) x + steps, -HORIZONTAL_SPAN, HORIZONTAL_SPAN);
            case "moveY" -> y = Math.clamp((long) y + steps, -VERTICAL_SPAN, VERTICAL_SPAN);
            case "moveZ" -> z = Math.clamp((long) z + steps, -HORIZONTAL_SPAN, HORIZONTAL_SPAN);
            default -> throw new IllegalArgumentException("Unknown Mallet adjustment");
        }
        return new Settings(w,h,l,r,x,y,z);
    }

    public static Preview preview(String mode, Point anchor, int dx, int dz, String material, Tier tier,
                                  Settings settings, Collection<Point> members, Function<Point,Cell> read) {
        return preview(mode,anchor,dx,dz,material,tier,settings,members,read,p -> !read.apply(p).equals(EMPTY));
    }

    /** New construction only needs occupancy. Never decode or claim an existing block. */
    public static Preview preview(String mode, Point anchor, int dx, int dz, String material, Tier tier,
                                  Settings settings, Collection<Point> members, Function<Point,Cell> read,
                                  Predicate<Point> occupied) {
        var scan = new Scan(read,occupied);
        if (!mode.equals("break") && Math.abs((long) dx) + Math.abs((long) dz) != 1)
            return invalid(mode,settings,List.of(anchor),"Choose a horizontal facing");
        if (mode.equals("edit")) {
            Cell first = scan.at(anchor);
            Piece piece = first.piece();
            if (piece == null || !members.contains(anchor))
                return invalid(mode,settings,List.of(anchor),"Aim at a Mallet wall, floor or roof");
            String shape = switch (piece.role()) {
                case WALL -> "wall";
                case FLOOR -> "floor";
                case ROOF -> "roof";
                default -> "";
            };
            if (shape.isEmpty() || members.size() > MAX_CELLS)
                return invalid(mode,settings,List.of(anchor),"Aim at a Mallet wall, floor or roof");
            var frame = MalletShape.infer(shape,members,dx,dz);
            if (frame == null) return invalid(shape,settings,members,"Cannot determine the shape of this piece");
            var size = settings.resolve(frame.size());
            if (!frame.size().fits(shape,tier) || !size.fits(shape,tier))
                return invalid(shape,size,members,"Piece or adjustment exceeds the preview bounds");
            var original = new LinkedHashMap<Point,Cell>();
            for (Point p : members) {
                Cell cell = scan.at(p);
                if (piece.equals(cell.piece())) original.put(p,cell);
                else scan.block(p,"Piece changed");
            }
            return place(mode,shape,size,tier,frame,original,piece,dominant(original.values()),scan);
        }

        var size = settings.resolve(defaults(mode,tier));
        // Only Edit can move vertically or sideways. New placements follow the aiming axis.
        if (!size.fits(mode,tier) || size.moveY != 0 || size.moveX * dz != size.moveZ * dx)
            return invalid(mode,size,List.of(anchor),"Invalid dimensions for this Mallet");
        var frame = new MalletShape(anchor,dx,dz,null);
        if (mode.equals("break") || mode.equals("opening")) {
            var footprint = frame.project(size).keySet();
            var cells = new LinkedHashMap<Point,Cell>();
            Cell first = scan.at(anchor);
            for (Point p : footprint) {
                Cell cell = scan.at(p);
                if (first.equals(EMPTY) || cell.equals(EMPTY) || !Objects.equals(cell.piece(),first.piece()))
                    scan.block(p,first.equals(EMPTY) ? "Aim at a block" : "Opening crosses a piece boundary");
                else cells.put(p,cell);
            }
            return finish(mode,mode,size,footprint,cells,Map.of(),scan);
        }
        if (mode.equals("grow"))
            return place(mode,mode,size,tier,frame,Map.of(),Piece.create(Role.VEGETATION),material,scan);
        Role role = switch (mode) {
            case "wall" -> Role.WALL;
            case "floor" -> Role.FLOOR;
            case "roof" -> Role.ROOF;
            case "single" -> Role.DETAIL;
            default -> throw new IllegalArgumentException("Unknown Mallet mode");
        };
        return construction(mode,size,tier,frame.project(size).keySet(),Piece.create(role),material,occupied,
                Map.of(),p -> 0);
    }

    /** Break every non-air cell inside both corners, regardless of piece membership. */
    public static Preview box(Point first, Point second, Tier tier, Function<Point,Cell> read) {
        return boxPlan(first,second,read,read,null,null,null,BoxTransform.IDENTITY,UnaryOperator.identity()).preview();
    }

    public record BoxPreview(Preview preview, Map<Point,Cell> sources, Set<Point> replacements) {
        private BoxPreview(Preview preview) { this(preview,Map.of(),Set.of()); }
    }

    public static BoxPreview moveBox(Point first, Point second, Point offset, Function<Point,Cell> read,
                                  Function<Piece,Set<Point>> members) {
        return moveBox(first,second,offset,read,members,BoxTransform.IDENTITY,UnaryOperator.identity());
    }

    public static BoxPreview moveBox(Point first, Point second, Point offset, Function<Point,Cell> read,
                                     Function<Piece,Set<Point>> members, BoxTransform transform, UnaryOperator<String> orient) {
        return moveBox(first,second,offset,read,read,members,transform,orient);
    }

    public static BoxPreview moveBox(Point first, Point second, Point offset, Function<Point,Cell> read,
                                     Function<Point,Cell> destination, Function<Piece,Set<Point>> members,
                                     BoxTransform transform, UnaryOperator<String> orient) {
        return boxPlan(first,second,read,destination,Objects.requireNonNull(offset),members,null,transform,orient);
    }

    /** A saved selection has no live source. Only complete roofs retain a tag in the snapshot. */
    public static BoxPreview pasteBox(Point first, Point second, Map<Point,Cell> cells, Point offset,
                                      Function<Point,Cell> read, BoxTransform transform, UnaryOperator<String> orient) {
        return boxPlan(first,second,read,read,Objects.requireNonNull(offset),null,Objects.requireNonNull(cells),transform,orient);
    }

    public static Preview outline(SelectionBox box, String material, Tier tier, Predicate<Point> occupied) {
        return construction("line",dimensions(box),tier,box.frame(),null,material,occupied,Map.of(),p -> 0);
    }

    public static Preview rectangle(SelectionBox box, String material, Tier tier, Predicate<Point> occupied) {
        if (box.width() > 1 && box.height() > 1 && box.length() > 1)
            throw new IllegalArgumentException("Rectangle corners must share a plane");
        return construction("rectangle",dimensions(box),tier,box.filled(),null,material,occupied,Map.of(),p -> 0);
    }

    public static Preview cube(SelectionBox box, boolean solid, String material, Tier tier, Predicate<Point> occupied) {
        return construction("cube",dimensions(box),tier,solid ? box.filled() : box.shell(),null,material,occupied,Map.of(),p -> 0);
    }

    private static Settings dimensions(SelectionBox box) {
        return new Settings(box.width(),box.height(),box.length(),0,0,0,0);
    }

    private static BoxPreview boxPlan(Point first, Point second, Function<Point,Cell> read, Function<Point,Cell> destination, Point offset,
                                      Function<Piece,Set<Point>> members, Map<Point,Cell> snapshot,
                                      BoxTransform transform, UnaryOperator<String> orient) {
        boolean copy = snapshot != null;
        String mode = copy ? "paste" : offset == null ? "break" : "move";
        SelectionBox box;
        try {
            box = SelectionBox.between(first,second);
        } catch (IllegalStateException invalid) {
            return new BoxPreview(invalid(mode,Settings.DEFAULT,List.of(first,second),invalid.getMessage()));
        }
        var scan = new Scan(read,p -> false);
        var cells = copy ? box.cells(p -> snapshot.getOrDefault(p,EMPTY)) : box.cells(scan::at);
        if (offset == null) return new BoxPreview(finish(mode,mode,dimensions(box),cells.keySet(),cells,Map.of(),scan));
        boolean swap = transform.turns() % 2 != 0;
        var size = new Settings(swap ? box.length() : box.width(),box.height(),swap ? box.width() : box.length(),
                0,offset.x(),offset.y(),offset.z());
        Map<Point,Cell> sources = copy ? Map.of() : cells;
        var displaced = new LinkedHashMap<Point,Cell>();
        var roofs = new HashMap<Piece,Piece>();
        var target = new LinkedHashMap<Point,Cell>();
        for (var entry : cells.entrySet()) {
            Point from = entry.getKey();
            Point to = transform.apply(from,box,offset);
            Cell cell = entry.getValue();
            try {
                cell = cell.painted(orient.apply(cell.block()));
            } catch (IllegalStateException failure) {
                scan.unavailable(to,failure);
                continue;
            }
            Piece piece = cell.piece();
            // Roof parameters describe an upright shell. Inversion leaves the original tag in the undo plan only.
            if (transform.flip() == 3 && piece != null && piece.role() == Role.ROOF) {
                cell = new Cell(cell.block(),null);
            } else if (piece != null && piece.roof() != null && (copy || !from.equals(to) || !transform.equals(BoxTransform.IDENTITY))) {
                Piece transformed = roofs.computeIfAbsent(piece,old -> {
                    if (!copy && !cells.keySet().containsAll(members.apply(old))) return Piece.create(Role.DETAIL);
                    var footprint = transform.apply(old.roof(),box,offset);
                    return copy ? Piece.roof(footprint) : new Piece(old.id(),Role.ROOF,footprint);
                });
                cell = new Cell(cell.block(),transformed);
            } else if (copy) cell = new Cell(cell.block(),null);
            // Source overlap is already paid for. Pasting never relinquishes the original.
            if (!sources.containsKey(to)) {
                Cell existing = scan.at(to,destination);
                if (copy && existing.equals(cell)) continue;
                if (!existing.equals(EMPTY)) displaced.put(to,existing);
            }
            target.put(to,cell);
        }
        return new BoxPreview(finish(mode,mode,size,target.keySet(),sources,target,scan,displaced),
                Map.copyOf(sources),Set.copyOf(displaced.keySet()));
    }

    /** Ordinary builds and freeform paths share the same skip, payment and membership rules. */
    static Preview construction(String shape, Settings size, Tier tier, Set<Point> footprint, Piece piece,
                                String material, Predicate<Point> occupied, Map<Point,Cell> original,
                                ToIntFunction<Point> layer) {
        if (footprint.size() > MAX_CELLS)
            return invalid(shape,size,List.of(),"Preview exceeds " + MAX_CELLS + " blocks");
        if (footprint.isEmpty())
            return invalid(shape,size,original.keySet(),"Adjustment would remove the entire piece");
        var scan = new Scan(p -> EMPTY,occupied);
        var target = new LinkedHashMap<Point,Cell>();
        for (Point p : footprint) {
            if (original.containsKey(p)) {
                target.put(p,original.get(p));
                continue;
            }
            if (scan.skipOccupied(p)) continue;
            if (material == null || material.equals(AIR)) scan.error = "Hold a building block in your offhand";
            else target.put(p,new Cell(material,piece,layer.applyAsInt(p)));
        }
        if (target.isEmpty() && scan.error.isEmpty())
            scan.error = footprint.size() == 1 ? "Block occupied" : "All " + footprint.size() + " blocks occupied";
        return finish(original.isEmpty() ? shape : "edit",shape,size,footprint,original,target,scan);
    }

    /** Prefer full blocks for extensions. A roof made entirely of shapes can use its most common state. */
    static String dominant(Collection<Cell> cells) {
        // Equal counts keep the first encountered state, independent of its registry name.
        var counts = new LinkedHashMap<String,Integer>();
        for (Cell cell : cells) {
            String id = cell.block();
            if (!id.contains("[") || id.contains("[axis=")) counts.merge(id,1,Integer::sum);
        }
        if (counts.isEmpty()) for (Cell cell : cells) counts.merge(cell.block(),1,Integer::sum);
        String best = null;
        int most = 0;
        for (var entry : counts.entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    private static Preview place(String mode, String shape, Settings size, Tier tier, MalletShape frame,
                                 Map<Point,Cell> original, Piece piece, String material, Scan scan) {
        var target = new LinkedHashMap<Point,Cell>();
        var footprint = new LinkedHashSet<Point>();
        for (var entry : frame.project(size).entrySet()) {
            Point p = entry.getKey(), from = entry.getValue();
            if (from != null && !original.containsKey(from)) continue; // Keep an opening.
            footprint.add(p);
            if (!original.containsKey(p) && !scan.at(p).equals(EMPTY)) {
                scan.block(p,"Clear the highlighted blocks");
            }
            if (from != null) target.put(p,original.get(from));
            else if (material != null && !material.equals(AIR)) target.put(p,new Cell(material,piece));
            else scan.error = mode.equals("edit") ? "No full block to extend" : "Hold a building block in your offhand";
        }
        if (footprint.isEmpty()) return invalid(shape,size,original.keySet(),"Adjustment would remove the entire piece");
        return finish(mode,shape,size,footprint,original,target,scan);
    }

    /** Diff once by world position so overlapping moves never write a cell twice. */
    private static Preview finish(String mode, String shape, Settings size, Collection<Point> footprint,
                                  Map<Point,Cell> original, Map<Point,Cell> target, Scan scan) {
        return finish(mode,shape,size,footprint,original,target,scan,Map.of());
    }

    private static Preview finish(String mode, String shape, Settings size, Collection<Point> footprint,
                                  Map<Point,Cell> original, Map<Point,Cell> target, Scan scan,
                                  Map<Point,Cell> displaced) {
        var removed = new LinkedHashSet<>(original.keySet());
        removed.removeAll(target.keySet());
        var changes = new ArrayList<Change>();
        for (Point p : removed) changes.add(new Change(p,original.get(p),EMPTY));
        target.forEach((p,after) -> {
            Cell before = original.getOrDefault(p,displaced.getOrDefault(p,EMPTY));
            // Even an identical replacement must pass protection and stale-state checks on replay.
            if (!before.equals(after) || displaced.containsKey(p)) changes.add(new Change(p,before,after));
        });
        if (scan.error.isEmpty() && changes.isEmpty()) scan.error = "Nothing to change";
        if (changes.size() > MAX_CELLS)
            return invalid(shape,size,List.of(),"Edit exceeds " + MAX_CELLS + " changes");
        Plan proposal = changes.isEmpty() ? null : new Plan(mode,changes);
        // Keep the visual proposal even when an obstruction prevents a commit.
        var placements = new LinkedHashMap<Point,String>();
        for (var change : changes) {
            if (!change.after().equals(EMPTY)) placements.put(change.point(),change.after().block());
        }
        return new Preview(shape,size,Set.copyOf(footprint),removed,scan.blocked,placements,
                proposal == null ? Map.of() : proposal.costs(), scan.error.isEmpty() ? proposal : null, scan.error);
    }

    static Preview invalid(String shape, Settings size, Collection<Point> cells, String error) {
        return new Preview(shape,size,Set.copyOf(cells),Set.of(),Set.copyOf(cells),Map.of(),Map.of(),null,error);
    }

    /** Unsupported states and unloaded cells block the action but don't truncate the preview. */
    private static final class Scan {
        final Function<Point,Cell> read;
        final Set<Point> blocked = new LinkedHashSet<>();
        String error = "";

        final Predicate<Point> occupied;

        Scan(Function<Point,Cell> read, Predicate<Point> occupied) {
            this.read = read;
            this.occupied = occupied;
        }

        boolean skipOccupied(Point p) {
            try {
                if (!occupied.test(p)) return false;
                blocked.add(p);
            } catch (IllegalStateException failure) {
                unavailable(p,failure);
            }
            return true;
        }

        void unavailable(Point p, IllegalStateException failure) {
            String message = failure.getMessage();
            block(p,message == null || message.isBlank() ? "Unavailable block" : message);
        }

        Cell at(Point p) { return at(p,read); }

        Cell at(Point p, Function<Point,Cell> lookup) {
            try {
                return lookup.apply(p);
            } catch (IllegalStateException failure) {
                unavailable(p,failure);
                return EMPTY;
            }
        }

        void block(Point p, String reason) {
            blocked.add(p);
            if (error.isEmpty()) error = reason;
        }
    }
}
