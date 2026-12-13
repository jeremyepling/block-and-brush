package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.internal.toolkit.input.TapHoldGesture;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class MalletWheelInput {
    static final String KEY_NAME = "key.builders_workshop.wheel";
    static final String UNDO = "key.builders_workshop.undo";
    static final int DEFAULT_KEY = InputConstants.KEY_C;
    static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("builders_workshop", "actions");
    static final String LEGACY_CATEGORY = "key.category.builders_workshop.actions";

    private final KeyMapping binding, undo;
    private boolean undoHeld;
    private final TapHoldGesture gesture = new TapHoldGesture();
    private Context context;
    private ItemStack pressedStack;
    private boolean waitForRelease;

    MalletWheelInput(KeyMapping binding, KeyMapping undo) {
        this.undo = undo;
        this.binding = binding;
    }

    void tick(Minecraft client) {
        boolean undoPressed = false;
        while (undo.consumeClick()) undoPressed = true;
        if (undoPressed && !undoHeld) WorkshopUndo.press(client);
        undoHeld = undo.isDown();

        boolean down = binding.isDown();
        int clicks = 0;
        while (binding.consumeClick()) clicks++;
        Context next = Context.capture(client.player);
        if (screen(client) != null || next == null) {
            gesture.reset();
            context = null;
            pressedStack = null;
            waitForRelease = down;
            return;
        }
        // Only the gesture needs stack identity. Saving a preset can legitimately
        // replace the client's stack while the server keeps the same editor session.
        var stack = client.player.getMainHandItem();
        if (!next.equals(context) || stack != pressedStack) {
            pressedStack = stack;
            context = next;
            waitForRelease |= down && gesture.isDown();
            if (gesture.isDown()) clicks = 0;
            gesture.reset();
        }
        if (waitForRelease) {
            waitForRelease = down;
            return;
        }

        gesture.update(down, clicks, System.nanoTime() / 1_000_000L, action -> dispatch(client, action));
    }

    private void dispatch(Minecraft client, TapHoldGesture.Action action) {
        switch (action) {
            case TAP -> send(client, "mallet mode next");
            case DOUBLE_TAP -> send(client, "mallet mode " + context.item().tool.shortcut());
            case HOLD -> setScreen(client, new MalletWheelScreen(binding, context));
        }
    }

    static void send(Minecraft client, String command) {
        var connection = client.getConnection();
        if (connection == null) return;
        if (command.startsWith("mallet mode ") && !BrushClient.changeMode(client)) return;
        // History belongs to the level where the player requested it. Modes travel with the player.
        switch (command) {
            case "mallet undo" -> BrushNetwork.send("undo", 0, null);
            case "mallet redo" -> BrushNetwork.send("redo", 0, null);
            default -> connection.sendCommand(command);
        }
    }

    static Screen screen(Minecraft client) {
        //? if <26.3 {
        return client.screen;
        //?} else {
        /*return client.gui.screen();
        *///?}
    }

    static void setScreen(Minecraft client, Screen screen) {
        //? if <26.3 {
        client.setScreen(screen);
        //?} else {
        /*client.gui.setScreen(screen);
        *///?}
    }

    record Context(LocalPlayer player, net.minecraft.world.level.Level level, int slot, ToolItem item) {
        static Context capture(LocalPlayer player) {
            if (player == null || !player.isAlive() || player.isSpectator()) return null;
            if (!(player.getMainHandItem().getItem() instanceof ToolItem item)
                    || (item.tool != Tool.MALLET && item.tool != Tool.BRUSH)) return null;
            //? if >=26.1 {
            return new Context(player, player.level(), player.getInventory().getSelectedSlot(), item);
            //?} else {
            /*return new Context(player, player.level(), player.getInventory().selected, item);
            *///?}
        }
    }
}
