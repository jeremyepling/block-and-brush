package net.j40climb.mallet.brush;

import java.util.*;
import net.j40climb.mallet.brush.BrushSettings.Shape;
import net.j40climb.mallet.brush.BrushSettings.Tuning;
import net.j40climb.mallet.edit.Plan;

/** Brush swatches and the original full-block catalog used by construction. No game registry is needed for color matching. */
public final class Pigments {
    private Pigments() {}

    // Mean linear RGB of vanilla 26.1.2 side sprites, encoded as sRGB. Resource packs may differ.
    private static final Map<String, Tone> TONES = new LinkedHashMap<>();
    private static final Map<String, Tone> LOG_SIDES = new HashMap<>();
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
        wood("oak", 0x715834, 0xb29157, 0x9d7e4c, 0xa2834f);
        wood("spruce", 0x3c2712, 0x745a35, 0x6f5230, 0x725733);
        wood("birch", 0xe0dfdb, 0xc5b177, 0xc5b88f, 0xc0ad76);
        wood("jungle", 0x57451a, 0xac8555, 0x9b714c, 0xa67c53);
        wood("acacia", 0x696258, 0xaf5d3c, 0x9d5939, 0xa75b34);
        wood("dark_oak", 0x3e2f1b, 0x493924, 0x452e17, 0x432d17);
        wood("mangrove", 0x554429, 0x783730, 0x68332b, 0x6e2d2c);
        wood("cherry", 0x38222d, 0xd79195, 0xca9d96, 0xdda7a0);
        wood("crimson", 0x611c24, 0x8a3a5a, 0x74334a, 0x7b3953);
        wood("warped", 0x3f4451, 0x3a9794, 0x377573, 0x35837f);
        //? if >= 26.1.2 {
        wood("pale_oak", 0x5a504d, 0xf6eeed, 0xd1c9c8, 0xece4e3);
        add("chiseled_resin_bricks", 0xcb5b1c);
        add("resin_block", 0xdb691e);
        add("resin_bricks", 0xd05f1c);
        //? }
    }
    private static final List<String> CREATIVE = List.copyOf(TONES.keySet());
    private static final List<String> CATALOG = CREATIVE.subList(0, SURVIVAL.size());

    // Color references for automatic mixes. The live picker uses the block registry.
    private static final Map<String, String> FAMILIES = new LinkedHashMap<>();
    private static final List<String> PAINT;
    static {
        //? if >=26.3 {
        /*add("poplar_planks", 0x978b80);
        wood("poplar", 0x503d2b, 0xa5998c, 0x8d8075, 0x988c82);
        add("orange_poplar_leaves", 0xc15b18);
        add("red_poplar_leaves", 0xa12e28);
        add("yellow_poplar_leaves", 0xda8d29);
        *///?}
        // Vanilla 26.3 side sprites for the initial server preview. Keep the construction catalog separate.
        add("gravel", 0x858180);
        add("sand", 0xdbd0a4);
        add("red_sand", 0xbf6721);
        add("coarse_dirt", 0x7d5a3f);
        add("rooted_dirt", 0x946b52);
        //? if >=26.1.2 {
        add("pale_moss_block", 0x6c726a);
        //? }
        add("black_concrete_powder", 0x1b1c21);
        add("blue_concrete_powder", 0x464aa7);
        add("brown_concrete_powder", 0x7e5536);
        add("cyan_concrete_powder", 0x25959d);
        add("gray_concrete_powder", 0x4d5155);
        add("green_concrete_powder", 0x61782d);
        add("light_blue_concrete_powder", 0x4bb5d6);
        add("light_gray_concrete_powder", 0x9b9b95);
        add("lime_concrete_powder", 0x7ebe2a);
        add("magenta_concrete_powder", 0xc155b9);
        add("orange_concrete_powder", 0xe38522);
        add("pink_concrete_powder", 0xe59bb6);
        add("purple_concrete_powder", 0x8438b2);
        add("red_concrete_powder", 0xa93633);
        add("white_concrete_powder", 0xe2e4e4);
        add("yellow_concrete_powder", 0xe9c739);
        // Exterior sprites. The interior is a connection state, not a placeable rotation.
        add("brown_mushroom_block", 0x957051);
        add("red_mushroom_block", 0xc93937);
        add("mushroom_stem", 0xcbc5ba);
        add("smithing_table", 0x3f292c);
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

        var all = new ArrayList<>(TONES.keySet());
        all.addAll(FAMILIES.keySet());
        PAINT = List.copyOf(all);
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

    // New logs face the surface with their rings, wood shows bark. Use the
    // corresponding vanilla faces for the initial preview before client sampling.
    private static void wood(String species, int bark, int strippedBark, int rings, int strippedRings) {
        boolean nether = species.equals("crimson") || species.equals("warped");
        String log = species + (nether ? "_stem" : "_log");
        String wood = species + (nether ? "_hyphae" : "_wood");
        add(log, rings);
        add("stripped_" + log, strippedRings);
        add(wood, bark);
        add("stripped_" + wood, strippedBark);
        LOG_SIDES.put("minecraft:" + log, Tone.of(bark));
        LOG_SIDES.put("minecraft:stripped_" + log, Tone.of(strippedBark));
    }

    private static void add(String id, int rgb) {
        TONES.put("minecraft:" + id, Tone.of(rgb));
    }

    // OKLab separates the lightness of a shade from its tint.
    public record Tone(int rgb, double l, double a, double b) {
        private static final double[] LINEAR = java.util.stream.IntStream.range(0, 256)
                .mapToDouble(Tone::decodeChannel).toArray();

        public static double linear(int channel) {
            return LINEAR[channel & 255];
        }

        private static double decodeChannel(int channel) {
            double c = channel / 255.0;
            return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
        }

        public static Tone of(int rgb) {
            double r = linear(rgb >> 16), g = linear(rgb >> 8), b = linear(rgb);
            double l = Math.cbrt(.4122214708*r + .5363325363*g + .0514459929*b);
            double m = Math.cbrt(.2119034982*r + .6806995451*g + .1073969566*b);
            double s = Math.cbrt(.0883024619*r + .2817188376*g + .6299787005*b);
            return new Tone(rgb, .2104542553*l + .7936177850*m - .0040720468*s,
                    1.9779984951*l - 2.4285922050*m + .4505937099*s,
                    .0259040371*l + .7827717662*m - .8086757660*s);
        }

    }

    public static List<String> catalog() { return CATALOG; }
    public static List<String> catalog(boolean creative) { return creative ? CREATIVE : CATALOG; }
    public static boolean supports(String id) { return SURVIVAL.contains(id); }
    public static boolean supports(String id, boolean creative) { return creative ? CREATIVE.contains(id) : supports(id); }
    public static String swatch(String encoded) { return Plan.item(encoded); }

    // Registry membership proves placement, not normal access to the item. Use the
    // ordinary counterpart only when a fresh stroke samples a restricted world block.
    private static final Map<String,String> CREATIVE_ITEMS = Map.of(
            "minecraft:reinforced_deepslate", "minecraft:deepslate",
            "minecraft:budding_amethyst", "minecraft:amethyst_block",
            "minecraft:dirt_path", "minecraft:dirt",
            "minecraft:infested_stone", "minecraft:stone",
            "minecraft:infested_cobblestone", "minecraft:cobblestone",
            "minecraft:infested_stone_bricks", "minecraft:stone_bricks",
            "minecraft:infested_mossy_stone_bricks", "minecraft:mossy_stone_bricks",
            "minecraft:infested_cracked_stone_bricks", "minecraft:cracked_stone_bricks",
            "minecraft:infested_chiseled_stone_bricks", "minecraft:chiseled_stone_bricks",
            "minecraft:infested_deepslate", "minecraft:deepslate");

    public static String sampleItem(String encoded, boolean creative) {
        String item = swatch(encoded);
        if (item.equals("minecraft:petrified_oak_slab")) return "minecraft:oak_slab";
        return creative ? item : CREATIVE_ITEMS.getOrDefault(item, item);
    }

    public static boolean suggestible(String encoded, boolean creative) {
        return swatch(encoded).equals(sampleItem(encoded, creative));
    }

    public static boolean log(String id) {
        return id.endsWith("_log") || id.endsWith("_stem") && !id.substring(id.indexOf(':') + 1).equals("mushroom_stem");
    }

    public static String sideGrain(String item, boolean horizontalSurface) {
        return item + (horizontalSurface ? "[axis=x]" : "[axis=y]");
    }

    /** Logs and all-bark blocks intentionally have a single manual swatch each. */
    public static boolean timber(String id) {
        return log(id) || id.endsWith("_wood") || id.endsWith("_hyphae");
    }

    public static String base(String encoded) {
        String id = swatch(encoded);
        return FAMILIES.getOrDefault(id, id);
    }

    /** Resolve newer material families from the active registry without expanding the server catalog. */
    public static String colorSource(String choice, java.util.function.Predicate<String> registered) {
        String id = swatch(choice);
        String mapped = FAMILIES.get(id);
        if (mapped != null && registered.test(mapped)) return mapped;
        var shape = shape(id);
        if (shape != Shape.STAIRS && shape != Shape.SLAB && shape != Shape.WALL) return choice;
        String stem = id.substring(0, id.lastIndexOf('_'));
        if (stem.equals("minecraft:petrified_oak")) stem = "minecraft:oak";
        for (String suffix : List.of("", "s", "_block", "_planks")) {
            String parent = stem + suffix;
            if (registered.test(parent)) return parent;
        }
        return choice;
    }

    public static Shape shape(String encoded) {
        String id = swatch(encoded);
        if (id.endsWith("_trapdoor")) return Shape.TRAPDOOR;
        if (id.endsWith("_fence_gate")) return Shape.GATE;
        if (id.endsWith("_pane") || id.endsWith("_bars")) return Shape.PANE;
        if (id.endsWith("_leaves")) return Shape.LEAVES;
        if (id.endsWith("_fence")) return Shape.FENCE;
        if (id.endsWith("_wall")) return Shape.WALL;
        if (id.endsWith("_stairs")) return Shape.STAIRS;
        if (id.endsWith("_slab")) return Shape.SLAB;
        return Shape.FULL;
    }

    /** Leaves fill a cube, but retain their own shape for tinting. */
    public static Shape paletteShape(String encoded) {
        Shape shape = shape(encoded);
        return shape == Shape.LEAVES ? Shape.FULL : shape;
    }

    public static boolean matches(String encoded, Shape filter) {
        return filter == Shape.ALL || (filter == Shape.FULL ? paletteShape(encoded) : shape(encoded)) == filter;
    }

    /** Optional broader pool for the editor and automatic matching. Other shape families stay separate. */
    public static boolean matches(String encoded, Shape filter, boolean stairsAndSlabs) {
        if (stairsAndSlabs && fullOrStepped(filter)) return fullOrStepped(paletteShape(encoded));
        return matches(encoded, filter);
    }

    private static boolean fullOrStepped(Shape shape) {
        return shape == Shape.FULL || shape == Shape.STAIRS || shape == Shape.SLAB;
    }

    private static final java.util.regex.Pattern ORIENTED = java.util.regex.Pattern.compile(
            "[a-z0-9_.-]+:[a-z0-9_./-]+\\[(?:axis=[xyz]|facing=north|facing=south|facing=east|facing=west|facing=up|facing=down|orientation=[a-z]+_[a-z]+)\\]");

    static boolean oriented(String id) {
        return id.length() <= 256 && ORIENTED.matcher(id).matches();
    }

    public static boolean paintable(String id, boolean creative) {
        if (id.indexOf('[') >= 0) {
            if (!oriented(id) || shape(id) != Shape.FULL) return false;
            if (timber(swatch(id)) && !(log(swatch(id)) && id.contains("[axis="))) return false;
            id = swatch(id);
        }
        return FAMILIES.containsKey(id) || TONES.containsKey(id);
    }

    public static List<String> catalog(boolean creative, Shape filter) {
        return filter == Shape.ALL ? PAINT : PAINT.stream().filter(id -> matches(id, filter)).toList();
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
        return ColorMatch.distance(x, y);
    }

    /** The sample remains the first slot even when no matching replacements are in stock. */
    public static List<String> mix(String sample, Set<String> available) {
        return mix(sample, available, false);
    }

    public static List<String> mix(String sample, Set<String> available, boolean creative) {
        return mix(sample, available, creative, Tuning.DEFAULT, false);
    }

    static final double VALUE_TOLERANCE = .05;

    private record Choice(String id, Tone tone, double delta, double tint) {
        boolean sameValue() {
            return Math.abs(delta) <= VALUE_TOLERANCE;
        }

        double score(double target, double colorShift) {
            return Math.abs(Math.abs(delta) - target) + .85 * Math.abs(tint - colorShift);
        }
    }

    /** Uncapped OKLab deviations and local contrast of one visible face. */
    public record Texture(double lightness, double chroma, double edges, double direction, double scale, double motif) {
        public Texture(double lightness, double chroma, double edges, double direction, double scale) {
            this(lightness, chroma, edges, direction, scale, 0);
        }
        public Texture(double lightness, double chroma, double edges) {
            this(lightness, chroma, edges, 0, 0);
        }

        static final Texture NONE = new Texture(0, 0, 0);

        // Separate chromatic flecks from light/dark grain. A combined distance
        // alone lets a few saturated pixels hide in a low-contrast face.
        boolean quiet(Tone color) {
            // A saturated surface can carry more color grain than a gray one.
            // Brightness variance and abrupt edges still veto it independently.
            double limit = Math.min(.035, .018 + .24 * Math.hypot(color.a(), color.b()));
            return chroma <= limit && lightness <= .10 && edges <= .125;
        }

        // Penalize conspicuous grain progressively within the hard quiet limits.
        double distraction() {
            double contrast = Math.max(chroma / .025, Math.max(lightness / .085, edges / .10));
            return Math.max(0, contrast - .7) + 2.5 * motif;
        }

        double grain(double contrast) {
            return Math.min(1, Math.abs(direction) / .35) * Math.min(1, edges / contrast);
        }

        // Distinct textures at the same contrast can have very different grain.
        // Fade the structural signal on nearly flat faces.
        double structure(Texture other) {
            double strength = Math.min(1, Math.min(edges, other.edges) / .04);
            return strength * Math.hypot(.045 * (direction - other.direction), .10 * (scale - other.scale));
        }

        double distance(Texture other) {
            return Math.hypot(Math.hypot(lightness - other.lightness, chroma - other.chroma), edges - other.edges);
        }
    }

    /** The client can project a single eligible item into several visible, selectable faces. */
    public interface Faces {
        default List<String> materials(boolean creative, Shape filter) { return catalog(creative,filter); }
        default boolean included(String face) { return true; }
        default boolean supported(String item) { return true; }
        default boolean allowAutomatic(String item, PaletteBuilder.Style style) { return true; }
        default List<String> variants(String item, String sample) { return List.of(item); }
        default List<String> automaticVariants(String item, String sample) { return variants(item, sample); }
        // Additional browser matches never enter the list of automatic palette candidates.
        default List<Tone> components(String choice) { return List.of(); }
        default boolean dominant(String choice) { return !components(choice).isEmpty(); }
        default boolean visibleAverage(String choice) { return true; }
        // RMS contrast of the visible face, normalized to the typical range of block sprites.
        default double contrast(String choice) { return 0; }
        // A client with loaded models uses the displayed sprite and tint.
        default Object textureKey(String choice) { return choice; }
        default Texture texture(String choice) { return Texture.NONE; }
        default Tone averageTone(String choice) { return tone(choice); }
        default Tone tone(String choice) { return TONES.get(base(choice)); }
    }

    static final Faces CATALOG_FACES = new Faces() {
        @Override public List<String> automaticVariants(String item, String sample) {
            return log(item) ? List.of(sideGrain(item, false)) : variants(item, sample);
        }

        @Override public Object textureKey(String choice) {
            String id = swatch(choice);
            if (!choice.contains("[axis=") || !LOG_SIDES.containsKey(id)) return choice;
            return id.endsWith("_log") ? id.substring(0, id.length() - 4) + "_wood"
                    : id.substring(0, id.length() - 5) + "_hyphae";
        }

        @Override public Tone tone(String choice) {
            Tone side = choice.contains("[axis=") ? LOG_SIDES.get(swatch(choice)) : null;
            return side == null ? Faces.super.tone(choice) : side;
        }
    };

    // Both browsers and generated palettes start from the same visible faces.
    // Only automatic placement needs a support check across the entire selection.
    static List<String> candidates(String sample, Set<String> available, Shape filter,
                                   boolean creative, Faces faces, PaletteBuilder.Style automaticStyle) {
        boolean automatic = automaticStyle != null;
        var result = new ArrayList<String>();
        for (String item : faces.materials(creative, filter)) {
            if (!suggestible(item, creative) || !available.isEmpty() && !available.contains(item)) continue;
            if (automatic && (!faces.supported(item) || !faces.allowAutomatic(item, automaticStyle))) continue;
            var variants = automatic ? faces.automaticVariants(item, sample) : faces.variants(item, sample);
            for (String face : variants) if (faces.included(face)) result.add(face);
        }
        return result;
    }

    private static List<Choice> choices(String sample, Set<String> available, Shape filter,
                                        boolean creative, Faces faces) {
        Tone source = faces.tone(sample);
        if (source == null) return List.of();
        var choices = new ArrayList<Choice>();
        for (String choice : candidates(sample, available, filter, creative, faces, null)) {
            Tone other = faces.tone(choice);
            choices.add(new Choice(choice, other, other.l - source.l,
                    ColorMatch.tint(other, source)));
        }
        return choices;
    }

    /** The hue browser starts with every eligible face, lightest first. */
    public static List<String> suggestions(String sample, Set<String> available, Shape filter, boolean creative) {
        return suggestions(swatch(sample), available, filter, creative, CATALOG_FACES);
    }

    public static List<String> suggestions(String sample, Set<String> available, Shape filter,
                                           boolean creative, Faces faces) {
        return candidates(sample, available, filter, creative, faces, null).stream()
                .sorted(Comparator.comparingDouble((String id) -> faces.tone(id).l).reversed()).toList();
    }

    /** Retain slot zero for editing and resampling. Only the displayed gradient follows lightness. */
    public static List<String> orderedGradient(BrushSettings settings) {
        var ramp = settings.mix();
        if (settings.tuning().weight() >= 0 && !settings.tuning().ordered())
            ramp = ramp.stream().sorted(Comparator.comparingDouble(Pigments::lightness)).toList();
        return settings.tuning().reversed() ? ramp.reversed() : ramp;
    }

    public static List<String> mix(String sample, Set<String> available, boolean creative,
                                   Tuning tuning, boolean gradient) {
        String reference = swatch(sample);
        if (reference.equals(Plan.AIR)) return List.of();
        // Manual choices come from the registry. A color without a measured tone stays a single swatch.
        if (!paintable(reference, creative)) return List.of(oriented(sample) ? sample : reference);
        int size = BrushSettings.DEFAULT_MIX_SIZE;
        var options = choices(reference, available, paletteShape(reference), creative, CATALOG_FACES);
        var result = new ArrayList<String>(size);
        result.add(oriented(sample) && shape(sample) == Shape.FULL && !timber(reference) ? sample : reference);
        double range = switch (tuning.range()) { case 0 -> .08; case 1 -> .16; default -> .28; };
        double variation = switch (tuning.variation()) { case 0 -> 0; case 1 -> .025; default -> .09; };
        // A ramp near black or white needs more stops on the opposite side of its anchor.
        double step = 2 * range / (size - 1);
        double value = lightness(reference);
        int below = Math.clamp(Math.round((value - Math.clamp(value - range, .12, .96 - 2 * range)) / step),
                0, size - 1);
        for (int slot = 1; slot < size; slot++) {
            // Spend one slot per distinct color, even for blocks sharing a side sprite.
            int previous = rgb(result.getLast());
            options.removeIf(c -> c.tone.rgb == previous);
            if (options.isEmpty()) break;
            double target = gradient ? (slot <= below ? -slot : slot - below) * step
                    : range * switch (slot) { case 1 -> .25; case 2 -> .65; case 3 -> .45; default -> 1; };
            double tint = variation * (gradient ? .5 : slot == 1 ? .4 : 1);
            Choice best = null;
            double bestScore = Double.POSITIVE_INFINITY;
            for (var c : options) {
                double score;
                if (gradient) {
                    // Keep the requested signed distance from the anchor dominant.
                    score = 3 * Math.abs(c.delta - target) + Math.abs(c.tint - tint);
                } else {
                    score = c.score(target, tint);
                    // Favor close matches, allowing a change of hue at the same value.
                    // Remixes have their own range control, independent of the picker window.
                    if (Math.abs(c.delta) > .18 || c.tint > .13) score += c.sameValue() ? .01 : .035;
                    // Avoid spending several slots on near-identical tints.
                    for (var used : result)
                        score += Math.max(0, .035 - distance(c.id, used));
                }
                if (score < bestScore) {
                    best = c;
                    bestScore = score;
                }
            }
            result.add(best.id);
        }
        return List.copyOf(result);
    }
}
