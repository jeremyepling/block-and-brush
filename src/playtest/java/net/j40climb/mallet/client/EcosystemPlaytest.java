package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.AIM;
import static net.j40climb.mallet.client.BrushPlaytest.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** Drive the same key mappings for every item without linking Workshop against a companion. */
final class EcosystemPlaytest {
    private static final List<String> HOTBAR = List.of("builders_workshop:paintbrush", "wands:palette",
            "wands:diamond_wand", "hammer:tempest_hammer", "builders_workshop:mallet");
    private static final InputConstants.Key C = InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_C);
    private static final InputConstants.Key J = InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_J);
    private final BrushPlaytest test;

    EcosystemPlaytest(BrushPlaytest test) {
        this.test = test;
    }

    void steps() {
        test.server("verify five loaded mods and stock the Survival hotbar", player -> {
            for (String id : List.of("builders_workshop", "hammer", "frenchies", "florafauna", "wands")) {
                LogUtils.getLogger().info("Ecosystem loaded {} {}", id, PlaytestLoader.version(id));
            }
            require(player.getInventory().getSelectedSlot() == 0, "Expected a fresh hotbar");
            for (int i = 1; i < HOTBAR.size(); i++) {
                var item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(HOTBAR.get(i))).orElseThrow();
                player.getInventory().setItem(i, new ItemStack(item));
            }
            player.inventoryMenu.broadcastChanges();
            return true;
        });
        test.chooseSolidPaint();
        test.openPreview();
        test.minimize();
        pressJ("Paintbrush");
        test.client("J reopened Workshop's locked preview", BrushPlaytest::preview);
        rejectStaleEdit();

        test.openPreview();
        test.minimize();
        select(1);
        quiet("clear the Workshop preview without opening Wands");
        pressJ("Palette");
        test.client("J opened only the Wands Palette", mc -> {
            if (mc.screen == null) return false;
            require(mc.screen.getClass().getName().equals("net.nicguzzo.wands.client.screens.PaletteScreen")
                    && BrushTerrain.current() == null, "Unexpected editor " + mc.screen);
            return true;
        });
        test.frame("ecosystem-palette", image -> image.getWidth() == 1280);
        test.client("close the Palette", mc -> {
            mc.screen.onClose();
            return true;
        });
        test.server("return to the player inventory", p -> p.containerMenu == p.inventoryMenu);
        select(2);
        holdC("Diamond Wand");
        quiet("no Hammer or Workshop wheel on the wand");
        test.client("release C with the wand", mc -> {
            KeyMapping.set(C, false);
            return true;
        });

        select(3);
        pressJ("Hammer");
        quiet("no editor on the Hammer");
        wheel("hammer", "gui.hammer.hammer_menu.shape.walkable_tunnel", null);
        select(4);
        pressJ("Mallet");
        quiet("no editor on the Mallet");
        ReachPlaytest.toggleAdjustment(test, true);
        ReachPlaytest.toggleAdjustment(test, false);
        wheel("mallet", "wheel.builders_workshop.roof", "mallet · roof");
        select(0);
        test.client("tap X with the Paintbrush", mc -> {
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_X));
            return true;
        });
        test.client("X leaves the Paintbrush out of adjustment mode", mc -> {
            require(mc.screen == null && !WorkshopTarget.adjusting(), "X activated another tool on the Paintbrush");
            return true;
        });
        wheel("paintbrush", "wheel.builders_workshop.paint", "paintbrush · paint");
        test.openPreview();
        test.applyAndUndo();
        test.server("ecosystem complete", player -> {
            require(walkable(player.getInventory().getItem(3)), "Workshop inputs changed Hammer's mining shape");
            return true;
        });
    }

    private void rejectStaleEdit() {
        test.server("simulate an external replacement in the locked wall", p ->
                p.level().setBlockAndUpdate(AIM, Blocks.BLUE_WOOL.defaultBlockState()));
        test.client("receive the external replacement", mc -> mc.level.getBlockState(AIM).is(Blocks.BLUE_WOOL));
        test.click("attempt Apply on the old preview", 120, -15);
        test.client("receive stale selection rejection and discard the preview", mc -> mc.screen == null
                && BrushTerrain.current() == null && chat(mc, "Surface changed. Select it again"));
        test.server("preserve the replacement, 19 white blocks and all 20 red wool", p -> {
            for (var pos : BrushPlaytest.positions()) {
                require(p.level().getBlockState(pos).is(pos.equals(AIM) ? Blocks.BLUE_WOOL : Blocks.WHITE_WOOL),
                        "Stale Apply replaced " + pos);
            }
            var inv = p.getInventory();
            require(!p.isCreative() && inv.countItem(Blocks.RED_WOOL.asItem()) == 20
                    && inv.countItem(Blocks.WHITE_WOOL.asItem()) == 0 && inv.countItem(Blocks.BLUE_WOOL.asItem()) == 0,
                    "Stale Apply spent or refunded wool");
            return p.level().setBlockAndUpdate(AIM, Blocks.WHITE_WOOL.defaultBlockState());
        });
    }

    private void select(int slot) {
        String id = HOTBAR.get(slot);
        test.client("switch to " + id, mc -> {
            require(mc.screen == null, "Unexpected screen " + mc.screen);
            mc.player.getInventory().setSelectedSlot(slot);
            return true;
        });
        test.server("confirm held " + id, p -> p.getInventory().getSelectedSlot() == slot
                && BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString().equals(id));
    }

    private void quiet(String name) {
        // Cover the hold threshold, a subsequent release and delayed network replies.
        long[] start = {0};
        test.client(name, mc -> {
            require(mc.screen == null && BrushTerrain.current() == null, "Leaked preview or screen " + mc.screen);
            if (start[0] == 0) start[0] = System.nanoTime();
            return System.nanoTime() - start[0] >= 500_000_000L;
        });
    }

    private void pressJ(String item) {
        test.client("tap J with " + item, mc -> {
            require(mc.screen == null, "Unexpected screen before J " + mc.screen);
            KeyMapping.click(J);
            return true;
        });
    }

    private void holdC(String item) {
        test.client("hold C with " + item, mc -> {
            require(mc.screen == null, "Unexpected screen before C " + mc.screen);
            KeyMapping.set(C, true);
            KeyMapping.click(C);
            return true;
        });
    }

    private void wheel(String item, String key, String confirmation) {
        holdC(item);
        test.client("click " + key + " while holding C", mc -> {
            if (mc.screen == null) return false;
            require(item.equals("hammer") ? mc.screen.getClass().getName().equals(
                    "net.j40climb.hammer.common.item.abilities.menu.HammerMenuScreen")
                    : mc.screen instanceof MalletWheelScreen, "Wrong wheel " + mc.screen);
            var label = Component.translatable(key).getString();
            var button = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow();
            var click = new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                    button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            require(mc.screen.mouseClicked(click, false), "Ignored " + label);
            mc.screen.mouseReleased(click);
            return true;
        });
        if (confirmation == null) {
            test.server("Hammer accepted Walkable Tunnel", p -> walkable(p.getMainHandItem()));
        } else {
            test.client("Workshop confirmed " + confirmation, mc -> latestMessage(mc, confirmation));
        }
        test.frame("ecosystem-" + item, image -> image.getWidth() == 1280);
        test.client("release C on " + item, mc -> {
            KeyMapping.set(C, false);
            require(mc.screen != null && mc.screen.keyReleased(new KeyEvent(InputConstants.KEY_C, 0, 0)),
                    "Wheel lost or ignored release");
            return true;
        });
        quiet("no second wheel after releasing C on " + item);
    }

    private static boolean walkable(ItemStack stack) {
        var mode = BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(Identifier.parse("hammer:multi_block_mining"))
                .orElseThrow();
        return walkable(stack, mode);
    }

    private static <T> boolean walkable(ItemStack stack, DataComponentType<T> mode) {
        return mode.codecOrThrow().encodeStart(JsonOps.INSTANCE, stack.get(mode)).getOrThrow()
                .getAsJsonObject().get("shape").getAsString().equals("walkable_tunnel");
    }

    private static boolean chat(Minecraft mc, String expected) {
        return messages(mc).stream().anyMatch(message -> message.content().getString().equals(expected));
    }

    static boolean latestMessage(Minecraft mc, String expected) {
        var lines = messages(mc);
        return !lines.isEmpty() && lines.getFirst().content().getString().equals(expected);
    }

    private static List<GuiMessage> messages(Minecraft mc) {
        try {
            var field = ChatComponent.class.getDeclaredField("allMessages");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var messages = (List<GuiMessage>) field.get(mc.gui.getChat());
            return messages;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot inspect server confirmation", e);
        }
    }
}
