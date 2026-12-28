package net.j40climb.mallet.client;

import java.util.EnumMap;
import java.util.List;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.PaintInsightsV1;
import net.j40climb.mallet.brush.PaintIntentV1;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

/** Client-thread API over Block & Brush's loaded atlas. No player, inventory or editor state is retained. */
public final class PaintAtlasV1 {
    private PaintAtlasV1() {}

    private static final EnumMap<Direction, SwatchFace> FACES = new EnumMap<>(Direction.class);

    private static SwatchFace loaded(Direction direction) {
        if (!Minecraft.getInstance().isSameThread()) throw new IllegalStateException("Query the atlas on the client thread");
        // A new model set invalidates every orientation together. The sprite loader already
        // attached the measurements. SwatchFace resolves the same model, tint and variants as the brush.
        if (!FACES.isEmpty() && !FACES.values().iterator().next().current()) FACES.clear();
        return FACES.computeIfAbsent(direction, face -> new SwatchFace(face,
                new BrushPreview.Support(false, true), "minecraft:stone", true, false));
    }

    public static PaintIntentV1.Catalog catalog() { return PaintIntentV1.catalog(); }

    /** Plan a native brush stroke without touching a player, their settings, or the world. */
    public static PaintIntentV1.Layout plan(String material, String intent, int[] xyz, List<String> savedMix) {
        return PaintIntentV1.plan(material, intent, xyz, savedMix, loaded(Direction.NORTH));
    }

    public static PaintIntentV1.Layout compose(String material, String intent, String pattern, String surface,
                                               String tint, List<String> endpoints, int[] xyz, List<String> savedMix) {
        return PaintIntentV1.compose(material, intent, pattern, surface, tint, endpoints, xyz, savedMix, loaded(Direction.NORTH));
    }

    /** Creative reference surface. Suggestions exclude unsupported falling blocks. */
    public static PaintInsightsV1.Report describe(List<String> row, Direction direction, int seed, int size) {
        var faces = loaded(direction);
        for (var id : row) if (!WorkshopStates.validSwatch(id)) throw new IllegalArgumentException("Unknown swatch " + id);
        return PaintInsightsV1.describe(row, seed, size, faces);
    }

    /** A stable optional-mod entry point with no Minecraft classes in its signature. */
    public static PaintInsightsV1.Report describe(List<String> row) {
        return describe(row, Direction.NORTH, 42, 4);
    }
}
