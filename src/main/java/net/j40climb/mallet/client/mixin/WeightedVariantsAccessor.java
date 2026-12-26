package net.j40climb.mallet.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
//? if >=26.1 {
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.util.random.WeightedList;

@Mixin(WeightedVariants.class)
public interface WeightedVariantsAccessor {
    @Accessor("list") WeightedList<BlockStateModel> workshop$variants();
}
//?} else {
/*import java.util.List;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.util.random.WeightedEntry;

@Mixin(WeightedBakedModel.class)
public interface WeightedVariantsAccessor {
    @Accessor("list") List<WeightedEntry.Wrapper<BakedModel>> workshop$variants();
}
*///?}
