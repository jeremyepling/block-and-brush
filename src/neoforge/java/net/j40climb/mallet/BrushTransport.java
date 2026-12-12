package net.j40climb.mallet;

import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class BrushTransport {
    static void init(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("1");
            registrar.playToServer(Request.TYPE,Request.CODEC,
                    (packet,ctx) -> BrushService.packet((ServerPlayer) ctx.player(),packet));
            //? if >=26.1 {
            registrar.playToClient(Result.TYPE,Result.CODEC);
            //?} else {
            /*registrar.playToClient(Result.TYPE,Result.CODEC,
                    (packet,ctx) -> BrushNetwork.receive(packet.preview()));
            *///?}
        });
    }

    static void initClient(IEventBus bus) {
        //? if >=26.1 {
        bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) ->
                event.register(Result.TYPE,(packet,ctx) ->
                        BrushNetwork.receive(packet.preview())));
        //?}
    }

    static void send(Request packet) {
        //? if >=26.1 {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(packet);
        //?} else {
        /*PacketDistributor.sendToServer(packet);
        *///?}
    }
    static void reply(ServerPlayer player, Result packet) { PacketDistributor.sendToPlayer(player,packet); }
}
