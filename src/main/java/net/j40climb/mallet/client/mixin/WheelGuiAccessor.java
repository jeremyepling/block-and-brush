package net.j40climb.mallet.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
//? if >=26.1 {
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface WheelGuiAccessor {
    @Accessor("guiRenderState")
    GuiRenderState workshop$guiRenderState();
}
//?} else {
/*@Mixin(GuiGraphicsExtractor.class)
abstract class WheelGuiAccessor {}
*///?}
