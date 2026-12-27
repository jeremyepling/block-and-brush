package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.PalettePlaytest.distinctVisibleTextures;
import static net.j40climb.mallet.client.PalettePlaytest.logOrStem;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Fixed-seed generator comparisons using the live Creative wall's measured atlas. */
final class PaletteBenchPlaytest {
    private PaletteBenchPlaytest() {}

    static void benchmarkSubtle(BrushPreview wall, boolean reportSamples) {
        // Order and slot counts match the twelve examples in palette-evaluation.md.
        var examples = List.of(
                "mud_bricks spruce_planks jungle_wood packed_mud stripped_spruce_log",
                "stone andesite cobblestone gravel stone_bricks",
                "end_stone stripped_birch_wood sand cut_sandstone birch_planks end_stone_bricks",
                "warped_wart_block cyan_wool cyan_concrete stripped_warped_stem cyan_concrete_powder",
                "polished_tuff stone_bricks andesite pale_moss_block stone light_gray_concrete_powder",
                "brown_wool mud_bricks brown_mushroom_block spruce_planks packed_mud jungle_planks",
                "oxidized_copper weathered_copper",
                "smooth_quartz pale_oak_planks mushroom_stem stripped_pale_oak_wood",
                "cut_copper waxed_exposed_copper polished_granite bricks exposed_cut_copper granite",
                "tuff andesite stone gravel cobblestone",
                "gravel poplar_wood dead_bubble_coral_block poplar_planks white_terracotta",
                "polished_deepslate chiseled_deepslate deepslate_bricks cobbled_deepslate deepslate cracked_deepslate_bricks");
        var faces = new SwatchFace(wall, false);
        String stone = "minecraft:stone";
        var eligible = new HashSet<>(PaletteBuilder.neighbors(stone, Set.of(), wall.creative(), faces));
        eligible.add(stone);
        var catalog = new TreeSet<>(eligible);
        var logger = LogUtils.getLogger();
        var duplicates = new ArrayList<String>();
        var unsafe = new TreeSet<String>();
        int lastSeed = reportSamples ? 256 : 32, runs = 0, missing = 0, cyan = 0, ores = 0;
        logger.info("PaletteBench\tBEGIN\tv1\tSUBTLE\t{}\t{}\topaque\t{}\t{}\t0\t{}", wall.face(), wall.creative(),
                wall.support().supportsFalling(), wall.support().clearAbove(), lastSeed);
        for (int set = 0; set < examples.size(); set++) {
            var requested = Arrays.stream(examples.get(set).split(" ")).map(name -> "minecraft:" + name).toList();
            logger.info("PaletteBench\tSET\t{}\t{}", set + 1, String.join(",", requested));
            for (String item : requested) {
                String anchor = benchmarkAnchor(item, faces, eligible);
                if (anchor == null) {
                    logger.info("PaletteBench\tMISSING\t{}\t{}", set + 1, item);
                    missing++;
                    continue;
                }
                var matching = BrushColor.MAIN.forPalette(faces, anchor);
                long buildStart = System.nanoTime();
                var generate = PaletteBuilder.anchored(requested.size(), Map.of(0, anchor), Set.of(), wall.creative(),
                        matching, PaletteBuilder.Style.SUBTLE);
                long buildNanos = System.nanoTime() - buildStart, rollNanos = 0;
                var sequences = new ArrayList<String>(lastSeed + 1);
                for (int seed = 0; seed <= lastSeed; seed++) {
                    long rollStart = System.nanoTime();
                    var strip = generate.apply(seed);
                    rollNanos += System.nanoTime() - rollStart;
                    catalog.addAll(strip);
                    sequences.add(String.join(",", strip));
                    if (distinctVisibleTextures(strip, faces) != strip.size())
                        duplicates.add("set " + (set + 1) + ", " + item + ", seed " + seed + ": " + strip);
                    if (seed == 0 && item.equals(stone))
                        require(distinctVisibleTextures(strip, faces) > 1, "Expected multiple visible textures in the Stone opening");
                    var flagged = new ArrayList<String>();
                    for (String face : strip.subList(1, strip.size())) {
                        if (unsafeCompanion(WorkshopStates.swatchState(wall.source(), face, wall.face()))) unsafe.add(face);
                        String block = Pigments.swatch(face);
                        if (block.equals("minecraft:cyan_glazed_terracotta")) {
                            cyan++;
                            flagged.add(face);
                        } else if (block.endsWith("_ore")) {
                            ores++;
                            flagged.add(face);
                        }
                    }
                    if (!flagged.isEmpty()) logger.info("PaletteBench\tFLAG\t{}\t{}\t{}\t{}", set + 1, item, seed,
                            String.join(",", flagged));
                }
                if (reportSamples) logger.info("PaletteBenchTiming\t{}\t{}\t{}\t{}", item, buildNanos,
                        lastSeed + 1, rollNanos);
                runs++;
                logger.info("PaletteBench\tROLLS\t{}\t{}\t{}\t{}\t{}", set + 1, item, anchor, requested.size(),
                        String.join(";", sequences));
            }
        }
        // Use the first sorted face as a stable name for its sprite-and-tint equivalence class.
        var textures = new LinkedHashMap<Object, List<String>>();
        for (String face : catalog) textures.computeIfAbsent(faces.textureKey(face), ignored -> new ArrayList<>()).add(face);
        for (var group : textures.values()) logger.info("PaletteBench\tTEXTURE\t{}\t{}", group.getFirst(), String.join(",", group));
        logger.info("PaletteBench\tEND\t{}\t{}\t{}\t{}\t{}", runs, missing, runs * (lastSeed + 1), cyan, ores);
        if (reportSamples) {
            for (String id : new TreeSet<>(eligible)) {
                if (!faces.allowAutomatic(Pigments.swatch(id), PaletteBuilder.Style.SUBTLE)) continue;
                var tone = faces.averageTone(id);
                var texture = faces.texture(id);
                logger.info("PaletteSample\t{}\t{}\t{}\t{}\t{}\t{}\t{}\t{}", id, tone.rgb() & 0xffffff,
                        texture.lightness(), texture.chroma(), texture.edges(), texture.direction(), texture.scale(), texture.motif());
            }
        }
        require(cyan == 0 && ores == 0, "Subtle generated flagged companions: cyan glazed=" + cyan + ", ores=" + ores);
        require(duplicates.isEmpty(), "Subtle generated duplicate visible textures: " + String.join("; ", duplicates));
        require(unsafe.isEmpty(), "Subtle generated block entities, infested blocks or mechanisms: " + unsafe);
        require(runs == 61 && missing == 0, "Incomplete reference benchmark: " + runs + " present, " + missing + " missing");
        var stock = Set.of(stone, "minecraft:dispenser", "minecraft:crafter", "minecraft:infested_stone");
        var matching = BrushColor.MAIN.forPalette(faces, stone);
        var restricted = PaletteBuilder.anchored(4, Map.of(0, stone), stock, wall.creative(), matching,
                PaletteBuilder.Style.SUBTLE).apply(0);
        require(restricted.equals(List.of(stone)), "Subtle generated a mechanism or infested block in restricted stock: " + restricted);
        var solid = new BrushDraft(BrushSettings.defaults("paint", List.of(stone), 0));
        var palette = new BrushPalette(solid);
        palette.inventory = true;
        require(BrushPattern.of(solid.mode, solid.pattern) == BrushPattern.SOLID
                && palette.style == PaletteBuilder.Style.SUBTLE && palette.locked.isEmpty(),
                "Expected an unpinned Subtle Solid");
        var solidStock = Set.of("minecraft:dispenser");
        require(!palette.shuffle(solid, solidStock, false, faces) && palette.colors.equals(List.of(stone)),
                "A one-swatch Solid shuffled to a stocked dispenser despite Subtle");
        palette.style = PaletteBuilder.Style.NATURAL;
        boolean shuffled = palette.shuffle(solid, solidStock, false, faces);
        var natural = solid.settings().paletteStrip();
        require(shuffled && natural.equals(palette.colors) && natural.size() == 1
                && solidStock.contains(Pigments.swatch(natural.getFirst())) && WorkshopStates.validSwatch(natural.getFirst()),
                "Expected Natural Solid to shuffle to one valid dispenser swatch, got " + natural
                        + " (palette " + palette.colors + ", shuffle returned " + shuffled + ")");
    }

    private static boolean unsafeCompanion(BlockState state) {
        return state.hasBlockEntity() || state.getBlock() instanceof InfestedBlock || state.isSignalSource()
                || state.hasProperty(BlockStateProperties.TRIGGERED) || state.hasProperty(BlockStateProperties.POWERED)
                || state.hasProperty(BlockStateProperties.LIT);
    }

    static void checkManualMechanisms(BrushScreen editor) {
        var items = new HashSet<String>();
        for (int i = 0; i < editor.atlasRows() * PalettePlaytest.COLUMNS; i++)
            for (String choice : editor.colorMembers(i)) items.add(Pigments.swatch(choice));
        require(items.containsAll(List.of("minecraft:dispenser", "minecraft:crafter", "minecraft:infested_stone",
                "minecraft:redstone_block", "minecraft:redstone_lamp")), "The manual picker omitted a mechanism or infested block");
    }

    static void checkReciprocalSubtle(BrushPreview wall) {
        var faces = new SwatchFace(wall, false);
        for (var pair : List.of(List.of("minecraft:oxidized_copper", "minecraft:weathered_copper"),
                List.of("minecraft:cobblestone", "minecraft:stone"))) {
            var stock = Set.copyOf(pair);
            for (var ordered : List.of(pair, pair.reversed())) {
                String anchor = ordered.getFirst();
                var matching = BrushColor.MAIN.forPalette(faces, anchor);
                var strip = PaletteBuilder.anchored(2, Map.of(0, anchor), stock, wall.creative(), matching,
                        PaletteBuilder.Style.SUBTLE).apply(0);
                require(strip.equals(ordered), "Subtle did not match the supported pair from " + anchor + ": " + strip);
            }
        }
    }

    static void logAnchorShuffles(BrushPreview wall) {
        var faces = new SwatchFace(wall, false);
        String stone = "minecraft:stone";
        var eligible = new HashSet<>(PaletteBuilder.neighbors(stone, Set.of(), wall.creative(), faces));
        eligible.add(stone);
        var logger = LogUtils.getLogger();
        for (String name : List.of("copper_block", "cut_copper", "exposed_copper", "exposed_cut_copper", "smooth_quartz",
                "jungle_planks", "jungle_log", "stripped_jungle_log", "pale_oak_planks", "stripped_pale_oak_log",
                "stripped_acacia_log", "terracotta", "orange_terracotta", "bricks", "granite")) {
            String requested = "minecraft:" + name;
            String anchor = benchmarkAnchor(requested, faces, eligible);
            if (anchor == null) {
                logger.info("PaletteAnchor\tMISSING\t{}", requested);
                continue;
            }
            var matching = BrushColor.MAIN.forPalette(faces, anchor);
            for (var style : List.of(PaletteBuilder.Style.SUBTLE, PaletteBuilder.Style.NATURAL)) {
                var generate = PaletteBuilder.anchored(BrushSettings.DEFAULT_MIX_SIZE, Map.of(0, anchor),
                        Set.of(), wall.creative(), matching, style);
                for (int seed = 0; seed <= 256; seed++) {
                    logger.info("PaletteAnchor\t{}\t{}\t{}\t{}\t{}", style, requested, anchor, seed,
                            String.join(",", generate.apply(seed)));
                }
            }
        }
    }

    private static String benchmarkAnchor(String item, SwatchFace faces, Set<String> eligible) {
        if (eligible.contains(item) && !logOrStem(item)) return item;
        String timber = item;
        if (item.endsWith("_wood")) timber = item.substring(0, item.length() - 5) + "_log";
        if (item.endsWith("_hyphae")) timber = item.substring(0, item.length() - 7) + "_stem";
        if (logOrStem(timber)) {
            for (String side : faces.automaticVariants(timber, timber)) if (eligible.contains(side)) return side;
        }
        return null;
    }

}
