import java.util.List;
import net.j40climb.mallet.brush.PaintIntentV1;
import net.j40climb.mallet.brush.PaintInsightsV1;

/** Standalone linkage check. Run with only the matching release jar on the classpath. */
class PaintApiSmoke {
    public static void main(String[] args) {
        var catalog = PaintIntentV1.catalog();
        if (catalog.patterns().size()!=8 || !catalog.surfaces().containsKey("north") || !catalog.tints().containsKey("green"))
            throw new AssertionError("Missing brush vocabulary");
        for (var material : catalog.materials()) for (var treatment : catalog.treatments()) {
            var layout = PaintIntentV1.plan(material.id(), treatment.id(), new int[]{0,0,0, 0,6,0}, List.of());
            if (layout.slots().length() != 2 || !layout.pattern().equals(treatment.pattern()))
                throw new AssertionError(layout);
        }
        var row = List.of("minecraft:stone", "minecraft:stone_bricks", "minecraft:gold_block");
        for (String pattern : PaintInsightsV1.patterns()) {
            var result = PaintInsightsV1.analyze(row, pattern, 42);
            if (result.subtleGroups().size() != 2 || !result.pairs().getFirst().subtleNeighbor()
                    || result.alternatives().isEmpty() || result.shades().getFirst().textureKnown())
                throw new AssertionError(result);
            var panel = PaintInsightsV1.sample(row, pattern, 42, 4);
            if (panel.slots().stream().filter(i -> i >= 0).count() != 272) throw new AssertionError(pattern);
        }
        var report = PaintInsightsV1.describe(List.of("minecraft:stone", "minecraft:gold_block"), 42, 4);
        if (report.patterns().size() != 8 || !report.subtle().light().equals("minecraft:stone"))
            throw new AssertionError("Unsafe finish");
        check("pale_oak_planks", !args[0].startsWith("1.21.1-"));
        check("poplar_planks", args[0].startsWith("26.3-") || args[0].startsWith("26.4.1-"));
        System.out.println(args[0] + " PaintInsightsV1 passed");
    }

    private static void check(String block, boolean expected) {
        try {
            PaintInsightsV1.analyze(List.of("minecraft:" + block), "blend", 0);
            if (!expected) throw new AssertionError("Unexpected " + block);
        } catch (IllegalArgumentException unknown) {
            if (expected || !unknown.getMessage().startsWith("Unknown paint face")) throw unknown;
        }
    }
}
