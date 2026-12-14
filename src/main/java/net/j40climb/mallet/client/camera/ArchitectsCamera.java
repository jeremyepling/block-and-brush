// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.camera;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.CameraItems;
import net.j40climb.mallet.ChiselService;
import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.j40climb.mallet.client.camera.CameraBook.View;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Only the view moves. The local player remains the server's camera and chunk source. */
public final class ArchitectsCamera {
    private record Owner(ClientLevel level, LocalPlayer player, CameraAccess access, int slot, ItemStack stack) {
        static Owner capture(Minecraft mc) {
            var p = mc.player;
            if (!holdingCamera(mc) || mc.level == null || mc.gameMode == null || !p.isAlive()
                    || p.isPassenger() || p.isSleeping() || p.isUsingItem() || mc.getCameraEntity() != p
                    || !(p.isCreative() || mc.gameMode.getPlayerMode() == GameType.SURVIVAL)) return null;
            var access = CameraAccess.current();
            if (access == null) return null;
            //? if >=26.1 {
            int slot = p.getInventory().getSelectedSlot();
            //?} else {
            /*int slot = p.getInventory().selected;
            *///?}
            return new Owner(mc.level, p, access, slot, p.getMainHandItem());
        }
    }

    private static Owner owner;
    private static CameraBook book;
    private static KeyMapping wheel;
    private static Pose pin, pose;
    private static int selected;
    private static boolean flying, gray, inWheel;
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

    public static boolean pinned() { return pin != null; }
    public static Pose previewPose() { return pose == null ? pin : pose; }
    public static Pose currentPose() { return pose; }
    public static boolean flying() { return flying; }
    public static boolean grayscale() { return gray; }
    public static boolean grayscaleVisible() { return gray && Optics.supported(); }
    public static int selected() { return selected; }
    public static double speed() { return speed; }
    public static long revision() { return revision; }
    public static KeyMapping wheel() { return wheel; }
    public static boolean ready() { return book != null; }

    public static void tick(Minecraft mc, KeyMapping binding, boolean wheelOpen, boolean otherScreen) {
        inWheel = wheelOpen;
        wheel = binding;
        var next = Owner.capture(mc);
        if (!java.util.Objects.equals(owner, next)) {
            leave();
            owner = next;
            book = null;
            gray = false;
            if (owner == null) return;
            try {
                book = CameraBook.open(mc.gameDirectory.toPath().resolve("config/builders_workshop/cameras"),
                        owner.access.worldId(), mc.player.getUUID(), mc.level.dimension().identifier().toString());
            } catch (IOException | RuntimeException e) {
                problem("camera_read_error", e);
            }
        }
        if (book == null) return;
        if (otherScreen || !safe() || pose != null && !Flight.available(pose.position())) {
            if (pose != null || pin != null || selected != 0) leave();
        }
        if (gray && !CameraItems.hasGrayscale(mc.player)) gray = false;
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
        if (!holdingCamera(mc)) return false;
        if (active()) return true;
        if (book == null || !safe()) {
            message("camera_denied");
            return true;
        }
        var player = mc.player;
        var hit = ChiselService.pick(player);
        Vec3 point = hit.getLocation();
        if (hit.getType() == HitResult.Type.BLOCK) {
            // Keep the lens on the visible side of the face, away from its collision shape.
            var face = hit.getDirection();
            point = point.add(face.getStepX() * .35, face.getStepY() * .35, face.getStepZ() * .35);
        }
        boolean tripod = hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP;
        if (tripod) point = Flight.raiseTripod(point);
        if (!Flight.available(point)) {
            message("camera_unavailable");
            return true;
        }
        selected = 0;
        pin = new Pose(point.x, point.y, point.z, player.getYRot(), tripod ? 0 : player.getXRot(),
                mc.options.fov().get());
        revision++;
        return true;
    }

    /** The existing Workshop repeat guard ensures that Use needs a new press. */
    public static boolean use(Minecraft mc) {
        if (!holdingCamera(mc)) return false;
        if (active()) return true;
        if (book == null || !safe()) message("camera_denied");
        else if (pin == null) message("camera_pin_first");
        else if (!Flight.available(pin.position())) message("camera_unavailable");
        else if (book.firstFree() == 0) message("camera_full");
        else {
            pose = pin;
            pin = null;
            fly();
        }
        return true;
    }

    private static void fly() {
        flying = true;
        speed = .75;
        frame = 0;
        revision++;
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
        if (!active() || inWheel || amount == 0) return;
        //? if >=26.1 {
        boolean control = Minecraft.getInstance().hasControlDown();
        //?} else {
        /*boolean control = net.minecraft.client.gui.screens.Screen.hasControlDown();
        *///?}
        if (flying && !control) speed = Math.clamp(speed * (amount > 0 ? 1.25 : .8), .1, 3);
        else pose = Flight.zoom(pose, amount);
    }

    public static void input(Minecraft mc) {
        boolean use = mc.options.keyUse.consumeClick();
        discardClicks(mc);
        if (!safe()) {
            leave();
            return;
        }
        if (use && flying && Flight.available(pose.position())) {
            int id = selected != 0 ? selected : book.firstFree();
            if (id == 0) {
                message("camera_full");
                return;
            }
            try {
                book.save(new View(id, pose, grounded(pose), gray && CameraItems.hasGrayscale(mc.player)));
                selected = id;
                flying = false;
                revision++;
                message("camera_saved", id);
            } catch (IOException e) {
                problem("camera_write_error", e);
            }
        }
    }

    private static void discardClicks(Minecraft mc) {
        for (var key : mc.options.keyMappings) {
            if (key != wheel && key != mc.options.keyScreenshot) while (key.consumeClick()) {}
        }
    }

    public static boolean escape() {
        if (pin == null && pose == null && selected == 0) return false;
        leave();
        return true;
    }

    public static void leave() {
        if (pose != null) discardClicks(Minecraft.getInstance());
        pose = pin = null;
        selected = 0;
        flying = false;
        revision++;
    }

    public static boolean grounded(Pose at) {
        return Double.isFinite(CameraMarkers.groundY(at.position()));
    }

    public static List<View> markers() {
        if (book == null || active() || !holdingCamera(Minecraft.getInstance())) return List.of();
        if (pin == null) return book.views();
        var markers = new ArrayList<>(book.views());
        markers.add(new View(0, pin, grounded(pin), gray));
        return markers;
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
        for (var view : book.views()) result.add(new Choice("view", view.id()));
        result.add(new Choice(gray ? "clear" : "grayscale", 0));
        if (selected != 0 && !flying) {
            if (active()) result.add(new Choice("move", selected));
            result.add(new Choice("delete", selected));
        }
        return result;
    }

    public static void cycle(boolean first) {
        if (!safe() || book == null || book.views().isEmpty()) return;
        var next = book.views().getFirst();
        if (!first) {
            for (var view : book.views()) {
                if (view.id() > selected) {
                    next = view;
                    break;
                }
            }
        }
        open(next);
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
        gray = view.grayscale() && CameraItems.hasGrayscale(owner.player);
    }

    public static void choose(Choice choice) {
        if (!safe() || book == null || !choices().contains(choice)) return;
        try {
            switch (choice.action()) {
                case "view" -> open(book.find(choice.id()));
                case "move" -> fly();
                case "delete" -> {
                    book.delete(selected);
                    message("camera_deleted", selected);
                    leave();
                }
                case "clear", "grayscale" -> {
                    boolean next = choice.action().equals("grayscale");
                    if (next && !CameraItems.hasGrayscale(owner.player)) {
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
        var text = Component.translatable("mallet.builders_workshop." + key, args);
        //? if >=26.1 {
        Minecraft.getInstance().player.sendOverlayMessage(text);
        //?} else {
        /*Minecraft.getInstance().player.displayClientMessage(text, true);
        *///?}
    }
}
