package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;

/** All tools use the same progression gates, selection and cycling. */
public enum Tool {
    MALLET("mallet", "line", "circle", "extrude", "roof", "break", "move", "rectangle", "cube"),
    BRUSH("paintbrush", "paint", "texture"),
    CHISEL("sculptors_chisel", "branch", "form", "foliage", "trail"),
    SKETCHBOOK("architects_sketchbook", "copy", "cut", "paste");

    public enum Tier {
        BASIC(64, 5, 4, 1),
        REINFORCED(512, 9, 6, 3),
        MASTERWORK(4096, 15, 8, 5);

        public final int limit;
        public final int width;
        public final int wallHeight;
        public final int gardenWidth;

        Tier(int limit, int width, int wallHeight, int gardenWidth) {
            this.limit = limit;
            this.width = width;
            this.wallHeight = wallHeight;
            this.gardenWidth = gardenWidth;
        }

        public void check(int changes) {
            if (changes > limit) throw new IllegalStateException("This tool supports up to " + limit + " blocks");
        }
    }
    public final String id;
    public final List<String> modes;
    Tool(String id, String... modes) {
        this.id = id;
        this.modes = List.of(modes);
    }
    // The wheel order stays fixed. A portable preset supplies the mode until the player chooses one.
    String mode(String selected, String preset) {
        if (this == MALLET && "fill".equals(selected)) return "extrude";
        if (this != BRUSH) return selected != null ? selected : modes.getFirst();
        String mode = selected != null ? selected : preset;
        return mode != null && BrushSettings.MODES.contains(mode) ? BrushSettings.wheelMode(mode) : "texture";
    }
    /** Pinned Mallet selections own their geometry. Only new placements follow the held material. */
    public static boolean usesOffhand(String mode) {
        return switch (mode) {
            case "line", "circle", "roof", "wall", "floor", "rectangle", "cube" -> true;
            default -> false;
        };
    }

    public static boolean aimsThroughCover(String mode) {
        return usesOffhand(mode) || usesSurface(mode) || "paste".equals(mode);
    }

    public static boolean usesSurface(String mode) {
        return "extrude".equals(mode);
    }

    public static boolean canSwitchSelection(String mode) {
        return supportsAirTarget(mode) || supportsBoxSelection(mode);
    }

    public static boolean supportsAirTarget(String mode) {
        return mode.equals("line") || mode.equals("circle");
    }

    static boolean supportsBoxSelection(String mode) {
        return switch (mode) {
            case "line", "extrude", "paint", "texture" -> true;
            default -> false;
        };
    }

    public boolean usesMalletPreview() { return this == MALLET || this == SKETCHBOOK; }

    public static boolean capturing(String mode) {
        return "copy".equals(mode) || "cut".equals(mode);
    }

    public static boolean buildsBox(String mode) {
        return mode.equals("rectangle") || mode.equals("cube");
    }

    public static boolean usesBox(String mode, boolean alternate) {
        return buildsBox(mode) || capturing(mode) || mode.equals("break") || mode.equals("move") || alternate && supportsBoxSelection(mode);
    }

    public static boolean usesCorners(String mode) { return usesCorners(mode, false); }

    public static boolean usesCorners(String mode, boolean alternate) {
        return mode.equals("roof") || usesBox(mode, alternate);
    }

    // Preserve the line ID in journals and network snapshots.
    public static String commandName(String mode) {
        return switch (mode) { case "line" -> "outline"; case "foliage" -> "cluster"; default -> mode; };
    }

    public String shortcut() {
        return commandName(modes.getFirst());
    }

    public String select(String current, String requested) {
        if (this == CHISEL && requested.equals("cluster")) return "foliage";
        if (this == MALLET && requested.equals("outline")) return "line";
        if ("next".equals(requested)) return modes.get((modes.indexOf(current)+1)%modes.size());
        if (!modes.contains(requested)) throw new IllegalStateException("Choose a mode for the held tool");
        return requested;
    }
}
