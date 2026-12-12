package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.DepthPlanner;

/** Plain full blocks with reversible item forms. No game registry is needed for color matching. */
public final class Pigments {
    private Pigments() {}

    // Mean linear RGB of vanilla 26.1.2 side sprites, encoded as sRGB. Resource packs may differ.
    private static final Map<String, Tone> TONES = new LinkedHashMap<>();
    static {
        dyed("white", 0xeaeded, 0xcfd5d6, 0xd2b2a1);
        dyed("orange", 0xf17716, 0xe06101, 0xa25426);
        dyed("magenta", 0xbe46b5, 0xa9309f, 0x96586d);
        dyed("light_blue", 0x3cb0da, 0x2489c7, 0x726d8a);
        dyed("yellow", 0xf9c629, 0xf1af15, 0xba8523);
        dyed("lime", 0x71ba1a, 0x5ea919, 0x687635);
        dyed("pink", 0xee90ad, 0xd6658f, 0xa24e4f);
        dyed("gray", 0x3f4548, 0x373a3e, 0x3a2a24);
        dyed("light_gray", 0x8e8f87, 0x7d7d73, 0x876b62);
        dyed("cyan", 0x158a91, 0x157788, 0x575b5b);
        dyed("purple", 0x7b2bad, 0x64209c, 0x764656);
        dyed("blue", 0x353a9e, 0x2d2f8f, 0x4a3c5b);
        dyed("brown", 0x734829, 0x603c20, 0x4d3324);
        dyed("green", 0x556e1c, 0x495b24, 0x4c532a);
        dyed("red", 0xa12823, 0x8e2121, 0x8f3d2f);
        dyed("black", 0x16161b, 0x080a0f, 0x251710);
        add("oak_planks", 0xa58651);
        add("spruce_planks", 0x755631);
        add("birch_planks", 0xc2b17a);
        add("jungle_planks", 0xa47654);
        add("acacia_planks", 0xaa5b33);
        add("dark_oak_planks", 0x442c15);
        add("mangrove_planks", 0x773832);
        add("cherry_planks", 0xe3b4ae);
        add("bamboo_planks", 0xc4af52);
        add("crimson_planks", 0x693249);
        add("warped_planks", 0x2d6d68);
        //? if >= 26.1.2 {
        add("pale_oak_planks", 0xe5dbda);
        //? }
        add("terracotta", 0x985e44);
        add("dirt", 0x8a6346);
        add("cobblestone", 0x848484);
        add("bricks", 0x996559);
        add("stone_bricks", 0x7c7c7c);
        add("mud_bricks", 0x8b6950);
        add("moss_block", 0x5b6f2e);
        add("polished_andesite", 0x878988);
        add("polished_diorite", 0xc5c5c6);
        add("polished_granite", 0x9c6d5c);
        add("cobbled_deepslate", 0x515153);
        add("deepslate_bricks", 0x4b4b4b);
        add("deepslate_tiles", 0x393939);
        add("stone", 0x7e7e7e);
        add("granite", 0x986a59);
        add("diorite", 0xc1c1c1);
        add("andesite", 0x89898a);
        add("tuff", 0x6f6f69);
        add("sandstone", 0xd9cc9e);
        add("red_sandstone", 0xbc641f);
        add("mossy_cobblestone", 0x727967);
        add("mossy_stone_bricks", 0x767b6e);
        add("cracked_stone_bricks", 0x787778);
        add("blackstone", 0x2c272e);
        add("polished_blackstone", 0x37333c);
        add("polished_blackstone_bricks", 0x332e37);
        add("end_stone_bricks", 0xdce2a4);
        add("nether_bricks", 0x2e171b);
        add("red_nether_bricks", 0x4a080a);
        add("polished_deepslate", 0x4c4c4c);
        add("smooth_stone", 0xa0a0a0);
        add("quartz_block", 0xece6df);
        add("smooth_quartz", 0xede6e0);
        add("prismarine", 0x6aa09b);
        add("dark_prismarine", 0x355f4e);
        add("prismarine_bricks", 0x66ada1);
        add("calcite", 0xe1e2de);
        add("lapis_block", 0x1f458d);
    }
    private static final List<String> CATALOG = List.copyOf(TONES.keySet());

    private static void dyed(String color, int wool, int concrete, int terracotta) {
        add(color + "_wool", wool);
        add(color + "_concrete", concrete);
        add(color + "_terracotta", terracotta);
    }

    private static void add(String id, int rgb) {
        TONES.put("minecraft:" + id, Tone.of(rgb));
    }

    // OKLab separates the lightness of a shade from its tint.
    private record Tone(int rgb, double l, double a, double b) {
        private static double linear(int channel) {
            double c = (channel & 255) / 255.0;
            return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
        }

        static Tone of(int rgb) {
            double r = linear(rgb >> 16), g = linear(rgb >> 8), b = linear(rgb);
            double l = Math.cbrt(.4122214708*r + .5363325363*g + .0514459929*b);
            double m = Math.cbrt(.2119034982*r + .6806995451*g + .1073969566*b);
            double s = Math.cbrt(.0883024619*r + .2817188376*g + .6299787005*b);
            return new Tone(rgb, .2104542553*l + .7936177850*m - .0040720468*s,
                    1.9779984951*l - 2.4285922050*m + .4505937099*s,
                    .0259040371*l + .7827717662*m - .8086757660*s);
        }

        boolean matches(Tone other) {
            if (Math.abs(l - other.l) > .35) return false;
            double chroma = Math.hypot(a, b);
            // Hue angles are unstable around grays. Compare the tints directly.
            if (chroma < .04) return Math.hypot(a - other.a, b - other.b) < .045;
            double next = Math.hypot(other.a, other.b);
            return next > .014 && Math.abs(chroma - next) <= .032 + .65 * Math.max(chroma, next)
                    && a * other.a + b * other.b > Math.cos(Math.toRadians(38)) * chroma * next;
        }
    }

    public static List<String> catalog() { return CATALOG; }
    public static boolean supports(String id) { return TONES.containsKey(id); }
    public static String base(String id) { return supports(id) ? id : DepthPlanner.full(id); }

    public static int rgb(String id) {
        Tone tone = TONES.get(base(id));
        return tone == null ? 0x808080 : tone.rgb;
    }

    public static double lightness(String id) {
        Tone tone = TONES.get(base(id));
        return tone == null ? .5 : tone.l;
    }

    public static double distance(String first, String second) {
        Tone x = TONES.get(base(first)), y = TONES.get(base(second));
        if (x == null || y == null) return Double.POSITIVE_INFINITY;
        return Math.hypot(x.l - y.l, Math.hypot(x.a - y.a, x.b - y.b));
    }

    public static boolean similar(String first, String second) {
        Tone x = TONES.get(base(first)), y = TONES.get(base(second));
        return x != null && y != null && x.matches(y);
    }

    /** Related shades, light to dark, excluding the reference. Empty stock means unrestricted. */
    public static List<String> suggest(String sample, Set<String> available) {
        String reference = base(sample);
        return CATALOG.stream().filter(id -> !id.equals(reference) && similar(reference, id))
                .filter(id -> available.isEmpty() || available.contains(id))
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()
                        .thenComparingDouble(id -> distance(reference, id))).toList();
    }

    public static List<String> mix(String sample, Set<String> available) {
        return mix(sample, available, 1);
    }

    /** The sample remains the first slot even when no matching replacements are in stock. */
    public static List<String> mix(String sample, Set<String> available, int cells) {
        String reference = base(sample);
        if (!supports(reference)) return List.of();
        int size = cells <= 64 ? 3 : cells < 144 ? 4 : 5;
        var mix = new ArrayList<String>(size);
        mix.add(reference);
        suggest(reference, available).stream().sorted(Comparator.comparingDouble(id -> distance(reference, id)))
                .limit(size - 1).forEach(mix::add);
        return List.copyOf(mix);
    }
}
