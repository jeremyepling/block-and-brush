package net.j40climb.mallet;

import java.util.*;
import net.j40climb.mallet.brush.*;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Only settings and one aim point ever travel upstream. The server owns the block list. */
public final class BrushPackets {
    private BrushPackets() {}

    public record Request(String action, long id, BrushSettings settings, BlockPos target, Direction face)
            implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID,"brush"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC = StreamCodec.of(
                (b,r) -> {
                    b.writeUtf(r.action,16);
                    b.writeLong(r.id);
                    b.writeBoolean(r.settings != null);
                    if (r.settings != null) put(b,r.settings);
                    b.writeBoolean(r.target != null);
                    if (r.target != null) {
                        b.writeBlockPos(r.target);
                        b.writeEnum(r.face);
                    }
                }, b -> {
                    String action = b.readUtf(16);
                    long id = b.readLong();
                    BrushSettings settings = b.readBoolean() ? get(b) : null;
                    boolean hit = b.readBoolean();
                    return new Request(action,id,settings,hit ? b.readBlockPos() : null,
                            hit ? b.readEnum(Direction.class) : null);
                });
        @Override public Type<Request> type() { return TYPE; }
    }

    /** Positive aim IDs are transient hover replies. A zero ID updates the edit session.
     * Outline membership includes unchanged cells in sparse patterns. */
    public record Result(BrushPreview preview, long aim, List<BlockPos> outline) implements CustomPacketPayload {
        static final Type<Result> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID,"brush_preview_v2"));
        static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC = StreamCodec.of(
                (b,r) -> {
                    b.writeVarLong(r.aim);
                    b.writeVarInt(r.outline.size());
                    for (var pos : r.outline) b.writeBlockPos(pos);
                    var v = r.preview;
                    b.writeBoolean(v != null);
                    if (v == null) return;
                    b.writeLong(v.id());
                    b.writeUtf(v.label(),128);
                    put(b,v.settings());
                    // Palette compression keeps a full 4096-cell preview well under the packet limit.
                    Map<String,Integer> states = new LinkedHashMap<>();
                    for (String block : v.blocks().values()) states.computeIfAbsent(block,k -> states.size());
                    b.writeVarInt(states.size());
                    for (String block : states.keySet()) b.writeUtf(block,256);
                    b.writeVarInt(v.blocks().size());
                    v.blocks().forEach((p,state) -> {
                        b.writeBlockPos(new BlockPos(p.x(),p.y(),p.z()));
                        b.writeVarInt(states.get(state));
                    });
                    counts(b,v.costs());
                    counts(b,v.stock());
                    b.writeBoolean(v.creative());
                    b.writeUtf(v.message(),1024);
                    b.writeBoolean(v.open());
                }, b -> {
                    long aim = b.readVarLong();
                    List<BlockPos> outline = new ArrayList<>();
                    for (int i=count(b,4096); i>0; i--) outline.add(b.readBlockPos());
                    if (!b.readBoolean()) return new Result(null,aim,outline);
                    long id = b.readLong();
                    String label = b.readUtf(128);
                    var settings = get(b);
                    List<String> states = new ArrayList<>();
                    for (int i=count(b,4096); i>0; i--) states.add(b.readUtf(256));
                    Map<Point,String> blocks = new HashMap<>();
                    for (int i=count(b,4096); i>0; i--) {
                        var p = b.readBlockPos();
                        blocks.put(new Point(p.getX(),p.getY(),p.getZ()),states.get(b.readVarInt()));
                    }
                    return new Result(new BrushPreview(id,label,settings,blocks,counts(b),counts(b),
                            b.readBoolean(),b.readUtf(1024),b.readBoolean()),aim,outline);
                });
        @Override public Type<Result> type() { return TYPE; }
    }

    private static int count(RegistryFriendlyByteBuf b, int limit) {
        int n = b.readVarInt();
        if (n < 0 || n > limit) throw new IllegalArgumentException("Brush packet exceeds limit");
        return n;
    }

    private static void counts(RegistryFriendlyByteBuf b, Map<String,Integer> values) {
        b.writeVarInt(values.size());
        values.forEach((id,n) -> { b.writeUtf(id,80); b.writeVarInt(n); });
    }

    private static Map<String,Integer> counts(RegistryFriendlyByteBuf b) {
        Map<String,Integer> values = new TreeMap<>();
        for (int i=count(b,1024); i>0; i--) values.put(b.readUtf(80),b.readVarInt());
        return values;
    }

    private static void put(RegistryFriendlyByteBuf b, BrushSettings s) {
        b.writeUtf(s.mode(),16);
        b.writeUtf(s.pattern(),16);
        b.writeVarInt(s.mix().size());
        for (String id : s.mix()) b.writeUtf(id,80);
        b.writeBoolean(s.darker());
        b.writeVarInt(s.intensity());
        b.writeVarInt(s.size());
        b.writeVarInt(s.reach());
        b.writeLong(s.seed());
        b.writeVarInt(s.depth());
        b.writeVarInt(s.mask());
        b.writeBoolean(s.similar());
        b.writeUtf(s.stairs(),80);
        b.writeUtf(s.walls(),80);
        b.writeUtf(s.slabs(),80);
    }

    private static BrushSettings get(RegistryFriendlyByteBuf b) {
        String mode = b.readUtf(16), pattern = b.readUtf(16);
        List<String> mix = new ArrayList<>();
        for (int i=count(b,5); i>0; i--) mix.add(b.readUtf(80));
        return new BrushSettings(mode,pattern,mix,b.readBoolean(),b.readVarInt(),b.readVarInt(),
                b.readVarInt(),b.readLong(),b.readVarInt(),b.readVarInt(),b.readBoolean(),
                b.readUtf(80),b.readUtf(80),b.readUtf(80));
    }
}
