package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.IdentityHashMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.client.mixin.SpriteContentsAccessor;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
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
*///?}

/** One editor's swatches. A resource reload supplies new model identities and fresh sprites. */
final class SwatchFace implements Pigments.Faces {
    private final Direction target;
    private final boolean supportsFalling;
    //? if >=26.1 {
    private final Map<BlockStateModel, TextureAtlasSprite> sprites = new IdentityHashMap<>();
    //?} else {
    /*private final Map<BakedModel, TextureAtlasSprite> sprites = new IdentityHashMap<>();
    *///?}

    private final String source;
    private final Map<String, BlockState> states = new HashMap<>();
    private record Sample(Pigments.Tone tone, double contrast) {}
    private final Map<TextureAtlasSprite, Sample> colors = new IdentityHashMap<>();
    private final Map<TextureAtlasSprite, SwatchSample> metadata = new IdentityHashMap<>();

    SwatchFace(BrushPreview preview) {
        target = preview.face();
        supportsFalling = preview.supportsFalling();
        source = preview.source();
    }

    boolean matches(BrushPreview preview) {
        return supportsFalling == preview.supportsFalling() && target == preview.face() && source.equals(preview.source());
    }

    private BlockState state(String id) {
        return states.computeIfAbsent(id, key -> WorkshopStates.swatchState(source, key, target));
    }

    private TextureAtlasSprite texture(String id) {
        BlockState state = state(id);
        var minecraft = Minecraft.getInstance();
        //? if >=26.1 {
        var model = minecraft.getModelManager().getBlockStateModelSet().get(state);
        return sprites.computeIfAbsent(model, key -> sprite(key, target));
        //?} else {
        /*var model = minecraft.getBlockRenderer().getBlockModel(state);
        return sprites.computeIfAbsent(model, key -> sprite(key, state, target));
        *///?}
    }

    @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
        return WorkshopStates.materials().stream().filter(id -> Pigments.matches(id,filter)).toList();
    }

    @Override public boolean supported(String item) {
        return supportsFalling || !(state(item).getBlock() instanceof net.minecraft.world.level.block.FallingBlock);
    }

    @Override public List<String> variants(String item, String sample) {
        var rotations = WorkshopStates.rotations(item);
        if (rotations.isEmpty()) return List.of(item);
        // The same sprite can be visible in several orientations. Prefer the current choice.
        var unique = new LinkedHashMap<TextureAtlasSprite, String>();
        if (rotations.containsKey(sample)) unique.put(texture(sample), sample);
        unique.putIfAbsent(texture(item), item);
        for (String key : rotations.keySet()) unique.putIfAbsent(texture(key), key);
        return List.copyOf(unique.values());
    }

    @Override public Pigments.Tone tone(String id) {
        // Foliage is biome tinted. Shaped items use the color of their base material.
        var known = Pigments.Faces.super.tone(id);
        if (known != null && Pigments.shape(id) != BrushSettings.Shape.FULL) return known;
        return sample(id).tone();
    }

    @Override public double contrast(String id) {
        return sample(id).contrast();
    }

    private Sample sample(String id) {
        return colors.computeIfAbsent(texture(id), SwatchFace::average);
    }

    // A full scan is only needed by metadata readers. Sharing the sprite cache key
    // means different block IDs using the same face pay for that scan just once.
    SwatchSample metadata(String id) {
        return metadata.computeIfAbsent(texture(id), sprite -> {
            var image = ((SpriteContentsAccessor) (Object) sprite.contents()).workshop$originalImage();
            return SwatchSample.measure(image.getWidth(), image.getHeight(), (x, y) -> pixel(image, x, y));
        });
    }

    private static int pixel(NativeImage image, int x, int y) {
        //? if >=26.1 {
        return image.getPixel(x, y);
        //?} else {
        /*int abgr = image.getPixelRGBA(x, y);
        return (abgr & 0xff00ff00) | (abgr & 255) << 16 | (abgr >>> 16 & 255);
        *///?}
    }

    // Preserve the palette's existing first-frame sampling and contrast score.
    private static Sample average(TextureAtlasSprite sprite) {
        var contents = sprite.contents();
        var image = ((SpriteContentsAccessor) (Object) contents).workshop$originalImage();
        int w = Math.min(32, contents.width()), h = Math.min(32, contents.height());
        double red = 0, green = 0, blue = 0, weight = 0, sum = 0, squares = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int u = (2 * x + 1) * contents.width() / (2 * w);
            int v = (2 * y + 1) * contents.height() / (2 * h);
            int pixel = pixel(image, u, v);
            int alpha = pixel >>> 24;
            red += Pigments.Tone.linear(pixel >> 16) * alpha;
            green += Pigments.Tone.linear(pixel >> 8) * alpha;
            blue += Pigments.Tone.linear(pixel) * alpha;
            double value = (.2126 * (pixel >> 16 & 255) + .7152 * (pixel >> 8 & 255) + .0722 * (pixel & 255)) / 255;
            sum += value * alpha;
            squares += value * value * alpha;
            weight += alpha;
        }
        if (weight == 0) return new Sample(Pigments.Tone.of(0x808080), 0);
        double mean = sum / weight;
        double deviation = Math.sqrt(Math.max(0, squares / weight - mean * mean));
        return new Sample(Pigments.Tone.of(BrushLayout.channel(red / weight) << 16
                | BrushLayout.channel(green / weight) << 8 | BrushLayout.channel(blue / weight)), Math.min(1, deviation * 8));
    }

    private final Map<String, ItemStack> items = new HashMap<>();

    ItemStack item(String id) {
        id = Pigments.swatch(id);
        //? if >=26.1 {
        return items.computeIfAbsent(id, key -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(key))));
        //?} else {
        /*return items.computeIfAbsent(id, key -> new ItemStack(BuiltInRegistries.ITEM.get(Identifier.parse(key))));
        *///?}
    }

    @FunctionalInterface
    interface Overlay {
        void draw(int index, String id, int x, int y, int size, boolean available);
    }

    /** Same left-to-right order, spacing and textures in every palette view. Returns the right edge. */
    int drawStrip(GuiGraphicsExtractor g, List<String> colors, int left, int centerY, Overlay overlay) {
        int stride = BrushLayout.swatchStride(colors.size());
        int size = Math.min(16, stride), y = centerY - size / 2;
        int x = left;
        for (int i = 0; i < colors.size(); i++, x += stride) {
            String id = colors.get(i);
            boolean available = WorkshopStates.validSwatch(id);
            if (available) draw(g, id, x, y, size);
            if (overlay != null) overlay.draw(i, id, x, y, size, available);
        }
        return x;
    }

    void draw(GuiGraphicsExtractor g, String id, int x, int y, int size) {
        if (Pigments.shape(id) != BrushSettings.Shape.FULL) {
            g.item(item(id), x + size / 2 - 8, y + size / 2 - 8);
            return;
        }
        var sprite = texture(id);
        //? if >=26.4 {
        /*g.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, size, size);
        *///?} else if >=26.1 {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, size, size);
        //?} else {
        /*g.blit(x, y, 0, size, size, sprite);
        *///?}
    }

    //? if >=26.1 {
    private TextureAtlasSprite sprite(BlockStateModel model, Direction face) {
        var parts = new ArrayList<BlockStateModelPart>();
        model.collectParts(RandomSource.create(42L), parts);
        for (var part : parts) {
            var quads = part.getQuads(face);
            if (!quads.isEmpty()) return quads.getFirst().materialInfo().sprite();
        }
        // Partial blocks can have exposed faces that aren't culled against a neighbor.
        for (var part : parts) {
            for (var quad : part.getQuads(null))
                if (quad.direction() == face) return quad.materialInfo().sprite();
        }
        return model.particleMaterial().sprite();
    }
    //?} else {
    /*private TextureAtlasSprite sprite(BakedModel model, BlockState state, Direction face) {
        var quads = model.getQuads(state, face, RandomSource.create(42L));
        if (!quads.isEmpty()) return quads.getFirst().getSprite();
        for (var quad : model.getQuads(state, null, RandomSource.create(42L)))
            if (quad.getDirection() == face) return quad.getSprite();
        return model.getParticleIcon();
    }
    *///?}
}
