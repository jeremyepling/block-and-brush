package net.j40climb.mallet.client;

import java.util.function.Predicate;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** A detached camera takes priority over the equipped main-hand tool. Screens own their own input. */
public final class WorkshopClicks {
    private WorkshopClicks() {}

    /** Handle the initial keyboard press once, without swallowing any other key mappings. */
    public static void shapePress(Minecraft mc, Predicate<KeyMapping> matches) {
        //? if >=26.3 {
        /*if (mc.gui.overlay() != null) return;
        *///?} else {
        if (mc.getOverlay() != null) return;
        //?}
        var editor = WorkshopTarget.comparisonEditor();
        var binding = WorkshopTarget.comparisonKey();
        if (editor == null || binding == null || binding.isUnbound() || !matches.test(binding)) return;
        //? if neoforge {
        if (!binding.getKeyModifier().isActive(binding.getKeyConflictContext())) return;
        //?}
        editor.cycle(mc);
    }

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

    private static boolean pairing(Minecraft mc) {
        return mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && net.j40climb.mallet.storage.Networks.pairing(mc.player, hit);
    }

    /** Drain presses made while the tool had no visible, confirmable revision. */
    static void discardEarlyUse() {
        var mc = Minecraft.getInstance();
        if (MalletWheelInput.screen(mc) != null || ArchitectsCamera.active() || pairing(mc)) return;
        while (mc.options.keyUse.consumeClick()) {
            // Leave the physical binding alone. The held-key mixin suppresses repeats.
        }
    }

    public static boolean use(Minecraft mc) {
        if (ArchitectsCamera.use(mc)) return true;
        if (pairing(mc)) return false;
        return BrushClient.use(mc) || WorkshopTarget.waitingForPreview();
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
