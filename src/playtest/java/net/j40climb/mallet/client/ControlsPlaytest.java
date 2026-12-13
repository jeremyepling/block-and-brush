package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.AIM;
import static net.j40climb.mallet.client.BrushPlaytest.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/** In-game events on the original Survival wall, before any selection or history exists. */
final class ControlsPlaytest {
    private static final List<BlockPos> STROKES = List.of(AIM.west(), AIM, AIM.east(), AIM.east(2));
    private final BrushPlaytest test;

    ControlsPlaytest(BrushPlaytest test) {
        this.test = test;
    }

    void steps() {
        test.client("find the whole unselected wall within vanilla reach", mc ->
                aimed(mc, AIM) && wholeWall());
        test.frame("controls-brush-near", ControlsPlaytest::nearOutline);
        // Never poll for the outline to come back after a move. Check the very next tick.
        for (int dx : new int[]{1, 0, -1, 0}) {
            aim(AIM.east(dx));
            test.client("keep the surface while crossing column " + dx, mc -> {
                require(aimed(mc, AIM.east(dx)) && wholeWall(), "Brush outline blinked or shrank on the same face");
                return true;
            });
            if (dx == 1) test.frame("controls-brush-neighbor", ControlsPlaytest::nearOutline);
        }

        hover("single");
        test.frame("controls-brush-wheel", image -> image.getWidth() == 1280);
        release("choose Single without clicking");
        test.feedback("paintbrush · single");
        for (int i = 0; i < STROKES.size(); i++) paint(i);

        hover("undo");
        test.client("return to the center before release", mc -> {
            move(mc, mc.screen.width / 2, mc.screen.height / 2);
            return true;
        });
        release("cancel in the center");
        unchanged("center release kept four edits", 4);

        hover("undo");
        test.client("replace the brush and release before a tick can dismiss the wheel", mc -> {
            // A client-side replacement with identical components isolates stack identity.
            var original = mc.player.getMainHandItem();
            mc.player.setItemInHand(InteractionHand.MAIN_HAND, original.copy());
            require(mc.player.getMainHandItem() != original && mc.player.getInventory().getSelectedSlot() == 0
                    && button(mc, "undo").isHovered(), "Lost the pending Undo before the swap");
            return releaseC(mc);
        });
        unchanged("stale release kept all painted cells and their costs", 4);
        hover("undo");
        unchanged("hover alone did not trigger Undo", 4);
        release("undo once on the replacement brush");
        test.feedback("undo · OK");
        restored("fresh brush wheel release", 3);
        shortcut("U with brush", GLFW.GLFW_KEY_U, 0, 2);

        test.select(8);
        test.client("press both shortcuts empty-handed", mc -> {
            require(mc.player.getMainHandItem().isEmpty(), "Expected an empty hand");
            for (int key : new int[]{GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_Z}) {
                int mods = key == GLFW.GLFW_KEY_Z ? GLFW.GLFW_MOD_CONTROL : 0;
                key(mc, key, mods, GLFW.GLFW_PRESS);
                key(mc, key, mods, GLFW.GLFW_RELEASE);
            }
            return true;
        });
        unchanged("empty hand cannot undo", 2);
        test.server("equip a Mallet in slot eight", p -> {
            var mallet = BuiltInRegistries.ITEM.getOptional(Identifier.parse("builders_workshop:mallet")).orElseThrow();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(mallet));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        test.client("receive the Mallet", mc -> !mc.player.getMainHandItem().isEmpty());
        shortcut("Ctrl-Z with Mallet", GLFW.GLFW_KEY_Z, GLFW.GLFW_MOD_CONTROL, 1);

        hover("undo");
        test.frame("controls-mallet-wheel", image -> image.getWidth() == 1280);
        test.client("click Undo then hover Redo before releasing C", mc -> {
            var click = new MouseButtonEvent(mc.mouseHandler.getScaledXPos(mc.getWindow()),
                    mc.mouseHandler.getScaledYPos(mc.getWindow()), new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            require(mc.screen.mouseClicked(click, false), "Ignored explicit Undo click");
            mc.screen.mouseReleased(click);
            pointAt(mc, "redo");
            return true;
        });
        test.server("click acted before release", p -> ledger(p, 0));
        test.feedback("undo · OK");
        release("consume release after an explicit click");
        unchanged("release after click did not redo", 0);
        test.client("request Undo with empty history", mc -> {
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · Nothing to undo");
        test.select(0);
        test.server("return the temporary Mallet and restore the original hotbar", p -> {
            p.getInventory().setItem(8, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        aim(AIM);
        hover("paint");
        release("return to Paint");
        test.feedback("paintbrush · paint");
        test.client("Workshop controls complete", mc -> aimed(mc, AIM) && wholeWall());
    }

    private void paint(int index) {
        var target = STROKES.get(index);
        aim(target);
        test.client("use the brush on " + target, mc -> {
            if (!aimed(mc, target) || !(mc.hitResult instanceof BlockHitResult hit)
                    || !hit.getBlockPos().equals(target)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.client("only the aimed block is in the preview", mc -> {
            if (!(mc.screen instanceof BrushScreen editor)) return false;
            var blocks = editor.preview().blocks();
            var point = new Point(target.getX(), target.getY(), target.getZ());
            require(blocks.size() == 1 && "minecraft:red_wool".equals(blocks.get(point)), "Wrong stroke " + blocks);
            return true;
        });
        test.click("apply stroke " + index, 120, -15);
        test.server("paid for stroke " + index, p -> ledger(p, index + 1));
        test.client("receive stroke " + index, mc -> mc.screen == null && mc.level.getBlockState(target).is(Blocks.RED_WOOL));
    }

    private void shortcut(String name, int key, int mods, int remaining) {
        test.client("press " + name, mc -> key(mc, key, mods, GLFW.GLFW_PRESS));
        test.server(name + " undid one edit", p -> ledger(p, remaining));
        test.feedback("undo · OK");
        test.client("repeat " + name, mc -> key(mc, key, mods, GLFW.GLFW_REPEAT));
        test.client("release " + name, mc -> key(mc, key, mods, GLFW.GLFW_RELEASE));
        unchanged(name + " did not repeat", remaining);
    }

    private static boolean key(Minecraft mc, int key, int mods, int action) {
        require(mc.screen == null, "Unexpected screen for shortcut " + mc.screen);
        try {
            var method = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
            method.setAccessible(true);
            method.invoke(mc.keyboardHandler, mc.getWindow().handle(), action, new KeyEvent(key, 0, mods));
            return true;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot drive Minecraft keyboard", e);
        }
    }

    private void restored(String name, int remaining) {
        test.server(name + " restored the last block", p -> ledger(p, remaining));
        unchanged(name + " undid exactly one edit", remaining);
    }

    private void unchanged(String name, int remaining) {
        int[] ticks = {0};
        test.server(name, p -> {
            require(ledger(p, remaining), name + " failed. Expected " + remaining + " painted cells");
            return ++ticks[0] >= 4;
        });
    }

    private static boolean ledger(ServerPlayer p, int count) {
        for (var pos : BrushPlaytest.positions()) {
            boolean red = STROKES.subList(0, count).contains(pos);
            if (!p.level().getBlockState(pos).is(red ? Blocks.RED_WOOL : Blocks.WHITE_WOOL)) return false;
        }
        return !p.isCreative() && p.getInventory().countItem(Blocks.RED_WOOL.asItem()) == 20 - count
                && p.getInventory().countItem(Blocks.WHITE_WOOL.asItem()) == count;
    }

    private void hover(String action) {
        test.client("hold C for " + action, mc -> key(mc, GLFW.GLFW_KEY_C, 0, GLFW.GLFW_PRESS));
        test.client("point at " + action, mc -> {
            if (!(mc.screen instanceof MalletWheelScreen)) return false;
            pointAt(mc, action);
            return true;
        });
        test.client("render hovered " + action, mc -> button(mc, action).isHovered());
    }

    private static Button button(Minecraft mc, String action) {
        var label = Component.translatable("wheel.builders_workshop." + action).getString();
        return mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }

    private static void pointAt(Minecraft mc, String action) {
        var button = button(mc, action);
        move(mc, button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2);
    }

    static void move(Minecraft mc, double x, double y) {
        try {
            var method = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            method.setAccessible(true);
            var window = mc.getWindow();
            method.invoke(mc.mouseHandler, window.handle(), x * window.getScreenWidth() / mc.screen.width,
                    y * window.getScreenHeight() / mc.screen.height);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot drive Minecraft pointer", e);
        }
    }

    private void release(String name) {
        test.client(name, ControlsPlaytest::releaseC);
    }

    private static boolean releaseC(Minecraft mc) {
        KeyMapping.set(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_C), false);
        require(mc.screen instanceof MalletWheelScreen
                && mc.screen.keyReleased(new KeyEvent(GLFW.GLFW_KEY_C, 0, 0)) && mc.screen == null,
                "Wheel ignored release");
        return true;
    }

    private void aim(BlockPos target) {
        test.client("aim at " + target, mc -> {
            // Aim slightly inside the neighboring column so both edges fit at 70 degrees FOV.
            double dx = target.getX() - AIM.getX();
            mc.player.setYRot((float) -Math.toDegrees(Math.atan2(.85 * dx, 3.5)));
            return true;
        });
    }

    private static boolean aimed(Minecraft mc, BlockPos target) {
        return mc.screen == null && mc.player.pick(4.5, 1, false) instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
    }

    private static boolean wholeWall() {
        var lines = WorkshopTarget.lines();
        return BrushTerrain.current() == null && lines.size() == 12
                && lines.stream().filter(l -> Math.abs(l.x1() - 5) < .01 && Math.abs(l.x2() - 10) < .01).count() == 4
                && lines.stream().filter(l -> Math.abs(l.y1() - 101) < .01 && Math.abs(l.y2() - 105) < .01).count() == 4;
    }

    private static boolean nearOutline(NativeImage image) {
        // At 3.5 blocks a one-block cursor stays within 130 pixels of center at either tested yaw.
        if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
        int left = 0, right = 0;
        for (int x = 0; x < image.getWidth(); x++) for (int y = 140; y < 460; y++) {
            if (ReachPlaytest.purple(image.getPixel(x, y))) {
                if (x < 510) left++;
                if (x > 770) right++;
            }
        }
        return left > 40 && right > 40;
    }
}
