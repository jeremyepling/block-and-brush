package net.j40climb.mallet.client.mixin;

//? if fabric && <26.1 {
/*import static net.j40climb.mallet.client.FabricClient.toolIcon;
*///?} else if <26.1 {
/*import static net.j40climb.mallet.client.NeoForgeClient.toolIcon;
*///?}
//? if <26.1 {
/*import net.j40climb.mallet.client.LegacyToolIcons;
import net.j40climb.mallet.ToolItem;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Replace the GUI model before vanilla chooses lighting and depth. Other contexts
// never pass through GuiGraphics and keep their normal three-dimensional model.
@Mixin(GuiGraphicsExtractor.class)
abstract class LegacyToolIconMixin {
    @ModifyVariable(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At("STORE"), ordinal = 0)
    private BakedModel workshop$toolIcon(BakedModel original, LivingEntity entity, Level level, ItemStack stack,
                                         int x, int y, int seed, int depth) {
        if (!(stack.getItem() instanceof ToolItem tool)) return original;
        var id = LegacyToolIcons.MODELS.get(tool);
        return id == null ? original : toolIcon(id);
    }
}
*///?}
