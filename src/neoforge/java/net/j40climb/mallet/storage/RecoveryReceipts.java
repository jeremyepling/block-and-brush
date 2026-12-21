package net.j40climb.mallet.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.function.Supplier;
import net.j40climb.mallet.ToolItem;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Cumulative recovery claims travel with the server's saved player inventory. */
public final class RecoveryReceipts {
    private static final MapCodec<Map<String, Integer>> CODEC =
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE)).fieldOf("claimed");
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ToolItem.MOD_ID);
    private static final Supplier<AttachmentType<Map<String, Integer>>> RECEIPTS =
            ATTACHMENTS.register("recovery_receipts", () -> AttachmentType.builder(() -> Map.<String, Integer>of())
                    //? if >=26.1 {
                    .serialize(CODEC)
                    //?} else {
                    /*.serialize(CODEC.codec())
                    *///?}
                    .copyOnDeath()
                    .build());

    private RecoveryReceipts() {}

    public static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
    }

    static Map<String, Integer> read(ServerPlayer player) {
        var receipts = player.getExistingDataOrNull(RECEIPTS);
        return receipts == null ? Map.of() : Map.copyOf(receipts);
    }

    static void write(ServerPlayer player, Map<String, Integer> redeemed) {
        if (redeemed.isEmpty()) player.removeData(RECEIPTS);
        else player.setData(RECEIPTS, Map.copyOf(redeemed));
    }
}
