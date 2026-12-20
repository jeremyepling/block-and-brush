package net.j40climb.mallet;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.*;
import net.j40climb.mallet.BrushPackets.*;
import net.minecraft.server.level.ServerPlayer;

final class BrushTransport {
    static void init() {
        //? if >=26.1 {
        PayloadTypeRegistry.clientboundPlay().register(CameraGrant.TYPE,CameraGrant.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Ghost.TYPE,Ghost.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BookList.TYPE,BookList.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Adjust.TYPE,Adjust.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BookRequest.TYPE,BookRequest.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Sculpt.TYPE,Sculpt.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Seen.TYPE,Seen.CODEC);
        //?} else {
        /*PayloadTypeRegistry.playS2C().register(CameraGrant.TYPE,CameraGrant.CODEC);
        PayloadTypeRegistry.playS2C().register(Result.TYPE,Result.CODEC);
        PayloadTypeRegistry.playS2C().register(Ghost.TYPE,Ghost.CODEC);
        PayloadTypeRegistry.playS2C().register(BookList.TYPE,BookList.CODEC);
        PayloadTypeRegistry.playC2S().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.playC2S().register(Adjust.TYPE,Adjust.CODEC);
        PayloadTypeRegistry.playC2S().register(BookRequest.TYPE,BookRequest.CODEC);
        PayloadTypeRegistry.playC2S().register(Sculpt.TYPE,Sculpt.CODEC);
        PayloadTypeRegistry.playC2S().register(Seen.TYPE,Seen.CODEC);
        *///?}
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server) -> {
            if (ServerPlayNetworking.canSend(handler.player,CameraGrant.TYPE)) CameraGrant.join(handler.player);
        });
        ServerPlayNetworking.registerGlobalReceiver(Adjust.TYPE,
                (packet,context) -> BrushNetwork.receive(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(BookRequest.TYPE,
                (packet,context) -> BrushNetwork.receive(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(Sculpt.TYPE,
                (packet,context) -> BrushNetwork.receive(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(Seen.TYPE,
                (packet,context) -> BrushNetwork.receive(context.player(),packet));
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE,
                (packet,context) -> BrushNetwork.receive(context.player(),packet));
    }

    static void grant(ServerPlayer player, CameraGrant grant) { ServerPlayNetworking.send(player,grant); }

    static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(CameraGrant.TYPE,(packet,context) -> packet.receive());
        ClientPlayNetworking.registerGlobalReceiver(Ghost.TYPE,
                (packet,context) -> BrushNetwork.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(BookList.TYPE,
                (packet,context) -> BrushNetwork.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(Result.TYPE,
                (packet,context) -> BrushNetwork.receive(packet));
    }

    static void send(Scoped<?> packet) { ClientPlayNetworking.send(packet); }
    static void reply(ServerPlayer player, Scoped<?> packet) { ServerPlayNetworking.send(player,packet); }
}
