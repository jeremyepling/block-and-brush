package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.MalletWheelInput.screen;
import static net.j40climb.mallet.client.BrushPlaytest.require;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.j40climb.mallet.ToolItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Compare Block & Brush and vanilla tools in both hands and as real dropped stacks. */
final class ToolComparisonPlaytest {
    private static final List<Integer> COMPARISON = List.of(0, 1, 6, 7);
    private final BrushPlaytest test;
    private final List<String> failures = new ArrayList<>();

    ToolComparisonPlaytest(BrushPlaytest test) {
        this.test = test;
    }

    void steps() {
        var tools = List.of("paintbrush", "mallet", "reinforced_paintbrush", "reinforced_mallet",
                "masterwork_paintbrush", "masterwork_mallet");
        var hotbar = new ArrayList<Identifier>();
        for (String tool : tools) hotbar.add(Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, tool));
        hotbar.add(Identifier.parse("minecraft:iron_pickaxe"));
        hotbar.add(Identifier.parse("minecraft:iron_axe"));
        test.server("equip all six Block & Brush tools and two vanilla references in the hotbar", p -> {
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (int slot = 0; slot < hotbar.size(); slot++) {
                var id = hotbar.get(slot);
                p.getInventory().setItem(slot, new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow()));
            }
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        int[][] icons = new int[tools.size()][];
        test.client("match the first-person hotbar to the six item textures", mc -> {
            if (!mc.options.getCameraType().isFirstPerson() || !mc.player.getOffhandItem().isEmpty()) return false;
            for (int slot = 0; slot < hotbar.size(); slot++) {
                var id = hotbar.get(slot);
                var held = mc.player.getInventory().getItem(slot);
                if (!BuiltInRegistries.ITEM.getKey(held.getItem()).equals(id)) return false;
            }
            for (int slot = 0; slot < tools.size(); slot++) {
                var texture = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "textures/item/" + tools.get(slot) + ".png");
                try (var input = mc.getResourceManager().open(texture); var image = NativeImage.read(input)) {
                    require(image.getWidth() == 16 && image.getHeight() == 16, "Expected 16x16 icon " + texture);
                    icons[slot] = new int[256];
                    for (int i = 0; i < 256; i++) icons[slot][i] = PlaytestFrame.pixel(image, i % 16, i / 16);
                } catch (IOException e) {
                    throw new AssertionError("Cannot read " + texture, e);
                }
            }
            return true;
        });
        for (int slot = 0; slot < hotbar.size(); slot++) {
            String tool = hotbar.get(slot).getPath().replace('_', '-');
            String name = (17 + slot) + (slot < tools.size() ? "-held-" + tool + "-hotbar" : "-vanilla-" + tool);
            test.select(slot);
            settle(hotbar.get(slot), false);
            test.frame(name, image -> {
                if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
                if (!heldToolVisible(image, tool.endsWith("paintbrush"), false)) failures.add(name + " missing held colors");
                for (int i = 0; i < icons.length; i++)
                    if (!matchesIcon(image, i, icons[i])) failures.add(name + " wrong " + tools.get(i) + " icon");
                return true;
            });
        }
        for (int i = 0; i < COMPARISON.size(); i++) {
            int slot = COMPARISON.get(i);
            var id = hotbar.get(slot);
            String name = (25 + i) + "-offhand-" + id.getPath().replace('_', '-');
            test.select(slot);
            swap();
            settle(id, true);
            test.frame(name, image -> {
                if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
                if (!heldToolVisible(image, id.getPath().endsWith("paintbrush"), true)) failures.add(name + " missing held colors");
                return true;
            });
            swap();
            settle(id, false);
        }
        ground(hotbar);
        test.client("verify Block & Brush and vanilla tool comparisons", mc -> {
            require(failures.isEmpty(), String.join(", ", failures));
            return true;
        });
    }

    private void swap() {
        test.client("swap hands with F", mc -> {
            KeyMapping.click(mc.options.keySwapOffhand.getDefaultKey());
            return true;
        });
    }

    private void settle(Identifier id, boolean offhand) {
        int[] settled = {0};
        test.client("raise " + id + (offhand ? " in offhand" : " in main hand"), mc -> {
            var held = offhand ? mc.player.getOffhandItem() : mc.player.getMainHandItem();
            var empty = offhand ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
            // Hand height advances by up to 0.4 per tick. Allow a complete lower/raise after a swap.
            if (!empty.isEmpty() || !BuiltInRegistries.ITEM.getKey(held.getItem()).equals(id)
                    //? if >=26.1 {
                    || mc.player.getItemSwapScale(0) < 1
                    //?} else {
                    /*|| mc.player.getAttackStrengthScale(0) < 1
                    *///?}
                    //? if >=26.3 {
                    /*|| mc.player.isSwinging()
                    *///?} else {
                    || mc.player.swinging
                    //?}
            ) settled[0] = 0;
            else settled[0]++;
            return settled[0] >= 7;
        });
    }

    private static boolean heldToolVisible(NativeImage image, boolean brush, boolean offhand) {
        // Mirror the same sky region for the offhand, outside the hotbar and below toasts.
        int wood = 0, bristles = 0;
        for (int x = 832; x < image.getWidth(); x += 4) for (int y = 144; y < image.getHeight(); y += 4) {
            int pixel = PlaytestFrame.pixel(image, offhand ? image.getWidth() - 1 - x : x, y);
            int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
            // Shaded honey bristles retain nearly as much green as red, unlike the darker wood.
            if (r >= 70 && r > g && 8 * g >= 7 * r && g >= b + 4) bristles++;
            else if (r > g + 10 && g > b + 5) wood++;
        }
        // Allow a narrow diagonal handle or tip anywhere in the vanilla handheld pose.
        return wood >= 32 && (!brush || bristles >= 32);
    }

    private static boolean matchesIcon(NativeImage image, int slot, int[] icon) {
        // At GUI scale two each 16x16 icon starts 88 GUI units left of center plus 20 per slot.
        int opaque = 0;
        for (int i = 0; i < icon.length; i++) {
            if ((icon[i] >>> 24) != 255) continue;
            opaque++;
            int actual = PlaytestFrame.pixel(image, 640 + 2 * (20 * slot - 88 + i % 16), 720 - 2 * (19 - i / 16));
            //? if >=26.1 {
            if ((actual & 0xffffff) != (icon[i] & 0xffffff)) return false;
            //?} else {
            /*// The 1.21.1 hotbar shades white to 252. Allow one rounding step per shaded channel.
            for (int shift = 0; shift < 24; shift += 8) {
                int shaded = Math.round((icon[i] >> shift & 255) * (252f / 255f));
                if (Math.abs((actual >> shift & 255) - shaded) > 1) return false;
            }
            *///?}
        }
        return opaque > 0;
    }

    private void ground(List<Identifier> hotbar) {
        test.server("extend the platform under the throw path", p -> {
            for (var pos : BlockPos.betweenClosed(8, 100, -27, 18, 100, -16))
                p.level().setBlockAndUpdate(pos, PlaytestWorld.WHITE_CONCRETE.defaultBlockState());
            return true;
        });
        record Drop(int id, UUID uuid) {}
        var drops = new ArrayList<Drop>();
        for (int slot : COMPARISON) {
            var id = hotbar.get(slot);
            test.select(slot);
            test.client("drop " + id + " with Q", mc -> {
                require(screen(mc) == null && BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).equals(id),
                        "Wrong tool before drop " + id);
                KeyMapping.click(mc.options.keyDrop.getDefaultKey());
                return true;
            });
            test.server("confirm one intact " + id + " landed", p -> {
                if (!p.getMainHandItem().isEmpty()) return false;
                var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
                var nearby = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(10),
                        entity -> entity.getItem().is(item));
                require(p.getInventory().countItem(item) == 0 && nearby.size() == 1
                        && ItemStack.matches(nearby.getFirst().getItem(), new ItemStack(item)), "Lost or duplicated " + id);
                var entity = nearby.getFirst();
                if (!entity.onGround()) return false;
                require(p.level().getBlockState(entity.blockPosition().below()).is(PlaytestWorld.WHITE_CONCRETE),
                        "Missed the platform with " + id);
                drops.add(new Drop(entity.getId(), entity.getUUID()));
                return true;
            });
        }
        test.server("line up the four original drops facing the same camera", p -> {
            for (int i = 0; i < drops.size(); i++) {
                var entity = PlaytestWorld.level(p).getEntity(drops.get(i).uuid());
                require(entity instanceof ItemEntity, "Missing landed drop " + i);
                entity.setDeltaMovement(0, 0, 0);
                entity.teleportTo(rowX(i), 101, -24);
            }
            PlaytestWorld.teleport(p, PlaytestWorld.level(p), 13.5, 101, -26, 33);
            return true;
        });
        test.client("frame the row against white concrete", mc -> {
            if (Math.abs(mc.player.getXRot() - 33) > .1 || !mc.player.getMainHandItem().isEmpty()) return false;
            for (int i = 0; i < drops.size(); i++) {
                if (!(mc.level.getEntity(drops.get(i).id()) instanceof ItemEntity entity)
                        || !entity.getUUID().equals(drops.get(i).uuid())
                        || entity.distanceToSqr(rowX(i), 101, -24) > .01) return false;
                var expected = hotbar.get(COMPARISON.get(i));
                require(BuiltInRegistries.ITEM.getKey(entity.getItem().getItem()).equals(expected), "Missing " + expected);
            }
            mc.options.fov().set(44);
            PlaytestFrame.hideGui(mc, true);
            return true;
        });
        // Vanilla spin advances 1/20 radian each tick with independent random starting angles.
        // Sample roughly 45 degrees apart, so every tool shows a broad face and a thin edge.
        int[] next = {0};
        for (int phase = 0; phase < 4; phase++) {
            String name = (29 + phase) + "-ground-row-" + (1 + phase);
            test.client("wait for the next rotation of " + name, mc -> {
                if (next[0] == 0) next[0] = mc.player.tickCount + 8;
                if (mc.player.tickCount < next[0]) return false;
                next[0] = mc.player.tickCount + 16;
                return true;
            });
            test.frame(name, image -> {
                if (image.getWidth() != 1280 || image.getHeight() != 720) return false;
                for (int i = 0; i < COMPARISON.size(); i++) {
                    if (!visibleInRow(image, i)) failures.add(name + " missing " + hotbar.get(COMPARISON.get(i)));
                }
                return true;
            });
        }
        test.server("retain exactly the four dropped tools", p -> {
            var nearby = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(10));
            require(nearby.size() == 4 && drops.size() == 4, "Expected four original drops on the platform");
            for (int i = 0; i < COMPARISON.size(); i++) {
                var expected = BuiltInRegistries.ITEM.getOptional(hotbar.get(COMPARISON.get(i))).orElseThrow();
                var drop = drops.get(i);
                require(p.getInventory().countItem(expected) == 0 && nearby.stream().anyMatch(entity ->
                                drop.equals(new Drop(entity.getId(), entity.getUUID()))
                                        && ItemStack.matches(entity.getItem(), new ItemStack(expected))),
                        "Missing or changed original drop " + drop + " for " + expected);
            }
            return true;
        });
    }

    private static double rowX(int index) {
        return 13.5 + (1.5 - index) * .8; // Looking south, positive X is screen left.
    }

    private static boolean visibleInRow(NativeImage image, int index) {
        // Each tool occupies one quarter of the image. Even edge-on, its outline is darker than the floor.
        int dark = 0;
        for (int x = index * 320 + 16; x < (index + 1) * 320 - 16; x += 3)
            for (int y = 190; y < 520; y += 3) {
                int pixel = PlaytestFrame.pixel(image, x, y);
                if ((pixel >> 16 & 255) < 95 && (pixel >> 8 & 255) < 95 && (pixel & 255) < 95) dark++;
            }
        return dark >= 16;
    }
}
