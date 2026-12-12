package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.AIM;
import static net.j40climb.mallet.client.BrushPlaytest.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.brush.Pigments;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/** Exercise Minecraft's normal Use and Pick bindings from both sides of the reach limit. */
final class ReachPlaytest {
    private final BrushPlaytest test;

    ReachPlaytest(BrushPlaytest test) {
        this.test = test;
    }

    void steps() {
        test.client("restore the wide view and reselect the brush", mc -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.resizeGui();
            mc.player.getInventory().setSelectedSlot(0);
            return true;
        });
        test.server("prepare a distant platform and equip the second slot", p -> {
            if (p.getInventory().getSelectedSlot() != 0) return false;
            for (var pos : BlockPos.betweenClosed(6, 100, -27, 8, 100, -25))
                p.level().setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
            // Undo can return the wool to any open slot. Re-equip that stack before filling slot 1.
            if (p.getOffhandItem().isEmpty()) {
                for (int slot = 1; slot < 36; slot++) {
                    if (!p.getInventory().getItem(slot).is(Blocks.RED_WOOL.asItem())) continue;
                    p.setItemInHand(InteractionHand.OFF_HAND, p.getInventory().removeItem(slot, 20));
                    break;
                }
            }
            require(p.getOffhandItem().is(Blocks.RED_WOOL.asItem()) && p.getOffhandItem().getCount() == 20
                    && p.getInventory().getItem(1).isEmpty(), "Could not re-equip the refunded wool");
            var mallet = BuiltInRegistries.ITEM.getOptional(Identifier.parse("builders_workshop:mallet")).orElseThrow();
            p.getInventory().setItem(1, new ItemStack(mallet));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        aim(30);
        outline("13-survival-brush-30", true);
        click("right-click the distant wall in Survival", InputConstants.MOUSE_BUTTON_RIGHT);
        test.client("preview all 20 distant blocks and their Survival costs", BrushPlaytest::preview);
        test.click("clear the distant preview", 36, -15);
        test.client("wait for the server to release the preview", mc -> mc.screen == null && BrushTerrain.current() == null);

        test.server("enter Creative with all 20 red wool still available", p -> {
            require(p.getOffhandItem().is(Blocks.RED_WOOL.asItem()) && p.getOffhandItem().getCount() == 20,
                    "Preview spent red wool");
            p.setGameMode(GameType.CREATIVE);
            return true;
        });
        select(1);
        aim(30.5);
        test.client("hide the target beyond 30 blocks", mc -> WorkshopTarget.lines().isEmpty());
        click("try the Mallet beyond 30 blocks", InputConstants.MOUSE_BUTTON_RIGHT);
        // The server receives this slot change after the Use packet on the same connection.
        select(0);
        test.server("reject the distant placement", p -> {
            require(p.level().isEmptyBlock(AIM.north()), "Mallet placed a wall beyond 30 blocks");
            return true;
        });
        select(1);
        aim(29.5);
        outline("14-creative-mallet-29", false);
        click("build a wall 29.5 blocks away with the Mallet", InputConstants.MOUSE_BUTTON_RIGHT);
        test.server("place the 5 by 4 red wall without spending Creative stock", p -> {
            if (!p.level().getBlockState(AIM.north()).is(Blocks.RED_WOOL)) return false;
            for (var pos : BrushPlaytest.positions()) {
                require(p.level().getBlockState(pos).is(Blocks.WHITE_WOOL)
                        && p.level().getBlockState(pos.north().above()).is(Blocks.RED_WOOL),
                        "Wrong wall at " + pos);
            }
            require(p.isCreative() && p.getOffhandItem().is(Blocks.RED_WOOL.asItem())
                    && p.getOffhandItem().getCount() == 20, "Creative build consumed wool");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blocks.WHITE_WOOL));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        select(0);
        test.client("face the new red wall with white wool in the offhand", mc ->
                mc.player.getOffhandItem().is(Blocks.WHITE_WOOL.asItem()) && aimed(mc.player, AIM.north(), 28.5));
        outline("15-creative-brush-28", true);
        click("middle-click the new wall in Creative", InputConstants.MOUSE_BUTTON_MIDDLE);
        test.client("sample three shades from the target instead of the offhand", mc -> {
            if (!(mc.screen instanceof BrushScreen screen)) return false;
            var preview = screen.preview();
            var settings = preview.settings();
            require(preview.creative() && preview.label().endsWith("20 blocks") && settings.mode().equals("texture")
                    && settings.mix().size() == 3 && settings.mix().getFirst().equals("minecraft:red_wool"),
                    "Unexpected Creative sample: " + preview);
            return true;
        });
        test.click("inspect suggested neighbors for red wool", 20, 59);
        // Page through the actual picker if new materials have pushed all the wide hues down.
        var neighbors = Set.of("minecraft:spruce_planks", "minecraft:oak_planks",
                "minecraft:yellow_terracotta", "minecraft:magenta_wool");
        var suggestions = Pigments.creativeSuggestions("minecraft:red_wool", Set.of());
        int capacity = BrushLayout.pickerRows(360) * 7;
        int index = neighbors.stream().mapToInt(suggestions::indexOf).filter(i -> i >= 0).min().orElse(-1);
        for (int page = 0; page < index / capacity; page++)
            test.click("next page of red suggestions", 151, 360 - BrushLayout.PAGER + 8);
        test.frame("16-creative-red-suggestions", image -> suggestedNeighbor(image, neighbors));
        test.click("clear the Creative sample", 36, -15);
        test.client("release the Creative sample", mc -> mc.screen == null && BrushTerrain.current() == null);
        distantRoof();
        toolIcons();
    }

    private void toolIcons() {
        var tools = List.of("paintbrush", "mallet", "reinforced_paintbrush", "reinforced_mallet",
                "masterwork_paintbrush", "masterwork_mallet");
        test.server("equip all six Workshop tools in the hotbar", p -> {
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (int slot = 0; slot < tools.size(); slot++) {
                var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, tools.get(slot));
                p.getInventory().setItem(slot, new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow()));
            }
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        int[][] icons = new int[tools.size()][];
        test.client("match the first-person hotbar to the six item textures", mc -> {
            if (!mc.options.getCameraType().isFirstPerson() || !mc.player.getOffhandItem().isEmpty()) return false;
            for (int slot = 0; slot < tools.size(); slot++) {
                var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, tools.get(slot));
                var held = mc.player.getInventory().getItem(slot);
                if (!BuiltInRegistries.ITEM.getKey(held.getItem()).equals(id)) return false;
            }
            for (int slot = 0; slot < tools.size(); slot++) {
                var texture = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "textures/item/" + tools.get(slot) + ".png");
                try (var input = mc.getResourceManager().open(texture); var image = NativeImage.read(input)) {
                    require(image.getWidth() == 16 && image.getHeight() == 16, "Expected 16x16 icon " + texture);
                    icons[slot] = image.getPixels();
                } catch (IOException e) {
                    throw new AssertionError("Cannot read " + texture, e);
                }
            }
            return true;
        });
        select(0);
        test.frame("17-held-paintbrush-hotbar", image -> toolFrame(image, icons, true));
        select(1);
        test.frame("18-held-mallet-hotbar", image -> toolFrame(image, icons, false));
    }

    private static boolean toolFrame(NativeImage image, int[][] icons, boolean brush) {
        if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
        // Wait until the raised first-person model shows the cyan brush tip or wooden Mallet head.
        int visible = 0;
        for (int x = 960; x < 1150; x += 4) for (int y = 410; y < 444; y += 4) {
            int pixel = image.getPixel(x, y);
            int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
            if (brush ? r < 45 && b > 50 && g > 2 * r : r >= 50 && g > 30 && b < 75 && r > g && g > b)
                visible++;
        }
        if (visible < 300) return false;
        // At GUI scale two each 16x16 icon starts 88 GUI units left of center plus 20 per slot.
        for (int slot = 0; slot < icons.length; slot++) {
            int opaque = 0, matches = 0;
            for (int i = 0; i < icons[slot].length; i++) {
                int expected = icons[slot][i];
                if ((expected >>> 24) != 255) continue;
                opaque++;
                int actual = image.getPixel(640 + 2 * (20 * slot - 88 + i % 16), 720 - 2 * (19 - i / 16));
                if (Math.abs((expected >> 16 & 255) - (actual >> 16 & 255)) <= 5
                        && Math.abs((expected >> 8 & 255) - (actual >> 8 & 255)) <= 5
                        && Math.abs((expected & 255) - (actual & 255)) <= 5) matches++;
            }
            if (opaque == 0 || matches * 10 < opaque * 9) return false;
        }
        return true;
    }

    private void distantRoof() {
        // Hit the north face of a lone support. The raised ridge clears it and ends 33 blocks ahead.
        var support = AIM.east(6);
        var farRidge = support.south(3).above(2);
        select(1);
        test.server("set up a clear roof span at maximum reach", p -> {
            var level = p.level();
            level.setBlockAndUpdate(support, Blocks.OAK_PLANKS.defaultBlockState());
            var platform = support.offset(0, -2, -30);
            level.setBlockAndUpdate(platform.north(), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(platform, Blocks.OAK_PLANKS.defaultBlockState());
            p.teleportTo(level, platform.getX() + .5, platform.getY() + 1, platform.getZ(), Set.of(), 0, 0, true);
            checkRoof(p, support, false);
            return true;
        });
        test.client("choose Roof while aiming at the support 30 blocks away", mc -> {
            if (!aimed(mc.player, support, 30)) return false;
            mc.getConnection().sendCommand("mallet mode roof");
            return true;
        });
        test.server("confirm a reachable support and a far ridge beyond 32 blocks", p ->
                aimed(p, support, 30) && farRidge.distSqr(p.blockPosition()) > 32 * 32);
        click("right-click the support with the Mallet", InputConstants.MOUSE_BUTTON_RIGHT);
        test.server("build all five roof rows including the far edge", p -> {
            if (!p.level().getBlockState(farRidge).is(Blocks.WHITE_WOOL)) return false;
            checkRoof(p, support, true);
            return true;
        });
        test.client("undo the distant roof from the same position", mc -> {
            if (!mc.level.getBlockState(farRidge).is(Blocks.WHITE_WOOL)) return false;
            mc.getConnection().sendCommand("mallet undo");
            return true;
        });
        test.server("remove all 25 roof blocks and preserve the support", p -> {
            if (!p.level().isEmptyBlock(farRidge)) return false;
            checkRoof(p, support, false);
            return true;
        });
        test.client("Workshop reach complete", mc -> mc.level.isEmptyBlock(farRidge) && aimed(mc.player, support, 30));
    }

    private static void checkRoof(Player player, BlockPos support, boolean built) {
        var level = player.level();
        require(level.getBlockState(support).is(Blocks.OAK_PLANKS), "Roof changed its support");
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 3; z++) {
            var pos = support.offset(x, 2 - Math.abs(x), z);
            require(built ? level.getBlockState(pos).is(Blocks.WHITE_WOOL) : level.isEmptyBlock(pos),
                    "Unexpected roof block at " + pos);
        }
    }

    private void select(int slot) {
        test.client("select slot " + slot, mc -> {
            mc.player.getInventory().setSelectedSlot(slot);
            return true;
        });
        test.server("confirm slot " + slot, p -> p.getInventory().getSelectedSlot() == slot);
    }

    private void aim(double distance) {
        test.server("stand " + distance + " blocks from the white wall", p -> {
            p.teleportTo(p.level(), 7.5, 101, AIM.getZ() - distance, Set.of(), 0, 0, true);
            return true;
        });
        test.client("settle the client camera at " + distance, mc -> mc.screen == null && aimed(mc.player, AIM, distance));
        test.server("confirm the same server aim at " + distance, p -> aimed(p, AIM, distance));
    }

    private static boolean aimed(Player player, BlockPos target, double distance) {
        // Independently probe the fixture even when the tool should see no target. Never set mc.hitResult.
        return player.pick(31, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getBlockPos().equals(target)
                && Math.abs(player.getEyePosition().distanceTo(hit.getLocation()) - distance) < .01;
    }

    private void click(String name, int button) {
        test.client(name, mc -> {
            require(mc.screen == null, "Unexpected screen " + mc.screen);
            KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        });
    }

    private void outline(String name, boolean surface) {
        test.client("outline " + (surface ? "the whole wall" : "one block"), mc -> {
            var lines = WorkshopTarget.lines();
            if (lines.isEmpty()) return false;
            double left = lines.stream().mapToDouble(l -> Math.min(l.x1(), l.x2())).min().orElseThrow();
            double right = lines.stream().mapToDouble(l -> Math.max(l.x1(), l.x2())).max().orElseThrow();
            return Math.abs(left - (surface ? 5 : 7)) < .1 && Math.abs(right - (surface ? 10 : 8)) < .1;
        });
        test.frame(name, image -> {
            if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
            // Count cyan on both sides of the crosshair. A one-block cursor cannot pass as a surface.
            int left = 0, right = 0;
            int offset = surface ? 25 : 4;
            for (int x = 575; x < 705; x++) for (int y = 285; y < 400; y++) {
                int pixel = image.getPixel(x, y);
                if ((pixel >> 16 & 255) < 100 && (pixel >> 8 & 255) > 170 && (pixel & 255) > 180) {
                    if (x < 640 - offset) left++;
                    if (x > 640 + offset) right++;
                }
            }
            return left >= 10 && right >= 10;
        });
    }

    private static boolean suggestedNeighbor(NativeImage image, Set<String> neighbors) {
        // Check the white suggestion marker and the material's color stripe in the same swatch.
        for (int i = 0; i < BrushLayout.pickerRows(360) * 7; i++) {
            int x = 6 + i % 7 * 24, y = 76 + i / 7 * 23;
            if ((image.getPixel(2 * (x + 1), 2 * (y + 1)) & 0xffffff) != 0xf5f5f5) continue;
            int color = image.getPixel(2 * (x + 10), 2 * (y + 19)) & 0xffffff;
            for (String id : neighbors) if (color == Pigments.rgb(id)) return true;
        }
        return false;
    }
}
