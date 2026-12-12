package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.ToolItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;

final class MalletWheelInput {
    static final String KEY_NAME = "key.builders_workshop.wheel";
    static final int DEFAULT_KEY = InputConstants.KEY_C;
    static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("builders_workshop", "actions");
    static final String LEGACY_CATEGORY = "key.category.builders_workshop.actions";

    private final KeyMapping binding;
    private final ControlGesture gesture = new ControlGesture();
    private Context context;
    private boolean wasDown;
    private boolean waitForRelease;

    MalletWheelInput(KeyMapping binding) {
        this.binding = binding;
    }

    void tick(Minecraft client) {
        boolean down = binding.isDown();
        int clicks = 0;
        while (binding.consumeClick()) clicks++;
        Context next = Context.capture(client.player);
        if (screen(client) != null || next == null) {
            gesture.reset();
            context = null;
            wasDown = false;
            waitForRelease = down;
            return;
        }
        if (!next.equals(context)) {
            context = next;
            gesture.reset();
            waitForRelease |= down && wasDown;
            if (wasDown) clicks = 0;
            wasDown = false;
        }
        if (waitForRelease) {
            waitForRelease = down;
            return;
        }

        long now = System.nanoTime() / 1_000_000L;
        if (wasDown && !down) dispatch(client, gesture.release(now));
        if (!down) {
            // A press and release can both happen between ticks.
            for (int click = 0; click < clicks; click++) {
                dispatch(client, gesture.press(now));
                dispatch(client, gesture.release(now));
            }
        } else if (!wasDown) {
            dispatch(client, gesture.press(now));
        }
        dispatch(client, gesture.advance(now));
        wasDown = down;
    }

    private void dispatch(Minecraft client, ControlGesture.Action action) {
        switch (action) {
            case NONE -> { }
            case CYCLE -> send(client, "mallet mode next");
            case SINGLE -> send(client, "mallet mode single");
            case MENU -> setScreen(client, new MalletWheelScreen(binding, context));
        }
    }

    static void send(Minecraft client, String command) {
        var connection = client.getConnection();
        if (connection != null) connection.sendCommand(command);
    }

    private static Screen screen(Minecraft client) {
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

    record Context(LocalPlayer player, int slot, ToolItem item) {
        static Context capture(LocalPlayer player) {
            if (player == null || !player.isAlive() || player.isSpectator()) return null;
            if (!(player.getMainHandItem().getItem() instanceof ToolItem item)
                    || (item.tool != Tool.MALLET && item.tool != Tool.BRUSH)) return null;
            //? if >=26.1 {
            return new Context(player, player.getInventory().getSelectedSlot(), item);
            //?} else {
            /*return new Context(player, player.getInventory().selected, item);
            *///?}
        }
    }
}
