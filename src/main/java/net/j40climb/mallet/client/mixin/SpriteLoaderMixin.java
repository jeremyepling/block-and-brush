package net.j40climb.mallet.client.mixin;

import java.util.List;
import java.util.concurrent.Executor;
import net.j40climb.mallet.client.SwatchSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteLoader.class)
abstract class SpriteLoaderMixin {
    @Shadow @Final private Identifier location;

    // During preparation the original images are available and mip generation
    // has not started. Do the work here, outside both upload and editor rendering.
    @Inject(method = "stitch", at = @At("HEAD"))
    private void workshop$measureBlocks(List<SpriteContents> sprites, int mipLevel, Executor executor,
                                        CallbackInfoReturnable<SpriteLoader.Preparations> cir) {
        if (!TextureAtlas.LOCATION_BLOCKS.equals(location)) return;
        long start = System.nanoTime();
        long pixels = 0;
        for (var sprite : sprites) pixels += ((SwatchSprite) sprite).workshop$measure().pixelCount();
        com.mojang.logging.LogUtils.getLogger().info(
                "Block & Brush measured {} block atlas sprites ({} source pixels) in {} ms",
                sprites.size(), pixels, (System.nanoTime() - start) / 1_000_000);
    }
}
