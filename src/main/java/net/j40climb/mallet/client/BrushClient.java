package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.brush.BrushPreview;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.j40climb.mallet.ToolTarget;

/** The level and equipped slot own the local view of a selection. Only a server reply supplies blocks. */
public final class BrushClient {
    static final String EDIT = "key.builders_workshop.edit";
    static final int DEFAULT_EDIT = InputConstants.KEY_J;
    static final String COMPARE = "key.builders_workshop.compare";
    static final int DEFAULT_COMPARE = InputConstants.KEY_V;

    private static ClientLevel level;
    private static MalletWheelInput.Context owner;
    private static BrushPreview locked;
    private static long finished;
    private static boolean comparing;
    private static KeyMapping editKey;
    private static KeyMapping compareKey;
    private static final BrushControls controls = new BrushControls();
    private static boolean waiting;
    private static boolean choosing;
    private static MalletWheelInput.Context cancelled;
    private static MalletWheelInput.Context requested;
    private static net.minecraft.world.item.ItemStack requestStack, boundStack;
    private static int editorUpdates;

    /** Until a server reply, no older render may arm Apply for a new gesture. */
    static void beginRequest(Minecraft mc) {
        finished = 0;
        waiting = true;
        requested = MalletWheelInput.Context.capture(mc.player);
        requestStack = mc.player.getMainHandItem();
    }

    static void editorRequest(Minecraft mc) {
        editorUpdates++;
        beginRequest(mc);
    }

    static boolean changeMode(Minecraft mc) {
        if (!brush(MalletWheelInput.Context.capture(mc.player))) return true;
        if (waiting || controls.pending() || cancelled != null) return false;
        controls.reset();
        beginRequest(mc);
        return true;
    }

    private BrushClient() {}

    /** A late reply must neither replace the current editor nor cancel its newer session. */
    public static boolean superseded(BrushPreview preview) {
        return preview != null && locked != null && level == Minecraft.getInstance().level
                && preview.id() < locked.id();
    }

    public static void swatch(BrushPreview trial) {
        var mc = Minecraft.getInstance();
        if (trial == null || comparing || locked == null || level != mc.level || locked.id() != trial.id()
                || !owner.equals(MalletWheelInput.Context.capture(mc.player))) return;
        if (MalletWheelInput.screen(mc) instanceof BrushScreen editor && editor.accepts(trial))
            BrushTerrain.show(level, trial);
    }

    static void restoreSwatch() {
        if (!comparing && locked != null && level == Minecraft.getInstance().level) BrushTerrain.show(level, locked);
    }

    public static boolean receive(BrushPreview preview) {
        var client = Minecraft.getInstance();
        finished = 0;
        var context = MalletWheelInput.Context.capture(client.player);
        boolean stale = requested != null && (!requested.equals(context)
                || requestStack != client.player.getMainHandItem() && editorUpdates == 0);
        if (editorUpdates > 0) editorUpdates--;
        waiting = editorUpdates > 0 && preview != null;
        if (!waiting) {
            requested = null;
            requestStack = null;
            editorUpdates = 0;
        }
        if (preview == null || !java.util.Objects.equals(cancelled,context)) cancelled = null;
        if (cancelled != null) return false;
        var screen = MalletWheelInput.screen(client);
        if (stale || preview == null || client.level == null || !brush(context)
                || preview.open() && screen != null && !(screen instanceof MalletWheelScreen)
                        && !(screen instanceof BrushScreen)) {
            boundStack = null;
            locked = null;
            controls.reset();
            choosing = false;
            level = null;
            owner = null;
            comparing = false;
            BrushTerrain.show(client.level, null);
            if (screen instanceof BrushScreen editor) editor.onClose();
            return false;
        }
        boundStack = client.player.getMainHandItem();
        owner = context;
        level = client.level;
        controls.received(preview.settings());
        locked = preview;
        if (!comparing) BrushTerrain.show(level, locked);
        if (screen instanceof BrushScreen editor) editor.refresh(preview);
        else if (preview.open() && (screen == null || screen instanceof MalletWheelScreen)) {
            MalletWheelInput.setScreen(client, new BrushScreen(preview));
        }
        return true;
    }

    private static boolean brush(MalletWheelInput.Context context) {
        return context != null && context.item().tool == Tool.BRUSH;
    }

    static void tick(Minecraft client, KeyMapping edit) {
        editKey = edit;
        var context = MalletWheelInput.Context.capture(client.player);
        if (requested != null && requested.level() != client.level) receive(null);
        if (cancelled != null && !cancelled.equals(context)) cancelled = null;
        if (locked != null && (client.level != level || !owner.equals(context)
                || boundStack != client.player.getMainHandItem() && editorUpdates == 0)) {
            // Keep the outstanding owner until the old reply drains. It must never bind to a new slot.
            if (client.level == level && client.getConnection() != null) BrushNetwork.send("cancel", locked.id(), null);
            if (waiting && client.level == level) {
                locked = null;
                boundStack = null;
                controls.reset();
                comparing = false;
                BrushTerrain.show(level,null);
                WorkshopTarget.lock(List.of());
            } else {
                receive(null);
                WorkshopTarget.lock(List.of());
            }
        }
        WorkshopTarget.tick(client);
        if (!(MalletWheelInput.screen(client) instanceof BrushScreen)) syncWorldCompare(client);
        if (locked != null && inWorld(client)) {
            var next = controls.poll();
            if (next != null) {
                beginRequest(client);
                BrushNetwork.send("update",locked.id(),next);
            }
        }
        while (edit.consumeClick()) {
            if (MalletWheelInput.screen(client) == null && brush(context)) {
                if (waiting || controls.pending()) continue;
                if (locked == null) target(client, "open");
                else {
                    beginRequest(client);
                    BrushNetwork.send("edit", locked.id(), null);
                }
            }
        }
    }

    static BrushPreview selection() { return locked; }

    static KeyMapping editKey() { return editKey; }
    static void bindCompare(KeyMapping binding) { compareKey = binding; }
    static KeyMapping compareKey() { return compareKey; }

    public static Component compareHint() {
        return compareKey == null || compareKey.isUnbound() ? Component.empty()
                : Component.translatable("brush.builders_workshop.compare", HudShortcut.label(compareKey));
    }

    static boolean comparing() { return comparing; }
    static boolean choosing() { return choosing; }
    // The HUD describes the locked selection throughout a scroll burst. Input still waits for a fresh reply.
    static boolean showTargetHint() {
        return cancelled == null && !comparing && WorkshopTarget.aimingAtBlock();
    }
    static boolean showEditHint() {
        return editKey != null && !editKey.isUnbound()
                && (locked != null || WorkshopTarget.aimingAtBlock());
    }
    static List<String> adjustments() {
        return locked == null || choosing ? List.of() : BrushControls.options(locked.settings());
    }
    static String adjustment() { return locked == null || choosing ? "" : controls.field(locked.settings()); }

    static boolean ready() {
        return locked != null && !comparing && !waiting && !controls.pending() && finished == locked.id();
    }

    static void outline(boolean empty) {
        choosing = locked != null && empty;
    }

    static void rendered() {
        if (locked != null && !choosing && !waiting && !controls.pending() && !comparing
                && !locked.blocks().isEmpty() && locked.message().isBlank()) finished = locked.id();
    }

    static boolean cancel(Minecraft client) {
        if (!inWorld(client)) return false;
        if (locked == null) {
            if (requested == null) return false;
            cancelled = requested;
            return true;
        }
        long id = locked.id();
        receive(null);
        WorkshopTarget.lock(List.of());
        cancelled = MalletWheelInput.Context.capture(client.player);
        BrushNetwork.send("cancel",id,null);
        return true;
    }

    public static boolean scroll(Minecraft client, double delta) {
        if (waiting && locked == null && inWorld(client)) return true;
        if (locked == null || choosing || delta == 0 || !inWorld(client)
                || !owner.equals(MalletWheelInput.Context.capture(client.player))) return false;
        syncWorldCompare(client);
        if (!comparing && (!waiting || controls.pending())) {
            while (client.options.keyPickItem.consumeClick()) controls.cycle(locked.settings());
            controls.scroll(locked.settings(),delta);
            if (controls.pending()) finished = 0;
        }
        return true;
    }

    private static boolean inWorld(Minecraft client) {
        var context = MalletWheelInput.Context.capture(client.player);
        return MalletWheelInput.screen(client) == null && brush(context);
    }

    private static void syncWorldCompare(Minecraft client) {
        compare(locked != null && !choosing && compareKey.isDown() && inWorld(client));
    }

    public static boolean attack(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (cancelled == null && !comparing && !controls.pending() && !waiting) target(client, "toggle");
        return true;
    }

    public static boolean use(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (ready() && owner.equals(MalletWheelInput.Context.capture(client.player))
                && boundStack == client.player.getMainHandItem()) {
            long id = finished;
            beginRequest(client);
            BrushNetwork.send("confirm", id, null);
        } else if (cancelled == null && !waiting && (locked == null || choosing)) target(client, "toggle");
        return true;
    }

    public static boolean pick(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (locked != null && !choosing && !comparing) controls.cycle(locked.settings());
        return true;
    }

    public static void sample(Minecraft client) {
        if (brush(MalletWheelInput.Context.capture(client.player)) && !waiting && !controls.pending()
                && (inWorld(client) || MalletWheelInput.screen(client) instanceof MalletWheelScreen))
            target(client,"sample");
    }

    private static void target(Minecraft client, String action) {
        long id = locked != null && owner.equals(MalletWheelInput.Context.capture(client.player)) ? locked.id() : 0;
        var hit = ToolTarget.pick(client.player);
        if (hit != null) {
            beginRequest(client);
            // Attack/Use run before the next movement tick. Publish the camera turn first
            // so the server can validate this click against the same ray.
            var player = client.player;
            //? if >=26.1 {
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                    player.onGround(), player.horizontalCollision));
            //?} else {
            /*player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
            *///?}
            BrushNetwork.target(action, id, hit.getBlockPos(), hit.getDirection());
        }
    }

    static void compare(boolean original) {
        if (original == comparing) return;
        comparing = original;
        BrushTerrain.show(level, original ? null : locked);
    }
}
