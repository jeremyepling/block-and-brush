package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.client.WorkshopTarget.Line;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/** The live crosshair and the selected surface can move independently. Neither grants build permission. */
final class MalletRuler {
    static final int CENTER = 0xffffeb35;
    private MalletMeasure measure = MalletMeasure.NONE;
    private List<Line> centers = List.of(), base, combined;
    private BlockPos lastHit;
    private int aimAge, heightAge;

    MalletMeasure measure() { return measure; }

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
        var targets = new LinkedHashSet<BlockPos>();
        for (var run : runs) targets.addAll(run.centers());
        var lines = new ArrayList<Line>();
        // Keep the seam visible between the two middle blocks of an even run.
        for (var pos : targets) OutlineEdges.trace(lines, List.of(pos), CENTER);
        centers = List.copyOf(lines);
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
