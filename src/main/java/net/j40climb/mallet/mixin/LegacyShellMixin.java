package net.j40climb.mallet.mixin;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
//? if <26.1 {
/*import net.j40climb.mallet.LegacyShellWrite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class LegacyShellMixin {
    //? if <26.1 {
    /*@Inject(method = "onRemove", at = @At("HEAD"), cancellable = true)
    private void workshop$remove(Level level, BlockPos pos, BlockState after, boolean moved, CallbackInfo callback) {
        var before = (BlockState)(Object)this;
        if (!LegacyShellWrite.matches(level, pos, before, after)) return;
        // Skip native spills and XP, retaining LevelChunk's modern entity lifecycle.
        if (before.hasBlockEntity() && before.getBlock() != after.getBlock())
            level.getChunkAt(pos).removeBlockEntity(pos);
        callback.cancel();
    }

    @Inject(method = "onPlace", at = @At("HEAD"), cancellable = true)
    private void workshop$place(Level level, BlockPos pos, BlockState before, boolean moved, CallbackInfo callback) {
        if (LegacyShellWrite.matches(level, pos, before, (BlockState)(Object)this)) callback.cancel();
    }
    *///?}
}
