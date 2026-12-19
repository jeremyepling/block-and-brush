package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushPackets;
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
    private static final RenderedRevision revision = new RenderedRevision();
    private static final BrushRequests<MalletWheelInput.Context> requests = new BrushRequests<>();
    private static boolean comparing;
    private static KeyMapping editKey;
    private static KeyMapping compareKey;
    private static final BrushControls controls = new BrushControls();
    private static net.minecraft.world.item.ItemStack boundStack;

    private static boolean waiting() { return requests.pending(); }

    /** Until a server reply, no older render may arm Apply for a new gesture. */
    private static long beginRequest(Minecraft mc) {
        revision.clear();
        return requests.begin(MalletWheelInput.Context.capture(mc.player),mc.player.getMainHandItem());
    }

    static long editorRequest(Minecraft mc) {
        revision.clear();
        return requests.editor(MalletWheelInput.Context.capture(mc.player),mc.player.getMainHandItem());
    }

    static boolean changeMode(Minecraft mc) {
        if (!brush(MalletWheelInput.Context.capture(mc.player))) return true;
        if (waiting() || controls.pending() || requests.cancelled()) return false;
        controls.reset();
        // Mode changes use the command channel and return an unsolicited snapshot.
        revision.clear();
        requests.bind(MalletWheelInput.Context.capture(mc.player),mc.player.getMainHandItem());
        return true;
    }

    private BrushClient() {}

    /** A late reply must neither replace the current editor nor cancel its newer session. */
    private static boolean superseded(BrushPreview preview) {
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

    public static void reply(BrushPackets.Result result) {
        var client = Minecraft.getInstance();
        var context = MalletWheelInput.Context.capture(client.player);
        var preview = result.preview();
        var reply = requests.reply(result.ticket(),preview == null,context,
                context == null ? null : client.player.getMainHandItem());
        if (reply == BrushRequests.Reply.IGNORE || superseded(preview)) return;
        boolean accepted = receive(reply == BrushRequests.Reply.CANCEL ? null : preview);
        WorkshopTarget.lock(accepted ? result.outline() : List.of());
        if (!accepted && preview != null) {
            if (brush(context)) {
                BrushNetwork.send("cancel",preview.id(),null,beginRequest(client));
            } else BrushNetwork.send("cancel",preview.id(),null);
        }
    }

    static boolean receive(BrushPreview preview) {
        var client = Minecraft.getInstance();
        revision.clear();
        var context = MalletWheelInput.Context.capture(client.player);
        if (preview == null) requests.clear();
        var screen = MalletWheelInput.screen(client);
        if (preview == null || client.level == null || !brush(context)
                || preview.open() && screen != null && !(screen instanceof MalletWheelScreen)
                        && !(screen instanceof BrushScreen)) {
            boundStack = null;
            locked = null;
            controls.reset();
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
        revision.offer(preview.id());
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
        var held = context == null ? null : client.player.getMainHandItem();
        if (requests.stale(context,held) || locked != null && (client.level != level || !owner.equals(context)
                || boundStack != held && !requests.editing())) {
            // A transfer, slot change or interrupted gesture retires every outstanding ticket.
            if (locked != null && client.level == level && client.getConnection() != null)
                BrushNetwork.send("cancel", locked.id(), null);
            receive(null);
            WorkshopTarget.lock(List.of());
        }
        WorkshopTarget.tick(client);
        if (!(MalletWheelInput.screen(client) instanceof BrushScreen)) syncWorldCompare(client);
        if (ready()) revision.acknowledge(BrushClient::seen);
        if (locked != null && !waiting() && inWorld(client)) {
            var next = controls.poll();
            if (next != null) {
                BrushNetwork.send("update",locked.id(),next,beginRequest(client));
            }
        }
        while (edit.consumeClick()) {
            if (MalletWheelInput.screen(client) == null && brush(context)) {
                if (waiting() || controls.pending()) continue;
                if (locked == null) target(client, "open");
                else {
                    BrushNetwork.send("edit", locked.id(), null,beginRequest(client));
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
    // The HUD describes the locked selection throughout a scroll burst. Input still waits for a fresh reply.
    static boolean showTargetHint() {
        return !requests.cancelled() && !comparing && WorkshopTarget.aimingAtBlock();
    }
    static boolean showEditHint() {
        return editKey != null && !editKey.isUnbound()
                && (locked != null || WorkshopTarget.aimingAtBlock());
    }
    static List<String> adjustments() {
        return locked == null ? List.of() : BrushControls.options(locked.settings());
    }
    static String adjustment() { return locked == null ? "" : controls.field(locked.settings()); }

    static boolean ready() {
        return locked != null && !comparing && !waiting() && !controls.pending() && revision.ready();
    }

    static void rendered() {
        if (locked != null && !waiting() && !controls.pending() && !comparing
                && !locked.blocks().isEmpty() && locked.message().isBlank()) revision.rendered(WorkshopClicks::discardEarlyUse);
    }

    private static void seen(long id) {
        BrushNetwork.send("seen",id,null);
    }

    static boolean cancel(Minecraft client) {
        if (!inWorld(client)) return false;
        if (locked == null) {
            if (!waiting()) return false;
            requests.cancel();
            return true;
        }
        long id = locked.id();
        receive(null);
        WorkshopTarget.lock(List.of());
        BrushNetwork.send("cancel",id,null,beginRequest(client));
        return true;
    }

    public static boolean scroll(Minecraft client, double delta) {
        if (locked == null || delta == 0 || !inWorld(client)
                || !owner.equals(MalletWheelInput.Context.capture(client.player))) return false;
        syncWorldCompare(client);
        if (!comparing && (!waiting() || controls.pending())) {
            while (client.options.keyPickItem.consumeClick()) controls.cycle(locked.settings());
            controls.scroll(locked.settings(),delta);
            if (controls.pending()) revision.offer(locked.id());
        }
        return true;
    }

    private static boolean inWorld(Minecraft client) {
        var context = MalletWheelInput.Context.capture(client.player);
        return MalletWheelInput.screen(client) == null && brush(context);
    }

    private static void syncWorldCompare(Minecraft client) {
        compare(locked != null && compareKey.isDown() && inWorld(client));
    }

    public static boolean attack(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (!requests.cancelled() && !comparing && !controls.pending() && !waiting()) target(client, "toggle");
        return true;
    }

    public static boolean use(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (ready() && owner.equals(MalletWheelInput.Context.capture(client.player))
                && boundStack == client.player.getMainHandItem()) {
            long confirmed = revision.consume(BrushClient::seen);
            BrushNetwork.send("confirm",confirmed,null,beginRequest(client));
        } else if (!requests.cancelled() && !waiting() && locked == null) target(client, "toggle");
        return true;
    }

    public static boolean pick(Minecraft client) {
        if (!inWorld(client)) return false;
        syncWorldCompare(client);
        if (locked != null && !comparing) controls.cycle(locked.settings());
        return true;
    }

    public static void sample(Minecraft client) {
        if (brush(MalletWheelInput.Context.capture(client.player)) && !waiting() && !controls.pending()
                && (inWorld(client) || MalletWheelInput.screen(client) instanceof MalletWheelScreen))
            target(client,"sample");
    }

    private static void target(Minecraft client, String action) {
        long id = locked != null && owner.equals(MalletWheelInput.Context.capture(client.player)) ? locked.id() : 0;
        var hit = ToolTarget.pick(client.player);
        if (hit != null) {
            // Attack/Use run before the next movement tick. Publish the camera turn first
            // so the server can validate this click against the same ray.
            var player = client.player;
            //? if >=26.1 {
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                    player.onGround(), player.horizontalCollision));
            //?} else {
            /*player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround()));
            *///?}
            BrushNetwork.target(action, id, hit.getBlockPos(), hit.getDirection(),beginRequest(client));
        }
    }

    static void compare(boolean original) {
        if (original == comparing) return;
        comparing = original;
        BrushTerrain.show(level, original ? null : locked);
    }
}
