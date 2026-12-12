package net.j40climb.mallet.client.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.j40climb.mallet.client.BrushTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >=26.1 {
@Mixin(net.minecraft.client.renderer.chunk.RenderSectionRegion.class)
abstract class BrushRegionMixin {
    @Shadow @Final private net.minecraft.client.multiplayer.ClientLevel level;
//?} else {
/*@Mixin(net.minecraft.client.renderer.chunk.RenderChunkRegion.class)
abstract class BrushRegionMixin {
    @Shadow @Final protected net.minecraft.world.level.Level level;
*///?}
    @Unique private Long2ObjectMap<BlockState> workshop$blocks;

    @Unique private boolean workshop$captured;

    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void workshop$state(BlockPos pos, CallbackInfoReturnable<BlockState> ci) {
        // A region can be constructed before the server preview arrives. Freeze the snapshot
        // at first mesh read so every block in this compilation uses the same revision.
        if (!workshop$captured) {
            workshop$captured = true;
            workshop$blocks = BrushTerrain.snapshot(level);
        }
        if (workshop$blocks == null) return;
        BlockState after = workshop$blocks.get(pos.asLong());
        if (after != null) ci.setReturnValue(after);
    }
}
