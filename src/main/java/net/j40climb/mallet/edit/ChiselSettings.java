package net.j40climb.mallet.edit;

import java.util.List;
import java.util.Objects;

/** Immutable, bounded inputs shared by the controls, packet codec and server planner. */
public record ChiselSettings(Mode mode, Form form, Trail trail, int width, int height, int depth,
                             int endWidth, int taper, int curvature, int irregularity, int rotation,
                             int density, int droop, boolean hollow, boolean subtract, int seed,
                             Style style, int wear, boolean mix, Border interior, Border edge, Profile profile) {
    public enum Mode {
        BRANCH, FORM, FOLIAGE, TRAIL;

        public boolean fixedVolume() { return this == FORM || this == FOLIAGE; }
    }
    public enum Profile { SOLID, WALL, FENCE, TAPERED }
    public enum Form { SPHERE, ELLIPSOID, CYLINDER, CONE, IRREGULAR }
    public enum Trail { REPLACE, ABOVE, CARVE }
    public enum Style { FOOTPATH, STONE, CUSTOM }
    public enum Border { MATCH, FOOTPATH, STONE, CUSTOM, MOSS, KEEP }

    public static final int MAX_POINTS = 32;
    public static final int MAX_DIMENSION = 63;
    private static final List<String> FIELDS = List.of("mode","form","trail","width","height","depth",
            "endWidth","taper","curvature","irregularity","rotation","density","droop","hollow",
            "subtract","seed","style","wear","mix","interior","edge","profile");
    public static final int ENCODED_SIZE = FIELDS.size();
    public static final ChiselSettings DEFAULT = defaults(Mode.BRANCH);

    public ChiselSettings {
        Objects.requireNonNull(mode);
        Objects.requireNonNull(form);
        Objects.requireNonNull(trail);
        Objects.requireNonNull(style);
        Objects.requireNonNull(interior);
        Objects.requireNonNull(edge);
        Objects.requireNonNull(profile);
        if (mode != Mode.BRANCH && profile != Profile.SOLID)
            throw new IllegalArgumentException("Profile requires Branch mode");
        for (int size : new int[]{width,height,depth,endWidth}) {
            if (size < 1 || size > MAX_DIMENSION) throw new IllegalArgumentException("Invalid chisel size");
        }
        for (int percent : new int[]{taper,curvature,irregularity,density,droop,wear}) {
            if (percent < 0 || percent > 100) throw new IllegalArgumentException("Invalid chisel percentage");
        }
        if (rotation < 0 || rotation >= 360) throw new IllegalArgumentException("Invalid rotation");
        if ((subtract || mix) && mode != Mode.FORM && mode != Mode.FOLIAGE)
            throw new IllegalArgumentException("Cannot subtract or mix in this mode");
    }

    public static ChiselSettings defaults(Mode mode) {
        int width = switch (mode) {
            case BRANCH -> 1;
            case TRAIL -> 3;
            case FORM -> 4;
            case FOLIAGE -> 5;
        };
        int variation = switch (mode) {
            case BRANCH -> 10;
            case FORM -> 0;
            case FOLIAGE -> 60;
            case TRAIL -> 35;
        };
        int density = mode == Mode.FOLIAGE ? 55 : 85;
        return new ChiselSettings(mode,Form.SPHERE,Trail.REPLACE,width,mode == Mode.FOLIAGE ? 3 : width,width,
                1,50,75,variation,0,density,25,false,false,0,Style.FOOTPATH,50,false,Border.MATCH,Border.MATCH,
                mode == Mode.BRANCH ? Profile.WALL : Profile.SOLID);
    }

    public boolean usesOffhand() {
        return !subtract && (mode != Mode.TRAIL || trail != Trail.CARVE
                && (style == Style.CUSTOM || interior == Border.CUSTOM || edge == Border.CUSTOM));
    }

    public List<String> axes() {
        return switch (mode) {
            case BRANCH -> List.of("width","endWidth","profile","taper","curvature","irregularity","seed");
            case FORM -> form == Form.SPHERE
                    ? List.of("form","width","irregularity","hollow","subtract","mix","seed")
                    : List.of("form","width","height","depth","rotation","irregularity","hollow","subtract","mix","seed");
            case FOLIAGE -> List.of("width","height","depth","density","droop","irregularity","subtract","mix","seed");
            case TRAIL -> trail == Trail.CARVE
                    ? List.of("width","trail","curvature","irregularity","seed")
                    : List.of("width","trail","style","interior","edge","wear","curvature","irregularity","seed");
        };
    }

    public String value(String axis) {
        return switch (axis) {
            case "profile" -> profile.name();
            case "form" -> form.name();
            case "trail" -> trail.name();
            case "style" -> style.name();
            case "interior" -> interior.name();
            case "edge" -> edge.name();
            case "hollow" -> hollow ? "HOLLOW" : "SOLID";
            case "subtract" -> subtract ? "SUBTRACT" : "ADD";
            case "mix" -> mix ? "MIXED" : "SINGLE";
            case "rotation" -> rotation + "°";
            case "width","height","depth","endWidth","seed" -> Integer.toString(encode()[FIELDS.indexOf(axis)]);
            default -> encode()[FIELDS.indexOf(axis)] + "%";
        };
    }

    /** A wheel step is a block, five percentage points or fifteen degrees. */
    public ChiselSettings adjust(String axis, int steps) {
        if (!axes().contains(axis) || steps == 0) return this;
        int[] values = encode();
        int index = FIELDS.indexOf(axis);
        int current = values[index];
        values[index] = switch (axis) {
            case "profile" -> Math.floorMod(current + (long) steps,Profile.values().length);
            case "form" -> Math.floorMod(current + (long) steps,Form.values().length);
            case "trail" -> Math.floorMod(current + (long) steps,Trail.values().length);
            case "interior","edge" -> Math.floorMod(current + (long) steps,Border.values().length);
            case "style" -> Math.floorMod(current + (long) steps,Style.values().length);
            case "hollow","subtract","mix" -> (current + steps) & 1;
            case "rotation" -> Math.floorMod(current + 15L * steps,360);
            case "width","height","depth","endWidth" -> Math.clamp(current + (long) steps,1,MAX_DIMENSION);
            case "seed" -> current + steps;
            default -> Math.clamp(current + 5L * steps,0,100);
        };
        return decode(values);
    }

    public int[] encode() {
        return new int[]{mode.ordinal(),form.ordinal(),trail.ordinal(),width,height,depth,endWidth,taper,
                curvature,irregularity,rotation,density,droop,hollow ? 1 : 0,subtract ? 1 : 0,seed,
                style.ordinal(),wear,mix ? 1 : 0,interior.ordinal(),edge.ordinal(),profile.ordinal()};
    }

    public static ChiselSettings decode(int[] v) {
        if ((v.length != ENCODED_SIZE && v.length != 21) || ((v[13] | v[14] | v[18]) & ~1) != 0)
            throw new IllegalArgumentException("Invalid chisel settings");
        return new ChiselSettings(option(Mode.values(),v[0]),option(Form.values(),v[1]),option(Trail.values(),v[2]),
                v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11],v[12],v[13] == 1,v[14] == 1,v[15],
                option(Style.values(),v[16]),v[17],v[18] == 1,
                option(Border.values(),v[19]),option(Border.values(),v[20]),
                v.length == 21 ? Profile.SOLID : option(Profile.values(),v[21]));
    }

    private static <E> E option(E[] options, int index) {
        if (index < 0 || index >= options.length) throw new IllegalArgumentException("Invalid chisel option");
        return options[index];
    }
}
