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
    static final int PALE_MINT = 0xada4ffdc;
    static final int DARK_TEAL = 0xad03322f;
    private static final Direction[] FACES = Direction.values();
    private MalletMeasure measure = MalletMeasure.NONE;
    private List<Line> centers = List.of(), base, combined;
    private BlockPos lastHit;
    private Direction lastSide;
    private int guideColor = PALE_MINT;
    private int aimAge, heightAge;

    MalletMeasure measure() { return measure; }
    boolean hasHit() { return lastHit != null; }

    void clear() {
        measure = MalletMeasure.NONE;
        centers = List.of();
        base = combined = null;
        lastHit = null;
        lastSide = null;
        guideColor = PALE_MINT;
        aimAge = heightAge = 0;
    }

    void tick(ClientLevel level, BlockPos hit, Direction side, MalletPreview visual) {
        // Always follow a new hit immediately. Recheck a stationary target for nearby world edits.
        if (!Objects.equals(lastHit, hit) || lastSide != side || hit != null && ++aimAge >= 5) {
            var runs = MalletMeasure.runs(level, hit);
            // Sample the light just outside the face. An opaque block's interior can be completely dark.
            int color = runs.isEmpty() ? PALE_MINT : guideColor(level.getBlockState(hit).getMapColor(level, hit).col,
                    level.getRawBrightness(hit.relative(side), level.getSkyDarken()));
            aim(runs, color);
            lastHit = hit;
            lastSide = side;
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

    static int guideColor(int rgb, int light) {
        // Estimate perceived brightness, retaining a quarter of the map brightness at minimum light.
        int luma = (21 * (rgb >> 16 & 255) + 72 * (rgb >> 8 & 255) + 7 * (rgb & 255)) / 100;
        return luma * (light + 5) >= 128 * 20 ? DARK_TEAL : PALE_MINT;
    }

    void aim(List<MalletMeasure.Run> runs, int color) {
        if (guideColor == color && measure.runs().equals(runs)) return;
        guideColor = color;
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
                        center.x + half.x, center.y + half.y, center.z + half.z, color));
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
