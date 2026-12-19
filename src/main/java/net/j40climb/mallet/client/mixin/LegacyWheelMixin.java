package net.j40climb.mallet.client.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
//? if fabric && <26.1 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.j40climb.mallet.client.WorkshopClicks;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
*///?}

/** Fabric 1.21.1 dispatches to just one mapping per key. Save Toolbar can win C over the wheel. */
@Mixin(KeyMapping.class)
abstract class LegacyWheelMixin {
    //? if fabric && <26.1 {
    /*@ModifyExpressionValue(method = "click", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object workshop$wheelClick(Object original, InputConstants.Key key) {
        return workshop$binding(original, key, true);
    }

    @ModifyExpressionValue(method = "set", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static Object workshop$wheelDown(Object original, InputConstants.Key key, boolean down) {
        return workshop$binding(original, key, down);
    }

    @Unique
    private static Object workshop$binding(Object original, InputConstants.Key key, boolean down) {
        var wheel = ArchitectsCamera.wheel();
        if (wheel == null || wheel.isUnbound() || !KeyBindingHelper.getBoundKeyOf(wheel).equals(key)) return original;
        var mc = Minecraft.getInstance();
        // Release the pressed wheel even if a screen opened or the held tool changed.
        if (!down) wheel.setDown(false);
        else if (WorkshopClicks.active(mc)) return wheel;
        var save = mc.options.keySaveHotbarActivator;
        return original == wheel && KeyBindingHelper.getBoundKeyOf(save).equals(key) ? save : original;
    }
    *///?}
}
