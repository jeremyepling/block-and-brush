package net.j40climb.mallet.client;

import net.minecraft.client.Minecraft;

/** The rebindable action and the keyboard shortcut both use the wheel's level-scoped history. */
public final class WorkshopUndo {
    private WorkshopUndo() {}

    public static boolean press(Minecraft mc) {
        //? if >=26.3 {
        /*if (mc.gui.overlay() != null) return false;
        *///?} else {
        if (mc.getOverlay() != null) return false;
        //?}
        if (MalletWheelInput.screen(mc) != null || MalletWheelInput.Context.capture(mc.player) == null) return false;
        MalletWheelInput.send(mc, "mallet undo");
        return true;
    }
}
