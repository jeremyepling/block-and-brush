package net.j40climb.mallet;

import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class BrushTransport {
    static void init(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("4");
            registrar.playToServer(Adjust.TYPE,Adjust.CODEC,
                    (packet,ctx) -> MalletService.packet((ServerPlayer) ctx.player(),packet));
            registrar.playToServer(Seen.TYPE,Seen.CODEC,
                    (packet,ctx) -> MalletService.accept((ServerPlayer) ctx.player(),packet.id()));
            registrar.playToServer(Request.TYPE,Request.CODEC,
                    (packet,ctx) -> BrushService.packet((ServerPlayer) ctx.player(),packet));
            //? if >=26.1 {
            registrar.playToClient(Result.TYPE,Result.CODEC);
            registrar.playToClient(Ghost.TYPE,Ghost.CODEC);
            //?} else {
            /*registrar.playToClient(Ghost.TYPE,Ghost.CODEC,
                    (packet,ctx) -> BrushNetwork.receive(packet));
            registrar.playToClient(Result.TYPE,Result.CODEC,
                    (packet,ctx) -> BrushNetwork.receive(packet));
            *///?}
        });
    }

    static void initClient(IEventBus bus) {
        //? if >=26.1 {
        bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) -> {
            event.register(Result.TYPE,(packet,ctx) -> BrushNetwork.receive(packet));
            event.register(Ghost.TYPE,(packet,ctx) -> BrushNetwork.receive(packet));
        });
        //?}
    }

    static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) {
        //? if >=26.1 {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(packet);
        //?} else {
        /*PacketDistributor.sendToServer(packet);
        *///?}
    }
    static void reply(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) { PacketDistributor.sendToPlayer(player,packet); }
}
