package net.j40climb.mallet.client;

import net.j40climb.mallet.Tool;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.Minecraft;

/** A detached camera takes priority over the equipped main-hand tool. Screens own their own input. */
public final class WorkshopClicks {
    private WorkshopClicks() {}

    public static boolean active(Minecraft mc) {
        return MalletWheelInput.screen(mc) == null && (ArchitectsCamera.active() || ArchitectsCamera.holdingCamera(mc)
                || MalletWheelInput.Context.capture(mc.player) != null);
    }

    public static boolean attack(Minecraft mc) {
        if (MalletWheelInput.screen(mc) != null) return false;
        if (ArchitectsCamera.attack(mc)) return true;
        var context = MalletWheelInput.Context.capture(mc.player);
        if (context == null) return false;
        // Consume even a miss or an early press while waiting for a preview.
        if (context.item().tool == Tool.BRUSH) BrushClient.attack(mc);
        else WorkshopTarget.toggleAnchor();
        return true;
    }

    /** Drain presses made while the tool had no visible, confirmable revision. */
    static void discardEarlyUse() {
        var mc = Minecraft.getInstance();
        if (MalletWheelInput.screen(mc) != null || ArchitectsCamera.active()) return;
        while (mc.options.keyUse.consumeClick()) {
            // Leave the physical binding alone. The held-key mixin suppresses repeats.
        }
    }

    public static boolean use(Minecraft mc) {
        return ArchitectsCamera.use(mc) || BrushClient.use(mc) || WorkshopTarget.waitingForPreview();
    }

    public static boolean scroll(Minecraft mc, double vertical) {
        if (MalletWheelInput.screen(mc) != null) return false;
        if (!ArchitectsCamera.active()) return BrushClient.scroll(mc, vertical) || WorkshopTarget.scroll(vertical);
        if (vertical != 0) ArchitectsCamera.scroll(vertical);
        return true;
    }

    public static boolean escape(Minecraft mc) {
        //? if >=26.3 {
        /*if (mc.gui.overlay() != null) return false;
        *///?} else {
        if (mc.getOverlay() != null) return false;
        //?}
        if (MalletWheelInput.screen(mc) != null) return false;
        if (ArchitectsCamera.escape()) return true;
        return active(mc) && (BrushClient.cancel(mc) || WorkshopTarget.cancelAnchor());
    }
}
