// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.camera;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.CameraItems;
import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.j40climb.mallet.client.camera.CameraBook.View;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** Only the view moves. The local player remains the server's camera and chunk source. */
public final class ArchitectsCamera {
    private record Owner(ClientLevel level, LocalPlayer player, CameraAccess access, int slot, ItemStack stack) {
        boolean hasGrayscale() {
            return CameraItems.hasGrayscale(player, stack);
        }

        static Owner capture(Minecraft mc) {
            var p = mc.player;
            if (p == null || mc.level == null || mc.gameMode == null || !p.isAlive()
                    || p.isPassenger() || p.isSleeping() || p.isUsingItem() || mc.getCameraEntity() != p
                    || !(p.isCreative() || mc.gameMode.getPlayerMode() == GameType.SURVIVAL)) return null;
            var access = CameraAccess.current();
            if (access == null) return null;
            //? if >=26.1 {
            int slot = p.getInventory().getSelectedSlot();
            //?} else {
            /*int slot = p.getInventory().selected;
            *///?}
            if (holdingCamera(mc)) return new Owner(mc.level, p, access, slot, p.getMainHandItem());
            var inventory = p.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (CameraItems.isCamera(stack)) return new Owner(mc.level, p, access, i, stack);
            }
            return null;
        }
    }

    private static Owner owner;
    private static CameraBook book;
    private static KeyMapping wheel, cycleKey;
    private static Pose pose;
    private static int selected;
    private static boolean flying, gray, inWheel, cycleHeld;
    private static long frame, revision;
    private static double speed;
    private static float health;
    private static int hurtTime;

    private ArchitectsCamera() {}

    public static boolean holdingCamera(Minecraft mc) {
        return mc.player != null && CameraItems.isCamera(mc.player.getMainHandItem());
    }

    public static boolean active() {
        var mc = Minecraft.getInstance();
        return pose != null && owner != null && owner.player == mc.player && owner.level == mc.level;
    }

    public static ItemStack cameraStack() { return owner == null ? ItemStack.EMPTY : owner.stack; }
    public static void setCycleKey(KeyMapping key) { cycleKey = key; }
    public static KeyMapping cycleKey() { return cycleKey; }
    public static Pose currentPose() { return pose; }
    public static boolean flying() { return flying; }
    public static boolean grayscale() { return gray; }
    public static boolean grayscaleVisible() { return gray && Optics.supported(); }
    public static int selected() { return selected; }
    public static double speed() { return speed; }
    public static long revision() { return revision; }
    public static KeyMapping wheel() { return wheel; }
    public static boolean ready() { return book != null; }
    public static boolean hasViews() { return book != null && !book.views().isEmpty(); }
    public static boolean hasFreeSlot() { return book != null && book.firstFree() != 0; }
    public static boolean canSwitchLens() {
        return gray || owner != null && owner.hasGrayscale() && Optics.supported();
    }

    public static void tick(Minecraft mc, KeyMapping binding, boolean wheelOpen, boolean otherScreen) {
        inWheel = wheelOpen;
        wheel = binding;
        boolean cyclePressed = false;
        if (cycleKey != null) {
            while (cycleKey.consumeClick()) cyclePressed = !cycleHeld;
            cycleHeld = cycleKey.isDown();
        }
        var next = Owner.capture(mc);
        if (!java.util.Objects.equals(owner, next)) {
            leave();
            owner = next;
            book = null;
            gray = false;
            if (owner == null) return;
            try {
                book = CameraBook.open(mc.gameDirectory.toPath().resolve("config/block_and_brush/cameras"),
                        owner.access.worldId(), mc.player.getUUID(), mc.level.dimension().identifier().toString());
            } catch (IOException | RuntimeException e) {
                problem("camera_read_error", e);
            }
        }
        if (book == null) return;
        if (otherScreen || !safe() || pose != null && !Flight.available(pose.position())) {
            if (pose != null || selected != 0) leave();
        } else if (cyclePressed && !inWheel) cycle(false);
        if (gray && !owner.hasGrayscale()) gray = false;
        health = health(mc.player);
        hurtTime = mc.player.hurtTime;
    }

    private static float health(LocalPlayer player) {
        return player.getHealth() + player.getAbsorptionAmount();
    }

    private static boolean safe() {
        return owner != null && owner.equals(Owner.capture(Minecraft.getInstance()))
                && health(owner.player) >= health && owner.player.hurtTime <= hurtTime;
    }

    public static boolean attack(Minecraft mc) {
        if (!active() && !holdingCamera(mc)) return false;
        if (flying) return true;
        if (book == null || !safe()) {
            message("camera_denied");
            return true;
        }
        if (pose == null) {
            if (book.firstFree() == 0) {
                message("camera_full");
                return true;
            }
            var eye = mc.player.getEyePosition();
            if (!Flight.available(eye)) {
                message("camera_unavailable");
                return true;
            }
            selected = 0;
            pose = new Pose(eye.x, eye.y, eye.z, mc.player.getYRot(), mc.player.getXRot());
        }
        flying = true;
        speed = .75;
        frame = 0;
        revision++;
        return true;
    }

    /** Only a fresh Use press captured during detached flight can save a camera. */
    public static boolean use(Minecraft mc) {
        return active() || holdingCamera(mc);
    }

    public static void advanceFlight() {
        if (!active() || !flying || inWheel) return;
        long now = System.nanoTime();
        double dt = frame == 0 ? 0 : Math.min(.05, (now - frame) * 1e-9);
        frame = now;
        if (dt > 0 && safe()) pose = Flight.advance(pose, speed, dt);
    }

    public static void rotate(double dx, double dy) {
        if (active() && flying && !inWheel) pose = Flight.rotate(pose, dx, dy);
    }

    public static void scroll(double amount) {
        if (!active() || !flying || inWheel || amount == 0) return;
        speed = Math.clamp(speed * (amount > 0 ? 1.25 : .8), .1, 3);
    }

    public static void input(Minecraft mc) {
        boolean attack = mc.options.keyAttack.consumeClick();
        boolean use = mc.options.keyUse.consumeClick();
        discardClicks(mc);
        if (!safe()) {
            leave();
            return;
        }
        if (attack && !flying) {
            attack(mc);
        } else if (use && flying && Flight.available(pose.position())) {
            int id = selected != 0 ? selected : book.firstFree();
            if (id == 0) {
                message("camera_full");
                return;
            }
            try {
                book.save(new View(id, pose, grounded(pose), gray && owner.hasGrayscale()));
                leave();
                message("camera_saved", id);
            } catch (IOException e) {
                problem("camera_write_error", e);
            }
        }
    }

    private static void discardClicks(Minecraft mc) {
        for (var key : mc.options.keyMappings) {
            if (key != wheel && key != cycleKey && key != mc.options.keyScreenshot) while (key.consumeClick()) {}
        }
    }

    public static boolean escape() {
        if (pose == null && (selected == 0 || !holdingCamera(Minecraft.getInstance()))) return false;
        leave();
        return true;
    }

    public static void leave() {
        if (pose != null) {
            var mc = Minecraft.getInstance();
            discardClicks(mc);
            // Vanilla also polls held buttons for mining and repeated use after the camera exits.
            mc.options.keyUse.setDown(false);
            mc.options.keyAttack.setDown(false);
            // The wheel binding can belong to a different tool as soon as the view closes.
            if (wheel != null) {
                while (wheel.consumeClick()) {}
                wheel.setDown(false);
            }
            if (cycleKey != null) while (cycleKey.consumeClick()) {}
        }
        pose = null;
        selected = 0;
        flying = false;
        revision++;
    }

    public static boolean grounded(Pose at) {
        return Double.isFinite(CameraMarkers.groundY(at.position()));
    }

    public static List<View> markers() {
        if (book == null || active() || !holdingCamera(Minecraft.getInstance())) return List.of();
        return book.views();
    }

    public record Choice(String action, int id) {
        public String icon() {
            return switch (action) {
                case "view" -> "textures/item/architects_camera.png";
                case "clear", "grayscale" -> "textures/item/lens_" + action + ".png";
                default -> "textures/gui/wheel/" + action + ".png";
            };
        }
    }

    public static List<Choice> choices() {
        var result = new ArrayList<Choice>();
        if (book == null) return result;
        if (!flying) for (var view : book.views()) result.add(new Choice("view", view.id()));
        result.add(new Choice(gray ? "clear" : "grayscale", 0));
        if (selected != 0 && !flying) {
            result.add(new Choice("delete", selected));
        }
        return result;
    }

    public static void cycle(boolean first) {
        if (flying || !safe() || book == null) return;
        var next = book.nextAfter(first ? 0 : selected);
        if (next != null) open(next);
        else if (selected != 0) leave();
    }

    private static void open(View view) {
        leave();
        selected = view.id();
        if (!Flight.available(view.pose().position())) {
            // Keep Delete reachable even when construction has filled the lens position.
            message("camera_unavailable");
            return;
        }
        pose = view.pose();
        gray = view.grayscale() && owner.hasGrayscale();
    }

    public static void choose(Choice choice) {
        if (!safe() || book == null || !choices().contains(choice)) return;
        try {
            switch (choice.action()) {
                case "view" -> open(book.find(choice.id()));
                case "delete" -> {
                    book.delete(selected);
                    message("camera_deleted", selected);
                    leave();
                }
                case "clear", "grayscale" -> {
                    boolean next = choice.action().equals("grayscale");
                    if (next && !owner.hasGrayscale()) {
                        message("camera_need_lens");
                        return;
                    }
                    if (next && !Optics.supported()) {
                        message("camera_shader");
                        return;
                    }
                    if (active() && !flying) {
                        var saved = book.find(selected);
                        book.save(new View(selected, saved.pose(), saved.grounded(), next));
                    }
                    gray = next;
                    revision++;
                }
            }
        } catch (IOException e) {
            problem("camera_write_error", e);
        }
    }

    private static void problem(String key, Exception e) {
        com.mojang.logging.LogUtils.getLogger().warn("Architect's Camera storage failure", e);
        message(key);
    }

    private static void message(String key, Object... args) {
        var text = Component.translatable("mallet.block_and_brush." + key, args);
        //? if >=26.1 {
        Minecraft.getInstance().player.sendOverlayMessage(text);
        //?} else {
        /*Minecraft.getInstance().player.displayClientMessage(text, true);
        *///?}
    }
}
