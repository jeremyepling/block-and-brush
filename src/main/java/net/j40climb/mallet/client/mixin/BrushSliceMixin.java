package net.j40climb.mallet.client.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.j40climb.mallet.client.BrushTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium meshes a reusable worker slice instead of a vanilla render region. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class BrushSliceMixin {
    @Unique private Long2ObjectMap<BlockState> workshop$blocks;

    @Inject(method = "copyData", at = @At("RETURN"), require = 0)
    private void workshop$snapshot(CallbackInfo ci) {
        workshop$blocks = BrushTerrain.current();
    }

    @Inject(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void workshop$state(int x, int y, int z, CallbackInfoReturnable<BlockState> ci) {
        if (workshop$blocks == null) return;
        BlockState after = workshop$blocks.get(BlockPos.asLong(x, y, z));
        if (after != null) ci.setReturnValue(after);
    }
}
