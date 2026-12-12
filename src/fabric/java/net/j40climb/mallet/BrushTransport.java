package net.j40climb.mallet;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.*;
import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.server.level.ServerPlayer;

final class BrushTransport {
    static void init() {
        //? if >=26.1 {
        PayloadTypeRegistry.clientboundPlay().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Ghost.TYPE,Ghost.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Adjust.TYPE,Adjust.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Seen.TYPE,Seen.CODEC);
        //?} else {
        /*PayloadTypeRegistry.playS2C().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.playS2C().register(Ghost.TYPE,Ghost.CODEC);
        PayloadTypeRegistry.playC2S().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.playC2S().register(Adjust.TYPE,Adjust.CODEC);
        PayloadTypeRegistry.playC2S().register(Seen.TYPE,Seen.CODEC);
        *///?}
        ServerPlayNetworking.registerGlobalReceiver(Adjust.TYPE,
                (packet,context) -> MalletService.packet(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(Seen.TYPE,
                (packet,context) -> MalletService.accept(context.player(),packet.id()));
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE,
                (packet,context) -> BrushService.packet(context.player(),packet));
    }

    static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(Ghost.TYPE,
                (packet,context) -> BrushNetwork.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(Result.TYPE,
                (packet,context) -> BrushNetwork.receive(packet));
    }

    static void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) { ClientPlayNetworking.send(packet); }
    static void reply(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) { ServerPlayNetworking.send(player,packet); }
}
