package net.j40climb.mallet.storage;

import com.mojang.serialization.Codec;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.j40climb.mallet.ToolItem;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Cumulative recovery claims travel with the server's saved player inventory. */
public final class RecoveryReceipts {
    private static final AttachmentType<Map<String, Integer>> RECEIPTS =
            AttachmentRegistry.<Map<String, Integer>>builder()
                    .persistent(Codec.unboundedMap(Codec.STRING, Codec.intRange(1, Integer.MAX_VALUE))
                            .fieldOf("claimed").codec())
                    .copyOnDeath()
                    .buildAndRegister(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "recovery_receipts"));

    private RecoveryReceipts() {}

    public static void register() {
        // Initialize RECEIPTS before Fabric loads the first player's data.
    }

    static Map<String, Integer> read(ServerPlayer player) {
        var receipts = player.getAttached(RECEIPTS);
        return receipts == null ? Map.of() : Map.copyOf(receipts);
    }

    static void write(ServerPlayer player, Map<String, Integer> redeemed) {
        if (redeemed.isEmpty()) player.removeAttached(RECEIPTS);
        else player.setAttached(RECEIPTS, Map.copyOf(redeemed));
    }
}
