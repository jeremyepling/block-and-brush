package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import net.j40climb.mallet.edit.Plan;

/** Brush swatches and the original full-block catalog used by construction. No game registry is needed for color matching. */
public final class Pigments {
    private Pigments() {}

    // Mean linear RGB of vanilla 26.1.2 side sprites, encoded as sRGB. Resource packs may differ.
    private static final Map<String, Tone> TONES = new LinkedHashMap<>();
    private static final Set<String> SURVIVAL;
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
        SURVIVAL = Set.copyOf(TONES.keySet());

        // Additional Creative swatches. Plain cubes and pillars with a matching block item.
        // Waxed copper keeps the sampled color and the journal's exact state.
        add("amethyst_block", 0x8c68c2);
        add("bamboo_mosaic", 0xc1ac4f);
        add("chiseled_deepslate", 0x39393a);
        add("chiseled_nether_bricks", 0x31181d);
        add("chiseled_polished_blackstone", 0x39353e);
        add("chiseled_quartz_block", 0xe8e3da);
        add("chiseled_red_sandstone", 0xb8621e);
        add("chiseled_sandstone", 0xd9cc9e);
        add("chiseled_stone_bricks", 0x7a797a);
        add("chiseled_tuff", 0x5c615a);
        add("chiseled_tuff_bricks", 0x666962);
        add("coal_block", 0x121111);
        add("cracked_deepslate_bricks", 0x454546);
        add("cracked_deepslate_tiles", 0x373737);
        add("cracked_nether_bricks", 0x2b1519);
        add("cracked_polished_blackstone_bricks", 0x2f2a32);
        add("cut_red_sandstone", 0xbe6721);
        add("cut_sandstone", 0xdacfa2);
        add("dead_brain_coral_block", 0x7f7874);
        add("dead_bubble_coral_block", 0x857d79);
        add("dead_fire_coral_block", 0x857e79);
        add("dead_horn_coral_block", 0x88817d);
        add("dead_tube_coral_block", 0x857d7a);
        add("diamond_block", 0x71eee5);
        add("dried_kelp_block", 0x303827);
        add("dripstone_block", 0x886e5e);
        add("emerald_block", 0x39ce63);
        add("gold_block", 0xf7d345);
        add("honeycomb_block", 0xe79b33);
        add("iron_block", 0xdddddd);
        add("nether_wart_block", 0x750403);
        add("netherite_block", 0x444042);
        add("netherrack", 0x632828);
        add("obsidian", 0x150e23);
        add("packed_mud", 0x8f6b50);
        add("polished_tuff", 0x636965);
        add("purpur_block", 0xab80ab);
        add("quartz_bricks", 0xebe5de);
        add("raw_copper_block", 0xa36d53);
        add("raw_gold_block", 0xe0b13d);
        add("raw_iron_block", 0xad8e74);
        add("smooth_basalt", 0x4b4b4f);
        add("smooth_red_sandstone", 0xb66220);
        add("smooth_sandstone", 0xe0d6ab);
        add("tuff_bricks", 0x666962);
        add("warped_wart_block", 0x177a7a);
        add("waxed_chiseled_copper", 0xbb674c);
        add("waxed_copper_block", 0xc26d52);
        add("waxed_cut_copper", 0xc16d53);
        add("waxed_exposed_chiseled_copper", 0x9e7866);
        add("waxed_exposed_copper", 0xa47e69);
        add("waxed_exposed_cut_copper", 0x9e7b67);
        add("waxed_oxidized_chiseled_copper", 0x55a587);
        add("waxed_oxidized_copper", 0x54a587);
        add("waxed_oxidized_cut_copper", 0x529d81);
        add("waxed_weathered_chiseled_copper", 0x6a9a73);
        add("waxed_weathered_copper", 0x6d9b71);
        add("waxed_weathered_cut_copper", 0x6f946e);
        add("bone_block", 0xe5e2d0);
        add("hay_block", 0xa88d27);
        add("quartz_pillar", 0xece7e0);
        add("purpur_pillar", 0xad84ad);
        add("basalt", 0x4c4b4f);
        add("polished_basalt", 0x5c5c5e);
        add("deepslate", 0x535355);
        add("bamboo_block", 0x82933b);
        add("stripped_bamboo_block", 0xc4af52);
        wood("oak", 0x715834, 0xb29157);
        wood("spruce", 0x3c2712, 0x745a35);
        wood("birch", 0xe0dfdb, 0xc5b177);
        wood("jungle", 0x57451a, 0xac8555);
        wood("acacia", 0x696258, 0xaf5d3c);
        wood("dark_oak", 0x3e2f1b, 0x493924);
        wood("mangrove", 0x554429, 0x783730);
        wood("cherry", 0x38222d, 0xd79195);
        wood("crimson", 0x611c24, 0x8a3a5a);
        wood("warped", 0x3f4451, 0x3a9794);
        //? if >= 26.1.2 {
        wood("pale_oak", 0x5a504d, 0xf6eeed);
        add("chiseled_resin_bricks", 0xcb5b1c);
        add("resin_block", 0xdb691e);
        add("resin_bricks", 0xd05f1c);
        //? }
    }
    private static final List<String> CREATIVE = List.copyOf(TONES.keySet());
    private static final List<String> CATALOG = CREATIVE.subList(0, SURVIVAL.size());

    // Keep construction's catalog fixed. The brush can exchange additional exact items.
    private static final Map<String, String> FAMILIES = new LinkedHashMap<>();
    private static final Map<Shape, Map<String,String>> VARIANTS = new EnumMap<>(Shape.class);
    private static final Set<String> WOOD = new HashSet<>();
    private static final List<String> PAINT, CREATIVE_PAINT;
    static {
        //? if >=26.3 {
        /*add("poplar_planks", 0x978b80);
        wood("poplar", 0x503d2b, 0xa5998c);
        add("orange_poplar_leaves", 0xc15b18);
        add("red_poplar_leaves", 0xa12e28);
        add("yellow_poplar_leaves", 0xda8d29);
        *///?}
        // Representative foliage colors. Actual tints depend on biome and resource pack.
        add("oak_leaves", 0x48812c);
        add("spruce_leaves", 0x325538);
        add("birch_leaves", 0x42682c);
        add("jungle_leaves", 0x4e872d);
        add("acacia_leaves", 0x49832d);
        add("dark_oak_leaves", 0x4b862e);
        add("mangrove_leaves", 0x405b22);
        add("azalea_leaves", 0x5d762c);
        add("flowering_azalea_leaves", 0x6b7252);
        add("cherry_leaves", 0xe9b1cc);
        //? if >= 26.1.2 {
        add("pale_oak_leaves", 0x7a7f77);
        //? }

        for (String id : TONES.keySet()) {
            if (id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem")
                    || id.endsWith("_hyphae") || id.endsWith("bamboo_block") || id.endsWith("_planks"))
                WOOD.add(id);
            if (id.endsWith("_planks")) {
                String family = id.substring(0, id.length() - "_planks".length());
                FAMILIES.put(family + "_fence", id);
                steps(family, id);
            }
            //? if >=26.3 {
            /*if (id.endsWith("_wool") || id.endsWith("_concrete")) steps(id, id);
            *///?}
        }
        FAMILIES.put("minecraft:nether_brick_fence", "minecraft:nether_bricks");
        for (String path : List.of("cobblestone", "mossy_cobblestone", "stone_bricks", "mossy_stone_bricks",
                "bricks", "mud_bricks", "sandstone", "red_sandstone", "granite", "diorite", "andesite",
                "prismarine", "nether_bricks", "red_nether_bricks", "end_stone_bricks", "blackstone",
                "polished_blackstone", "polished_blackstone_bricks", "cobbled_deepslate", "polished_deepslate",
                "deepslate_bricks", "deepslate_tiles", "tuff")) {
            String id = "minecraft:" + path;
            String family = id.endsWith("s") ? id.substring(0, id.length() - 1) : id;
            FAMILIES.put(family + "_wall", id);
            steps(family, id);
        }
        for (String path : List.of("stone", "polished_granite", "polished_andesite", "polished_diorite",
                "dark_prismarine", "smooth_quartz")) steps("minecraft:" + path, "minecraft:" + path);
        steps("minecraft:prismarine_brick", "minecraft:prismarine_bricks");
        steps("minecraft:quartz", "minecraft:quartz_block");
        FAMILIES.put("minecraft:smooth_stone_slab", "minecraft:smooth_stone");

        FAMILIES.forEach((id, base) -> VARIANTS.computeIfAbsent(shape(id), ignored -> new HashMap<>()).put(base, id));
        var all = new ArrayList<>(TONES.keySet());
        all.addAll(FAMILIES.keySet());
        CREATIVE_PAINT = List.copyOf(all);
        PAINT = all.stream().filter(id -> paintable(id, false)).toList();
    }

    private static void steps(String family, String id) {
        FAMILIES.put(family + "_stairs", id);
        FAMILIES.put(family + "_slab", id);
    }

    private static void dyed(String color, int wool, int concrete, int terracotta) {
        add(color + "_wool", wool);
        add(color + "_concrete", concrete);
        add(color + "_terracotta", terracotta);
    }

    private static void wood(String species, int bark, int stripped) {
        boolean nether = species.equals("crimson") || species.equals("warped");
        for (String suffix : nether ? List.of("_stem", "_hyphae") : List.of("_log", "_wood")) {
            add(species + suffix, bark);
            add("stripped_" + species + suffix, stripped);
        }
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

        // Building Wands uses a narrow hue band for shades, then a wider one for neighbors.
        // For grays the difference in tint replaces the unstable angle around the neutral axis.
        double hueDifference(Tone other) {
            if (Math.hypot(a, b) <= .04) return Math.hypot(a - other.a, b - other.b);
            return Math.atan2(Math.abs(a * other.b - b * other.a), a * other.a + b * other.b);
        }

        Match match(Tone other) {
            if (Math.abs(l - other.l) > .34) return Match.NONE;
            double source = Math.hypot(a, b), candidate = Math.hypot(other.a, other.b);
            double difference = hueDifference(other);
            if (source <= .04) {
                if (candidate <= .04 && difference <= .04) return Match.SHADE;
                return difference <= .11 ? Match.NEIGHBOR : Match.NONE;
            }
            if (candidate < .015 || Math.abs(source - candidate) > .025 + .55 * Math.max(source, candidate))
                return Match.NONE;
            if (difference <= Math.toRadians(22)) return Match.SHADE;
            return difference <= Math.toRadians(65) ? Match.NEIGHBOR : Match.NONE;
        }
    }

    private enum Match { SHADE, NEIGHBOR, NONE }

    public static List<String> catalog() { return CATALOG; }
    public static List<String> catalog(boolean creative) { return creative ? CREATIVE : CATALOG; }
    public static boolean supports(String id) { return SURVIVAL.contains(id); }
    public static boolean supports(String id, boolean creative) { return creative ? CREATIVE.contains(id) : supports(id); }
    public static boolean creativeOnly(String state) {
        String id = Plan.item(state);
        return supports(id, true) && !supports(id);
    }
    public static String swatch(String encoded) { return Plan.item(encoded); }

    public static String base(String encoded) {
        String id = swatch(encoded);
        return FAMILIES.getOrDefault(id, id);
    }

    public static Shape shape(String encoded) {
        String id = swatch(encoded);
        if (id.endsWith("_leaves")) return Shape.LEAVES;
        if (id.endsWith("_fence")) return Shape.FENCE;
        if (id.endsWith("_wall")) return Shape.WALL;
        if (id.endsWith("_stairs")) return Shape.STAIRS;
        if (id.endsWith("_slab")) return Shape.SLAB;
        return Shape.FULL;
    }

    public static boolean matches(String encoded, Shape filter) {
        return filter == Shape.ALL || shape(encoded) == filter;
    }

    /** Exact items apply to their own shape. Full-block palettes also work on matching variants. */
    static String replacement(String before, String color) {
        Shape target = shape(before);
        if (target == shape(color)) return color;
        return VARIANTS.getOrDefault(target, Map.of()).get(color);
    }

    public static boolean paintable(String id, boolean creative) {
        if (FAMILIES.containsKey(id)) return true;
        return TONES.containsKey(id) && (creative || supports(id) || WOOD.contains(id) || shape(id) == Shape.LEAVES);
    }

    public static boolean brushOnly(String encoded) {
        String id = swatch(encoded);
        return shape(id) == Shape.FENCE || shape(id) == Shape.LEAVES
                || paintable(id, true) && !supports(base(id), true);
    }

    public static List<String> catalog(boolean creative, Shape filter) {
        var all = creative ? CREATIVE_PAINT : PAINT;
        return filter == Shape.ALL ? all : all.stream().filter(id -> matches(id, filter)).toList();
    }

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

    private static boolean timber(String id) {
        return WOOD.contains(id) && !id.endsWith("_planks");
    }

    private static boolean sameFamily(String first, String second) {
        return timber(first) && timber(second)
                || shape(first) != Shape.FULL && shape(first) == shape(second);
    }

    /** Related shades, light to dark, excluding the reference. Empty stock means unrestricted. */
    public static List<String> suggest(String sample, Set<String> available) {
        return suggest(sample, available, shape(sample));
    }

    public static List<String> suggest(String sample, Set<String> available, Shape filter) {
        String reference = swatch(sample);
        return catalog(false, filter).stream().filter(id -> !id.equals(reference))
                .filter(id -> similar(reference, id) || sameFamily(reference, id))
                .filter(id -> available.isEmpty() || available.contains(id))
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()
                        .thenComparingDouble(id -> distance(reference, id))).toList();
    }

    /** Full Creative picker, including the neighboring hues beyond the light-to-dark shade ramp. */
    public static List<String> creativeSuggestions(String sample, Set<String> available) {
        return creativeSuggestions(sample, available, shape(sample));
    }

    public static List<String> creativeSuggestions(String sample, Set<String> available, Shape filter) {
        String reference = swatch(sample);
        Tone tone = TONES.get(base(sample));
        if (tone == null) return List.of();
        var shades = new ArrayList<String>();
        var neighbors = new ArrayList<String>();
        var family = new ArrayList<String>();
        for (String id : catalog(true, filter)) {
            if (id.equals(reference) || !available.isEmpty() && !available.contains(id)) continue;
            switch (tone.match(TONES.get(base(id)))) {
                case SHADE -> shades.add(id);
                case NEIGHBOR -> neighbors.add(id);
                case NONE -> { if (sameFamily(reference, id)) family.add(id); }
            }
        }
        var nearest = Comparator.comparingDouble((String id) -> distance(reference, id));
        shades.sort(Comparator.comparingDouble(Pigments::lightness).reversed().thenComparing(nearest));
        neighbors.sort(Comparator.comparingDouble((String id) -> tone.hueDifference(TONES.get(base(id)))).thenComparing(nearest));
        shades.addAll(neighbors);
        family.sort(nearest);
        shades.addAll(family);
        return List.copyOf(shades);
    }

    public static List<String> mix(String sample, Set<String> available) {
        return mix(sample, available, 1);
    }

    /** The sample remains the first slot even when no matching replacements are in stock. */
    public static List<String> mix(String sample, Set<String> available, int cells) {
        return mix(sample, available, cells, false);
    }

    public static List<String> mix(String sample, Set<String> available, int cells, boolean creative) {
        String reference = swatch(sample);
        if (!paintable(reference, creative)) return List.of();
        int size = cells <= 64 ? 3 : cells < 144 ? 4 : 5;
        var mix = new ArrayList<String>(size);
        mix.add(reference);
        // Narrow families (especially cherry and poplar leaves) can lack nearby hues.
        // Keep automatic variations in the same shape, or in wood for a log sample.
        var candidates = creative ? creativeSuggestions(reference, available) : suggest(reference, available);
        if (timber(reference)) candidates = candidates.stream().filter(Pigments::timber).toList();
        // A log and its all-bark variant share a side texture. Offer both for swaps,
        // but spend each automatic slot on a different tone.
        var colors = new HashSet<Integer>();
        colors.add(rgb(reference));
        for (String id : candidates.stream().sorted(Comparator.comparingDouble(id -> distance(reference, id))).toList()) {
            if (colors.add(rgb(id))) mix.add(id);
            if (mix.size() == size) break;
        }
        return List.copyOf(mix);
    }
}
