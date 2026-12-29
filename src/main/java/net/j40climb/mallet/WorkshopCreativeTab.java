package net.j40climb.mallet;

import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class WorkshopCreativeTab {
    static final Identifier ID = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "items");
    private static final Identifier MALLET = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet");

    private WorkshopCreativeTab() {}

    static boolean visible(Item item) {
        return !(item instanceof WorkshopItem tool && tool.creativeVariant);
    }

    static CreativeModeTab build(CreativeModeTab.Builder builder, Consumer<CreativeModeTab.Output> items) {
        return builder
                .title(Component.translatable("itemGroup.block_and_brush.items"))
                .icon(() -> new ItemStack(BuiltInRegistries.ITEM.getOptional(MALLET).orElseThrow()))
                .displayItems((parameters, output) -> items.accept(output))
                .build();
    }
}
