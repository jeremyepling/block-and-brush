package net.j40climb.mallet.brush;

import java.util.*;

/** Complete reproducible treatment. A layout shuffle changes only the seed. The intensity field survives for old saves and packets. */
public record BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
        int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
        String stairs, String walls, String slabs, Shape shape, Tuning tuning, boolean preserveShape) {
    public enum Shape { ALL, FULL, FENCE, WALL, LEAVES, STAIRS, SLAB, PANE, TRAPDOOR, GATE }

    public static final int MAX_MIX = 9;
    public static final int DEFAULT_DEPTH = 0;

    /** The editor, wheel, HUD and saved-preset validator use these same bounds. */
    public enum Scale {
        PERCENT(0, 100, 5), BLOCKS(1, 12, 1), LEVEL(0, 2, 1);

        public final int min, max;
        private final int step;

        Scale(int min, int max, int step) {
            this.min = min;
            this.max = max;
            this.step = step;
        }

        public boolean accepts(int value) { return value >= min && value <= max; }

        public int adjust(int value, int delta) {
            return Math.clamp(value + (long) delta * step, min, max);
        }

        public static Scale of(String key) {
            return switch (key) {
                case "depth", "weight" -> PERCENT;
                case "size", "reach" -> BLOCKS;
                case "range", "variation" -> LEVEL;
                default -> throw new IllegalArgumentException("Unknown brush setting " + key);
            };
        }
    }

    /** Range and variation are three-position controls. Old strokes retain their original distribution. */
    public record Tuning(int weight, int range, int variation, boolean reversed, boolean ordered) {
        public Tuning(int weight, int range, int variation, boolean reversed) {
            this(weight,range,variation,reversed,false);
        }

        // Builder stops have an explicit order. Fresh surface samples use the ordinary lightness sort.
        Tuning sampled() {
            return ordered ? new Tuning(weight,range,variation,false) : this;
        }

        public static final Tuning DEFAULT = new Tuning(70,1,1,false);
        public static final Tuning LEGACY = new Tuning(-1,1,1,false);

        public Tuning {
            if ((weight != -1 && !Scale.PERCENT.accepts(weight))
                    || !Scale.LEVEL.accepts(range) || !Scale.LEVEL.accepts(variation))
                throw new IllegalArgumentException("Invalid palette tuning");
        }
    }

    public BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
            int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
            String stairs, String walls, String slabs, Shape shape) {
        this(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,similar,stairs,walls,slabs,shape,Tuning.LEGACY);
    }

    public BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
            int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
            String stairs, String walls, String slabs) {
        this(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,similar,stairs,walls,slabs,Shape.ALL);
    }

    public BrushSettings(String mode, String pattern, List<String> mix, boolean darker,
            int intensity, int size, int reach, long seed, int depth, int mask, boolean similar,
            String stairs, String walls, String slabs, Shape shape, Tuning tuning) {
        this(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,similar,stairs,walls,slabs,shape,tuning,false);
    }

    public BrushSettings withPreserveShape(boolean enabled) {
        return new BrushSettings(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,shape,tuning,enabled);
    }

    public BrushSettings withShape(Shape filter) {
        return new BrushSettings(mode,pattern,mix,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,filter,tuning,preserveShape);
    }

    public BrushSettings forTargets(Set<Shape> present) {
        return shape == Shape.ALL || present.size() > 1 && present.contains(shape) ? this : withShape(Shape.ALL);
    }

    public static final Set<String> MODES = Set.of("paint","single","texture","weather","gradient","depth");
    public static final Set<String> PATTERNS = Set.of("patches","random","vertical","horizontal",
            "ground","shadow","runoff","blend");

    public BrushSettings {
        // Preserve the old preset and packet field without restoring a hidden shade preference.
        darker = false;
        if (tuning == null) tuning = Tuning.LEGACY;
        mix = checkedMix(mix);
        // Saved presets from before shape filters have no shape field.
        if (shape == null || mode.equals("depth")) shape = Shape.ALL;
        if (!MODES.contains(mode) || !PATTERNS.contains(pattern)
                || !Scale.PERCENT.accepts(intensity) || !Scale.PERCENT.accepts(depth) || mask < 0 || mask > 7
                || !Scale.BLOCKS.accepts(size) || !Scale.BLOCKS.accepts(reach))
            throw new IllegalArgumentException("Invalid brush settings");
        for (String block : List.of(stairs,walls,slabs)) if (!block.isEmpty()) checkId(block);
    }

    public static List<String> checkedMix(List<String> mix) {
        if (mix.isEmpty() || mix.size() > MAX_MIX) throw new IllegalArgumentException("Invalid palette size");
        mix = List.copyOf(mix);
        for (String block : mix) {
            if (block.indexOf('[') >= 0 && !Pigments.oriented(block))
                throw new IllegalArgumentException("Invalid paint orientation");
            checkId(Pigments.swatch(block));
        }
        return mix;
    }

    private static void checkId(String id) {
        if (id.length() > 80 || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid material");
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
                similar,stairs,walls,slabs,shape,tuning,preserveShape);
    }

    /** Older gradients store an unsorted anchor. Display and save the same top-first strip. */
    public List<String> paletteStrip() {
        if (!gradient() || tuning.ordered()) return mix;
        var ramp = Pigments.orderedGradient(this);
        return tuning.reversed() ? ramp : ramp.reversed();
    }

    /** A sidebar pattern switch carries the preview across modes without editing their locks. */
    public boolean editsPaletteOf(BrushSettings previous) {
        return wheelMode().equals(previous.wheelMode())
                && (!paletteStrip().equals(previous.paletteStrip()) || !stairs.equals(previous.stairs)
                || !walls.equals(previous.walls) || !slabs.equals(previous.slabs));
    }

    /** Replace only colors. Keep placement, depth overrides, and the user's direction. */
    public BrushSettings withColors(List<String> colors) {
        var ordered = new Tuning(tuning.weight(), tuning.range(), tuning.variation(),
                tuning.ordered() ? tuning.reversed() : !tuning.reversed(), true);
        return new BrushSettings(mode,pattern,colors,false,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,shape,ordered,preserveShape);
    }

    public BrushSettings automaticPalette(int cells, boolean creative) {
        var anchor = mix.getFirst();
        if (!Pigments.paintable(anchor,creative)) return this;
        int steps = Pigments.automaticSize(cells);
        return withColors(blend() ? automaticBlend(steps, creative) : PaletteBuilder.automatic(anchor, steps, creative));
    }

    private boolean blend() {
        return mode.equals("texture") && (pattern.equals("blend") || pattern.equals("patches") || pattern.equals("random"));
    }

    private List<String> automaticBlend(int steps, boolean creative) {
        return PaletteBuilder.blend(mix.getFirst(), Map.of(), Set.of(), creative, Pigments.CATALOG_FACES).roll(steps, 0);
    }

    public boolean samePalette(BrushSettings other) {
        return mix.equals(other.mix) && tuning.ordered() == other.tuning.ordered()
                && (!tuning.ordered() || tuning.reversed() == other.tuning.reversed())
                && stairs.equals(other.stairs)
                && walls.equals(other.walls) && slabs.equals(other.slabs);
    }

    BrushSettings withPalette(BrushSettings palette) {
        var locked = palette.tuning.ordered()
                ? new Tuning(tuning.weight(),tuning.range(),tuning.variation(),palette.tuning.reversed(),true)
                : tuning.sampled();
        return new BrushSettings(mode,pattern,palette.mix,darker,intensity,size,reach,seed,depth,mask,
                similar,palette.stairs,palette.walls,palette.slabs,shape,locked,preserveShape);
    }

    BrushSettings sampled(List<String> colors) {
        return new BrushSettings(mode,pattern,colors,darker,intensity,size,reach,seed,depth,mask,similar,"","","",shape,tuning.sampled(),preserveShape);
    }

    /** Keep the visible target filter when the sidebar changes pattern or mode. */
    public BrushSettings withStyle(BrushSettings style) {
        return new BrushSettings(style.mode,style.pattern,mix,darker,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,style.shape,tuning,style.preserveShape);
    }

    public boolean runoff() {
        return pattern.equals("runoff") && (mode.equals("weather") || mode.equals("texture"));
    }

    public boolean gradient() {
        return mode.equals("gradient") || mode.equals("texture") && (pattern.equals("vertical") || pattern.equals("horizontal"));
    }

    public BrushSettings resample(int cells, boolean creative) {
        // Generating a new palette opts into current weighting and gradient ordering.
        // Simply opening, applying or saving an older treatment still uses its original settings.
        var active = tuning.weight() >= 0 ? tuning.sampled()
                : new Tuning(Tuning.DEFAULT.weight(),tuning.range(),tuning.variation(),tuning.reversed());
        var colors = blend() && Pigments.paintable(mix.getFirst(), creative)
                ? automaticBlend(Pigments.automaticSize(cells), creative)
                : Pigments.mix(mix.getFirst(),Set.of(),cells,creative,active,gradient());
        return new BrushSettings(mode,pattern,colors,false,intensity,size,reach,seed,depth,mask,
                similar,stairs,walls,slabs,shape,active,preserveShape);
    }

    public static BrushSettings defaults(String mode, List<String> mix, long seed) {
        String pattern = switch(mode) {
            case "gradient" -> "vertical";
            case "weather" -> "ground";
            case "texture" -> "blend";
            default -> "patches";
        };
        return new BrushSettings(mode,pattern,mix,false,100,
                3,4,seed,DEFAULT_DEPTH,7,false,"","","",Shape.ALL,Tuning.DEFAULT);
    }
}
