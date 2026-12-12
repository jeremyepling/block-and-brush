package net.j40climb.mallet;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.*;
import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.server.level.ServerPlayer;

final class BrushTransport {
    static void init() {
        //? if >=26.1 {
        PayloadTypeRegistry.clientboundPlay().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,Request.CODEC);
        //?} else {
        /*PayloadTypeRegistry.playS2C().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.playC2S().register(Request.TYPE,Request.CODEC);
        *///?}
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE,
                (packet,context) -> BrushService.packet(context.player(),packet));
    }

    static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(Result.TYPE,
                (packet,context) -> BrushNetwork.receive(packet.preview()));
    }

    static void send(Request packet) { ClientPlayNetworking.send(packet); }
    static void reply(ServerPlayer player, Result packet) { ServerPlayNetworking.send(player,packet); }
}
