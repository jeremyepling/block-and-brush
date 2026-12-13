package net.j40climb.mallet.client;

import net.j40climb.mallet.Tool;
import net.minecraft.client.Minecraft;

/** Only the equipped main-hand tool owns world clicks. Screens own their own input. */
public final class WorkshopClicks {
    private WorkshopClicks() {}

    public static boolean active(Minecraft mc) {
        return MalletWheelInput.screen(mc) == null && MalletWheelInput.Context.capture(mc.player) != null;
    }

    public static boolean attack(Minecraft mc) {
        var context = MalletWheelInput.Context.capture(mc.player);
        if (context == null || MalletWheelInput.screen(mc) != null) return false;
        // Consume even a miss or an early press while waiting for a preview.
        if (context.item().tool == Tool.BRUSH) BrushClient.attack(mc);
        else WorkshopTarget.toggleAnchor();
        return true;
    }

    public static boolean escape(Minecraft mc) {
        //? if >=26.3 {
        /*if (mc.gui.overlay() != null) return false;
        *///?} else {
        if (mc.getOverlay() != null) return false;
        //?}
        return active(mc) && (BrushClient.cancel(mc) || WorkshopTarget.cancelAnchor());
    }
}
