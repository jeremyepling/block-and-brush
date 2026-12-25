package net.j40climb.mallet.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if >=26.1 {
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.util.random.WeightedList;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WeightedVariants.class)
public interface WeightedVariantsAccessor {
    @Accessor("list") WeightedList<BlockStateModel> workshop$variants();
}
//?} else {
/*@Mixin(net.minecraft.client.resources.model.WeightedBakedModel.class)
public interface WeightedVariantsAccessor {}
*///?}
