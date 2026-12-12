package net.j40climb.mallet.client;

import java.util.IdentityHashMap;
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
    private final Map<BlockStateModel, TextureAtlasSprite> sprites = new IdentityHashMap<>();
    //?} else {
    /*private final Map<BakedModel, TextureAtlasSprite> sprites = new IdentityHashMap<>();
    *///?}

    SwatchFace(Direction face) {
        this.face = face;
    }

    void draw(GuiGraphicsExtractor g, ItemStack item, int x, int y) {
        if (!(item.getItem() instanceof BlockItem block)) return;
        var state = block.getBlock().defaultBlockState();
        var minecraft = Minecraft.getInstance();
        //? if >=26.1 {
        var model = minecraft.getModelManager().getBlockStateModelSet().get(state);
        var sprite = sprites.computeIfAbsent(model, this::sprite);
        //? if <26.4 {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 20, 20);
        //?} else {
        /*g.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, 20, 20);
        *///?}
        //?} else {
        /*var model = minecraft.getBlockRenderer().getBlockModel(state);
        var sprite = sprites.computeIfAbsent(model, key -> sprite(key, state));
        g.blit(x, y, 0, 20, 20, sprite);
        *///?}
    }

    //? if >=26.1 {
    private TextureAtlasSprite sprite(BlockStateModel model) {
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
    /*private TextureAtlasSprite sprite(BakedModel model, BlockState state) {
        var quads = model.getQuads(state, face, RandomSource.create(42L));
        if (!quads.isEmpty()) return quads.getFirst().getSprite();
        for (var quad : model.getQuads(state, null, RandomSource.create(42L)))
            if (quad.getDirection() == face) return quad.getSprite();
        return model.getParticleIcon();
    }
    *///?}
}
