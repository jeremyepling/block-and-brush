package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** The live crosshair and the selected surface can move independently. Neither grants build permission. */
final class MalletRuler {
    static final int CENTER = 0xff56ffc2;
    private static final int GUIDE = (CENTER & 0x00ffffff) | 0x82000000;
    private static final Direction[] FACES = Direction.values();
    private MalletMeasure measure = MalletMeasure.NONE;
    private List<Line> centers = List.of(), base, combined;
    private BlockPos lastHit;
    private int aimAge, heightAge;

    MalletMeasure measure() { return measure; }
    boolean hasHit() { return lastHit != null; }

    void clear() {
        measure = MalletMeasure.NONE;
        centers = List.of();
        base = combined = null;
        lastHit = null;
        aimAge = heightAge = 0;
    }

    void tick(ClientLevel level, BlockPos hit, MalletPreview visual) {
        // Always follow a new hit immediately. Recheck a stationary target for nearby world edits.
        if (!Objects.equals(lastHit, hit) || hit != null && ++aimAge >= 5) {
            aim(MalletMeasure.runs(level, hit));
            lastHit = hit;
            aimAge = 0;
        }
        // Blocks beneath the selected surface may change without changing the offered plan.
        if (visual != null && visual.mode().equals("extrude") && ++heightAge >= 10)
            project(level, visual);
    }

    void project(ClientLevel level, MalletPreview visual) {
        heightAge = 0;
        measure = new MalletMeasure(measure.runs(), MalletMeasure.height(level, visual));
    }

    void aim(List<MalletMeasure.Run> runs) {
        if (measure.runs().equals(runs)) return;
        measure = new MalletMeasure(runs, measure.height());
        var guides = new ArrayList<Line>(runs.size() * 4);
        for (var run : runs) {
            var start = Vec3.atCenterOf(run.start());
            var end = Vec3.atCenterOf(run.end());
            var middle = start.lerp(end, .5);
            var along = end.subtract(start).normalize();
            for (var face : FACES) {
                if (face.getAxis() == run.axis()) continue;
                var normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
                var half = normal.cross(along).scale(.5);
                var center = middle.relative(face, .5 + OutlineEdges.PAD);
                // Span the other measured axis on this face, even when aiming away from its center.
                for (var span : runs) {
                    if (span.axis() == run.axis() || span.axis() == face.getAxis()) continue;
                    center = center.with(span.axis(), span.start().get(span.axis()) + span.length() * .5);
                    half = half.scale(span.length());
                    break;
                }
                guides.add(new Line(center.x - half.x, center.y - half.y, center.z - half.z,
                        center.x + half.x, center.y + half.y, center.z + half.z, GUIDE));
            }
        }
        centers = List.copyOf(guides);
        base = combined = null;
    }

    List<Line> overlay(List<Line> outline) {
        if (centers.isEmpty()) return outline;
        if (outline.isEmpty()) return centers;
        if (base != outline) {
            var lines = new ArrayList<Line>(outline.size() + centers.size());
            lines.addAll(outline);
            lines.addAll(centers);
            base = outline;
            combined = List.copyOf(lines);
        }
        return combined;
    }
}
