package net.j40climb.mallet.brush;

import java.util.*;

/** Complete reproducible treatment. A shuffle changes only the seed. */
public record BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
        int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
        String stairs, String walls, String slabs, Shape shape) {
    public enum Shape { ALL, FULL, FENCE, WALL, LEAVES, STAIRS, SLAB }

    public BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
            int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
            String stairs, String walls, String slabs) {
        this(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,similar,stairs,walls,slabs,Shape.ALL);
    }

    public BrushSettings withShape(Shape filter) {
        return new BrushSettings(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,filter);
    }

    public static final Set<String> MODES = Set.of("paint","single","texture","weather","gradient","depth");
    public static final Set<String> PATTERNS = Set.of("patches","random","vertical","horizontal",
            "ground","shadow","runoff","blend");

    public BrushSettings {
        // Preserve the old preset and packet field without restoring a hidden shade preference.
        darker = false;
        mix = List.copyOf(mix);
        // Saved presets from before shape filters have no shape field.
        if (shape == null || mode.equals("depth")) shape = Shape.ALL;
        if (!MODES.contains(mode) || !PATTERNS.contains(pattern) || mix.isEmpty() || mix.size() > 5
                || intensity < 0 || intensity > 100 || depth < 0 || depth > 100 || mask < 0 || mask > 7
                || size < 1 || size > 12 || reach < 1 || reach > 12)
            throw new IllegalArgumentException("Invalid brush settings");
        for (String block : mix) checkId(block);
        for (String block : List.of(stairs,walls,slabs)) if (!block.isEmpty()) checkId(block);
    }

    private static void checkId(String id) {
        if (!id.matches("minecraft:[a-z_]{1,64}")) throw new IllegalArgumentException("Invalid material");
    }

    /** Preserve treatment IDs in saved strokes while grouping them by the current wheel. */
    public String wheelMode() {
        return wheelMode(mode);
    }

    public static String wheelMode(String mode) {
        return switch (mode) {
            case "gradient", "weather" -> "texture";
            case "single" -> "paint";
            default -> mode;
        };
    }

    /** Keep the mode's controls and seed independent from its palette. */
    public BrushSettings withMix(List<String> colors) {
        return new BrushSettings(mode,pattern,colors,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,shape);
    }

    public boolean samePalette(BrushSettings other) {
        return mix.equals(other.mix) && stairs.equals(other.stairs)
                && walls.equals(other.walls) && slabs.equals(other.slabs);
    }

    BrushSettings withPalette(BrushSettings palette) {
        return new BrushSettings(mode,pattern,palette.mix,darker,intensity,size,reach,seed,depth,mask,
                similar,palette.stairs,palette.walls,palette.slabs,shape);
    }

    BrushSettings sampled(List<String> colors) {
        return new BrushSettings(mode,pattern,colors,darker,intensity,size,reach,seed,depth,mask,similar,"","","",shape);
    }

    /** Keep the visible target filter when the sidebar changes pattern or mode. */
    public BrushSettings withStyle(BrushSettings style) {
        return new BrushSettings(style.mode,style.pattern,mix,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,style.shape);
    }

    public BrushSettings resample(int cells) {
        return withMix(Pigments.mix(mix.getFirst(),Set.of(),cells,true));
    }

    public static BrushSettings defaults(String mode, List<String> mix, long seed) {
        String pattern = switch(mode) {
            case "gradient" -> "vertical";
            case "weather" -> "ground";
            default -> "patches";
        };
        return new BrushSettings(mode,pattern,mix,false,mode.equals("texture") ? 45 : 100,
                3,4,seed,mode.equals("depth") ? 35 : 0,7,false,"","","");
    }
}
