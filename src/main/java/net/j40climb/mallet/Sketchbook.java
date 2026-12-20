package net.j40climb.mallet;

import java.io.IOException;
import java.util.*;
import net.j40climb.mallet.edit.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import static net.j40climb.mallet.edit.Plan.*;

/** Captures belong to a player in this level. A pending cut additionally requires the original held stack. */
final class Sketchbook {
    private Sketchbook() {}
    private static final Map<ServerPlayer,Clip> CLIPS = new WeakHashMap<>();
    record Clip(Blueprint pattern, PreviewBinding<ItemStack> cut, Map<Piece,Set<Point>> roofs) {
        boolean cutting() { return cut != null; }
        Blueprint copy() { return cutting() ? pattern.independent(roofs) : pattern; }
    }

    static void clear(ServerPlayer player) { CLIPS.remove(player); }
    static void tick(ServerPlayer player) {
        var clip = CLIPS.get(player);
        if (clip != null && clip.cutting() && !clip.cut().stillHeld(player)) clear(player);
    }
    static void cancelCut(ServerPlayer player) {
        var clip = CLIPS.get(player);
        if (clip != null && clip.cutting()) clear(player);
    }

    static Clip current(ServerPlayer player) {
        tick(player);
        var clip = CLIPS.get(player);
        if (clip == null) throw new IllegalStateException("Copy, cut or load a blueprint first");
        return clip;
    }

    static void take(ServerPlayer player, Blueprint pattern, boolean cut, Map<Piece,Set<Point>> roofs) {
        CLIPS.put(player,cut ? new Clip(pattern,PreviewBinding.capture(player,1),Map.copyOf(roofs))
                : new Clip(pattern.independent(roofs),null,Map.of()));
        ToolItem.setMode(player,"paste");
        ToolItem.feedback(player,(cut ? "Cut pending" : "Copied") + " · " + pattern.cells().size() + " blocks");
    }

    static void request(ServerPlayer player, BrushPackets.BookRequest request) {
        if (!(player.getMainHandItem().getItem() instanceof ToolItem item)
                || item.tool != Tool.SKETCHBOOK || !BuildService.canBuild(player)) return;
        var directory = player.level().getServer().getWorldPath(LevelResource.ROOT)
                .resolve("data").resolve(ToolItem.MOD_ID).resolve("blueprints").resolve(player.getUUID().toString());
        var library = new BlueprintLibrary(directory);
        String name = request.name().strip();
        String message = "";
        List<String> names = List.of();
        boolean close = false;
        try {
            names = library.names();
            switch (request.action()) {
                case "list" -> {}
                case "save" -> {
                    library.save(name,current(player).copy());
                    names = library.names();
                    message = "Saved " + name;
                }
                case "load" -> {
                    var pattern = library.load(name);
                    CLIPS.put(player,new Clip(pattern,null,Map.of()));
                    ToolItem.setMode(player,"paste");
                    message = "Loaded " + name;
                    close = true;
                }
                default -> { return; }
            }
        } catch (IOException e) {
            message = "Could not read or save this blueprint";
        } catch (IllegalArgumentException | IllegalStateException e) {
            message = PreviewService.reason(e);
        }
        if (!message.isEmpty()) ToolItem.feedback(player,message);
        var clip = CLIPS.get(player);
        int blocks = clip == null ? 0 : clip.pattern().cells().size();
        BrushNetwork.library(player,new BrushPackets.BookList(names,message,blocks,close));
    }
}
