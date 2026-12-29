package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.MalletWheelInput.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
//? if >=26.1 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
//?}
import net.minecraft.world.entity.player.Player;

/** Dispatch the same in-game controls on GLFW and SDL clients without sending desktop input. */
public final class PlaytestInput {
    private PlaytestInput() {}

    // Wands polls SDL/GLFW while holding its tools. KeyMapping.click only queues a Minecraft click.
    private static int heldKey = -1;
    private static boolean sampled;

    static void holdForWands(int key) {
        BrushPlaytest.require(heldKey == -1, "Previous Wands key was not released");
        heldKey = key;
        sampled = false;
    }

    public static boolean heldForWands(int key) {
        if (heldKey == -1 || key != heldKey) return false;
        sampled = true;
        return true;
    }

    static void releaseForWands(int key) {
        BrushPlaytest.require(heldKey == key && sampled, "Wands did not poll scripted key " + key);
        heldKey = -1;
    }

    static InputConstants.Key binding(int key) {
        //? if >=26.3 {
        /*return InputConstants.Type.KEYBOARD.getOrCreate(key);
        *///?} else {
        return InputConstants.Type.KEYSYM.getOrCreate(key);
        //?}
    }

    static int slot(Player player) {
        //? if >=26.1 {
        return player.getInventory().getSelectedSlot();
        //?} else {
        /*return player.getInventory().selected;
        *///?}
    }

    static void select(Player player, int slot) {
        //? if >=26.1 {
        player.getInventory().setSelectedSlot(slot);
        //?} else {
        /*player.getInventory().selected = slot;
        *///?}
    }

    static long handle(Minecraft mc) {
        //? if >=26.1 {
        return mc.getWindow().handle();
        //?} else {
        /*return mc.getWindow().getWindow();
        *///?}
    }

    //? if >=26.1 {
    private static KeyEvent event(int key, int mods, int action) {
        //? if >=26.3 {
        /*// SDL uses logical keycodes for shortcuts and focus navigation.
        int code = switch (key) {
            case InputConstants.KEY_Z -> InputConstants.KEYCODE_Z;
            case InputConstants.KEY_TAB -> InputConstants.KEYCODE_TAB;
            default -> 0;
        };
        *///?} else {
        int code = 0;
        //?}
        //? if >=26.4 {
        /*return new KeyEvent(key, code, mods, action == InputConstants.REPEAT);
        *///?} else {
        return new KeyEvent(key, code, mods);
        //?}
    }
    //?}

    static boolean press(Screen screen, int key) {
        //? if >=26.1 {
        return screen.keyPressed(event(key, 0, InputConstants.PRESS));
        //?} else {
        /*return screen.keyPressed(key, 0, 0);
        *///?}
    }

    static boolean release(Screen screen, int key) {
        //? if >=26.1 {
        return screen.keyReleased(event(key, 0, InputConstants.RELEASE));
        //?} else {
        /*return screen.keyReleased(key, 0, 0);
        *///?}
    }

    static boolean click(Screen screen, double x, double y) {
        return click(screen, x, y, InputConstants.MOUSE_BUTTON_LEFT);
    }

    static boolean click(Screen screen, double x, double y, int button) {
        //? if >=26.1 {
        var click = new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
        if (!screen.mouseClicked(click, false)) return false;
        screen.mouseReleased(click);
        //?} else {
        /*if (!screen.mouseClicked(x, y, button)) return false;
        screen.mouseReleased(x, y, button);
        *///?}
        return true;
    }

    static boolean clickHovered(Minecraft mc) {
        return click(screen(mc), pointerX(mc), pointerY(mc));
    }

    static boolean pointerAt(Minecraft mc, int x, int y) {
        return Math.abs(pointerX(mc) - x) < 0.5 && Math.abs(pointerY(mc) - y) < 0.5;
    }

    private static double pointerX(Minecraft mc) {
        var window = mc.getWindow();
        //? if >=26.1 {
        return mc.mouseHandler.getScaledXPos(window);
        //?} else {
        /*return mc.mouseHandler.xpos() * screen(mc).width / window.getScreenWidth();
        *///?}
    }

    private static double pointerY(Minecraft mc) {
        var window = mc.getWindow();
        //? if >=26.1 {
        return mc.mouseHandler.getScaledYPos(window);
        //?} else {
        /*return mc.mouseHandler.ypos() * screen(mc).height / window.getScreenHeight();
        *///?}
    }

    static void key(Minecraft mc, int key, int mods, int action) {
        //? if >=26.3 {
        /*mc.keyboardHandler.keyPress(handle(mc), action, event(key, mods, action));
        *///?} else {
        try {
            //? if >=26.1 {
            var method = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
            method.setAccessible(true);
            method.invoke(mc.keyboardHandler, handle(mc), action, event(key, mods, action));
            //?} else {
            /*var method = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, int.class,
                    int.class, int.class);
            method.setAccessible(true);
            method.invoke(mc.keyboardHandler, handle(mc), key, 0, action, mods);
            *///?}
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot drive Minecraft keyboard", e);
        }
        //?}
    }

    static void move(Minecraft mc, double x, double y) {
        var window = mc.getWindow();
        x = x * window.getScreenWidth() / screen(mc).width;
        y = y * window.getScreenHeight() / screen(mc).height;
        //? if >=26.3 {
        /*mc.mouseHandler.onMove(handle(mc), x, y, 0, 0);
        *///?} else {
        try {
            var method = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(mc.mouseHandler, handle(mc), x, y);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot drive Minecraft pointer", e);
        }
        //?}
    }

    static boolean unmodified(Minecraft mc) {
        //? if >=26.1 {
        return !mc.hasShiftDown() && !mc.hasControlDown() && !mc.hasAltDown();
        //?} else {
        /*return !Screen.hasShiftDown() && !Screen.hasControlDown() && !Screen.hasAltDown();
        *///?}
    }
}
