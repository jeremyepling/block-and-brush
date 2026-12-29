package net.j40climb.mallet;

import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.BrushPackets.*;
import net.j40climb.mallet.edit.ChiselSettings;
import net.minecraft.core.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;

public final class BrushNetwork {
    private BrushNetwork() {}

    // Keep the ClientLevel -> Level conversion out of the dedicated server verifier.
    private static final class Client {
        static Level level() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }

    private static <T> void send(CustomPacketPayload.Type<Scoped<T>> type, T body) {
        Level level = Client.level();
        if (level != null) BrushTransport.send(BrushPackets.in(level,type,body));
    }

    static void receive(ServerPlayer player, Scoped<?> packet) {
        if (!packet.matches(player.level())) return;
        switch (packet.body()) {
            case Request request -> {
                switch (request.action()) {
                    case "tool_mode" -> syncMode(player);
                    case "undo", "redo" -> ToolItem.history(player,request.action());
                    default -> BrushService.packet(player,request);
                }
            }
            case BookRequest request -> Sketchbook.request(player,request);
            case Adjust adjust -> MalletService.packet(player,adjust);
            case Sculpt sculpt -> ChiselService.packet(player,sculpt);
            case Seen seen -> {
                // A cancel may arrive after the player has switched tools, before the next tick.
                ToolItem.tick(player);
                if (player.getMainHandItem().getItem() instanceof ToolItem item && item.tool == Tool.CHISEL)
                    ChiselService.packet(player,seen);
                else MalletService.packet(player,seen);
            }
            default -> throw new IllegalArgumentException("Invalid Block & Brush request");
        }
    }

    /** Selection shortcuts also work before the player has aimed at a block. */
    static void syncMode(ServerPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof ToolItem item) || item.tool == Tool.CHISEL) return;
        var preset = item.tool == Tool.BRUSH ? BrushMemory.read(player.getMainHandItem()) : null;
        reply(player,new Result(null,BrushPackets.TOOL_MODE,java.util.List.of(),item.mode(player,preset)));
    }

    static void receive(Scoped<?> packet) {
        if (!packet.matches(Client.level())) return;
        switch (packet.body()) {
            case BookList list -> net.j40climb.mallet.client.SketchbookScreen.receive(list);
            case Ghost ghost -> receive(ghost);
            case Result result -> receive(result);
            default -> throw new IllegalArgumentException("Invalid Block & Brush reply");
        }
    }

    public static void book(String action, String name) {
        send(BookRequest.TYPE,new BookRequest(action,name));
    }

    static void library(ServerPlayer player, BookList list) {
        BrushTransport.reply(player,BrushPackets.in(player.level(),BookList.TYPE,list));
    }

    static void reply(ServerPlayer player, Ghost ghost) {
        BrushTransport.reply(player,BrushPackets.in(player.level(),Ghost.TYPE,ghost));
    }

    static void reply(ServerPlayer player, Result result) {
        BrushTransport.reply(player,BrushPackets.in(player.level(),Result.TYPE,result));
    }

    public static void send(String action, long id, BrushSettings settings) {
        send(action,id,settings,0);
    }

    public static void send(String action, long id, BrushSettings settings, long ticket) {
        send(Request.TYPE,new Request(action,id,settings,null,null,ticket));
    }

    public static void preset(String action, long id, BrushPreset preset, long ticket) {
        send(Request.TYPE,new Request(action,id,preset.settings(),null,null,ticket,preset.controls()));
    }

    public static void target(String action, long id, BlockPos pos, Direction face) {
        target(action,id,pos,face,0);
    }

    public static void target(String action, long id, BlockPos pos, Direction face, long ticket) {
        send(Request.TYPE,new Request(action,id,null,pos,face,ticket));
    }

    public static void mallet(long id, BlockPos pos, Direction side, java.util.List<Step> steps, long anchor, boolean alternate, boolean air) {
        send(Adjust.TYPE,new Adjust(id,pos,side,steps,anchor,alternate,air));
    }

    public static void mallet(long id, Action action) {
        send(Seen.TYPE,new Seen(id,action));
    }

    public static void chisel(long id, BlockPos pos, Direction face, ChiselSettings settings) {
        send(Sculpt.TYPE,new Sculpt(id,pos,face,settings));
    }

    private static void receive(Ghost result) {
        if (result.id() == 0) net.j40climb.mallet.client.WorkshopTarget.invalidateMallet();
        else net.j40climb.mallet.client.WorkshopTarget.receive(result.id(),result.preview());
    }

    private static void receive(Result result) {
        if (result.aim() == BrushPackets.TOOL_MODE) {
            net.j40climb.mallet.client.WorkshopTarget.modeChanged(result.hoverMode());
            return;
        }
        if (result.aim() > 0) {
            net.j40climb.mallet.client.WorkshopTarget.receive(result.aim(),result.outline(),result.hoverMode());
            return;
        }
        net.j40climb.mallet.client.BrushClient.reply(result);
    }

    static void preview(ServerPlayer player, BrushPreview preview) {
        preview(player,preview,0);
    }

    static void preview(ServerPlayer player, BrushPreview preview, long ticket) {
        reply(player,new Result(preview,0,preview == null ? java.util.List.of() : BrushService.outline(player),"",ticket));
    }

    //? if fabric {
    /*public static void initClient() { BrushTransport.initClient(); }
    *///?} else {
    public static void initClient(net.neoforged.bus.api.IEventBus bus) { BrushTransport.initClient(bus); }
    //?}
}
