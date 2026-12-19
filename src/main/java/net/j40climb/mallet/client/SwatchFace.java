package net.j40climb.mallet.client;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
//? if >=26.1 {
import java.util.ArrayList;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
//? if <26.4 {
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*import net.minecraft.client.gui.GuiPipeline;
*///?}
//?} else {
/*import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
*///?}

/** One editor's swatches. A resource reload supplies new model identities and fresh sprites. */
final class SwatchFace {
    private final Direction face;
    //? if >=26.1 {
    private final Map<BlockStateModel, List<TextureAtlasSprite>> sprites = new IdentityHashMap<>();
    //?} else {
    /*private final Map<BakedModel, List<TextureAtlasSprite>> sprites = new IdentityHashMap<>();
    *///?}

    SwatchFace(Direction face) {
        this.face = face;
    }

    void draw(GuiGraphicsExtractor g, ItemStack item, int x, int y) {
        draw(g, item, x, y, false);
    }

    void draw(GuiGraphicsExtractor g, ItemStack item, int x, int y, boolean showEnds) {
        if (!(item.getItem() instanceof BlockItem block)) return;
        var state = block.getBlock().defaultBlockState();
        var minecraft = Minecraft.getInstance();
        //? if >=26.1 {
        var model = minecraft.getModelManager().getBlockStateModelSet().get(state);
        var faces = sprites.computeIfAbsent(model, this::textures);
        //?} else {
        /*var model = minecraft.getBlockRenderer().getBlockModel(state);
        var faces = sprites.computeIfAbsent(model, key -> textures(key, state));
        *///?}
        drawSprite(g, faces.getFirst(), x, y, 20);
        if (!showEnds || faces.size() == 1) return;
        // Inset alternate faces at their original aspect ratio. Keep one hit target per item.
        int size = faces.size() <= 3 ? 8 : 5;
        for (int i = 1; i < faces.size(); i++) {
            int left = x + 20 - ((i - 1) % 3 + 1) * (size + 1);
            int top = y + 20 - ((i - 1) / 3 + 1) * (size + 1);
            g.fill(left - 1, top - 1, left + size + 1, top + size + 1, 0xff202020);
            drawSprite(g, faces.get(i), left, top, size);
        }
    }

    private static void drawSprite(GuiGraphicsExtractor g, TextureAtlasSprite sprite, int x, int y, int size) {
        //? if >=26.4 {
        /*g.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, size, size);
        *///?} else if >=26.1 {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, size, size);
        //?} else {
        /*g.blit(x, y, 0, size, size, sprite);
        *///?}
    }

    //? if >=26.1 {
    private List<TextureAtlasSprite> textures(BlockStateModel model) {
        var parts = new ArrayList<BlockStateModelPart>();
        model.collectParts(RandomSource.create(42L), parts);
        var sides = new EnumMap<Direction, TextureAtlasSprite>(Direction.class);
        for (var direction : Direction.values()) {
            for (var part : parts) {
                var quads = part.getQuads(direction);
                if (!quads.isEmpty()) {
                    sides.put(direction, quads.getFirst().materialInfo().sprite());
                    break;
                }
            }
        }
        for (var part : parts) {
            for (var quad : part.getQuads(null))
                sides.putIfAbsent(quad.direction(), quad.materialInfo().sprite());
        }
        return distinct(sides, model.particleMaterial().sprite());
    }
    //?} else {
    /*private List<TextureAtlasSprite> textures(BakedModel model, BlockState state) {
        var sides = new EnumMap<Direction, TextureAtlasSprite>(Direction.class);
        for (var direction : Direction.values()) {
            var quads = model.getQuads(state, direction, RandomSource.create(42L));
            if (!quads.isEmpty()) sides.put(direction, quads.getFirst().getSprite());
        }
        for (var quad : model.getQuads(state, null, RandomSource.create(42L)))
            sides.putIfAbsent(quad.getDirection(), quad.getSprite());
        return distinct(sides, model.getParticleIcon());
    }
    *///?}

    <T> List<T> distinct(Map<Direction, T> sides, T fallback) {
        var unique = new LinkedHashSet<T>();
        if (sides.containsKey(face)) unique.add(sides.get(face));
        unique.addAll(sides.values());
        return unique.isEmpty() ? List.of(fallback) : List.copyOf(unique);
    }
}
