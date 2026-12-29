package net.j40climb.mallet;

import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;

/** Camera controls are local. Neither raising it nor changing optics edits a stack. */
public final class CameraItems {
    private static final Identifier GRAYSCALE = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "camera_grayscale_lens");

    private CameraItems() {}

    static void register(BiConsumer<String, Function<Item.Properties, Item>> registrar) {
        registrar.accept("architects_camera", p -> new Camera(p, false));
        registrar.accept("creative_architects_camera", p -> new Camera(p, true));
        registrar.accept("camera_clear_lens", p -> new Item(p.stacksTo(16)));
        registrar.accept(GRAYSCALE.getPath(), p -> new Item(p.stacksTo(16)));
    }

    public static boolean isCamera(ItemStack stack) {
        return stack.getItem() instanceof Camera;
    }

    public static boolean hasGrayscale(Player player, ItemStack camera) {
        if (player.isCreative() || camera.getItem() instanceof Camera item && item.creativeVariant) return true;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (GRAYSCALE.equals(BuiltInRegistries.ITEM.getKey(inventory.getItem(slot).getItem()))) return true;
        }
        return false;
    }

    private static final class Camera extends WorkshopItem {
        Camera(Properties properties, boolean creativeVariant) { super(properties, creativeVariant); }

        // Starting camera flight must never mine a block, including in Creative.
        @Override
        //? if >=26.1 {
        public boolean canDestroyBlock(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                       net.minecraft.world.entity.LivingEntity entity) {
        //?} else {
        /*public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        *///?}
            return false;
        }
    }
}
