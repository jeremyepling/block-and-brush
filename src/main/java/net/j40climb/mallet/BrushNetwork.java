package net.j40climb.mallet;

import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;

public final class BrushNetwork {
    private BrushNetwork() {}
    public static void send(String action, long id, BrushSettings settings) {
        BrushTransport.send(new Request(action,id,settings,null,null));
    }

    public static void target(String action, long id, BlockPos pos, Direction face) {
        BrushTransport.send(new Request(action,id,null,pos,face));
    }

    public static void mallet(long id, BlockPos pos, Direction side, java.util.List<Step> steps) {
        BrushTransport.send(new Adjust(id,pos,side,steps));
    }

    public static void seen(long id) {
        BrushTransport.send(new Seen(id));
    }

    static void receive(Ghost result) {
        if (result.id() == 0) net.j40climb.mallet.client.WorkshopTarget.invalidateMallet();
        else net.j40climb.mallet.client.WorkshopTarget.receive(result.id(),result.preview());
    }

    static void receive(Result result) {
        if (result.aim() != 0) {
            net.j40climb.mallet.client.WorkshopTarget.receive(result.aim(),result.outline());
            return;
        }
        var preview = result.preview();
        boolean accepted = net.j40climb.mallet.client.BrushClient.receive(preview);
        net.j40climb.mallet.client.WorkshopTarget.lock(accepted ? result.outline() : java.util.List.of());
        if (preview != null) send(accepted ? "seen" : "cancel",preview.id(),null);
    }

    static void reply(ServerPlayer player, BrushPreview preview) {
        BrushTransport.reply(player,new Result(preview,0,BrushService.outline(player)));
    }

    //? if fabric {
    /*public static void initClient() { BrushTransport.initClient(); }
    *///?} else {
    public static void initClient(net.neoforged.bus.api.IEventBus bus) { BrushTransport.initClient(bus); }
    //?}
}
