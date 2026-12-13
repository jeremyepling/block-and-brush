package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.brush.BrushPreview;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.j40climb.mallet.ToolTarget;

/** The level and equipped slot own the local view of a selection. Only a server reply supplies blocks. */
public final class BrushClient {
    static final String EDIT = "key.builders_workshop.edit";
    static final int DEFAULT_EDIT = InputConstants.KEY_J;

    private static ClientLevel level;
    private static MalletWheelInput.Context owner;
    private static BrushPreview locked;
    private static long finished;
    private static boolean comparing;
    private static KeyMapping editKey;
    private static boolean reminded;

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
        disarm(client);
        var context = MalletWheelInput.Context.capture(client.player);
        var screen = MalletWheelInput.screen(client);
        if (preview == null || client.level == null || !brush(context)
                || preview.open() && screen != null && !(screen instanceof MalletWheelScreen)
                        && !(screen instanceof BrushScreen)) {
            locked = null;
            level = null;
            owner = null;
            comparing = false;
            BrushTerrain.show(client.level, null);
            if (screen instanceof BrushScreen editor) editor.onClose();
            return false;
        }
        owner = context;
        level = client.level;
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
        if (locked != null && (client.level != level || !owner.equals(context))) {
            if (client.level == level && client.getConnection() != null) BrushNetwork.send("cancel", locked.id(), null);
            receive(null);
        }
        WorkshopTarget.tick(client);
        while (edit.consumeClick()) {
            if (MalletWheelInput.screen(client) == null && brush(context)) {
                disarm(client);
                if (locked == null) target(client, "sample");
                else BrushNetwork.send("edit", locked.id(), null);
            }
        }
    }

    static BrushPreview selection() { return locked; }

    static boolean ready() { return locked != null && finished == locked.id(); }

    private static void disarm(Minecraft client) {
        finished = 0;
        if (reminded && client.player != null) overlay(client,Component.empty());
        reminded = false;
    }

    static void finish(Minecraft client, BrushPreview preview) {
        if (locked != preview || !preview.message().isBlank() || preview.blocks().isEmpty()) return;
        finished = preview.id();
        if (editKey == null || client.player == null) return;
        reminded = true;
        overlay(client,Component.translatable("brush.builders_workshop.reminder", editKey.getTranslatedKeyMessage()));
    }

    private static void overlay(Minecraft client, Component hint) {
        //? if >=26.1 {
        client.player.sendOverlayMessage(hint);
        //?} else {
        /*client.player.displayClientMessage(hint, true);
        *///?}
    }

    private static boolean inWorld(Minecraft client) {
        var context = MalletWheelInput.Context.capture(client.player);
        return MalletWheelInput.screen(client) == null && brush(context);
    }

    public static boolean attack(Minecraft client) {
        if (!inWorld(client)) return false;
        target(client, "toggle");
        return true;
    }

    public static boolean use(Minecraft client) {
        if (!inWorld(client)) return false;
        if (ready() && owner.equals(MalletWheelInput.Context.capture(client.player))) {
            long id = finished;
            disarm(client);
            BrushNetwork.send("confirm", id, null);
        } else target(client, "open");
        return true;
    }

    public static boolean pick(Minecraft client) {
        if (!inWorld(client)) return false;
        target(client, "sample");
        return true;
    }

    private static void target(Minecraft client, String action) {
        long id = locked != null && owner.equals(MalletWheelInput.Context.capture(client.player)) ? locked.id() : 0;
        var hit = ToolTarget.pick(client.player);
        if (hit != null) {
            disarm(client);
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
        } else if (action.equals("open") && id != 0) BrushNetwork.send(action, id, null);
    }

    static void compare(boolean original) {
        if (original == comparing) return;
        comparing = original;
        BrushTerrain.show(level, original ? null : locked);
    }
}
