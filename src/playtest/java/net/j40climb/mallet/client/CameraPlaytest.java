package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.j40climb.mallet.CameraItems;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Fly from the same player twice, then revisit both views with the Mallet equipped. */
final class CameraPlaytest {
    private static final Vec3 START = new Vec3(10.5, 161, 2.5);
    private static final BlockPos TARGET = new BlockPos(10, 162, 5);
    private static final ArchitectsCamera.Choice GRAYSCALE = new ArchitectsCamera.Choice("grayscale", 0);
    private final BrushPlaytest test;
    private final Pose[] saved = new Pose[2];

    CameraPlaytest(BrushPlaytest test) { this.test = test; }

    void steps(boolean creative) {
        if (creative) checkCreativeCatalog();
        test.select(0);
        test.server("equip the camera facing a Survival target", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(BlockPos.containing(START).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(TARGET, Blocks.GLASS.defaultBlockState());
            if (creative) {
                level.setBlockAndUpdate(TARGET.east(), PlaytestWorld.YELLOW_CONCRETE.defaultBlockState());
                level.setBlockAndUpdate(TARGET.west(), PlaytestWorld.BLUE_CONCRETE.defaultBlockState());
            }
            PlaytestWorld.teleport(p, level, START.x, START.y, START.z, 0);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, tool(creative ? "creative_architects_camera" : "architects_camera"));
            p.getInventory().setItem(1, tool("mallet"));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        save(0, creative);
        if (creative) checkSwapWhileFlying();
        save(1, false);
        test.select(1);
        cycle(1);
        cycle(2);
        cycle(0);
        test.server(creative ? "Creative camera complete" : "Block & Brush camera complete", p -> {
            require(!p.isCreative() && p.position().distanceTo(START) < .01, "Camera moved the player");
            require(PlaytestWorld.level(p).getBlockState(TARGET).is(Blocks.GLASS), "Camera damaged the target");
            require(CameraItems.isCamera(p.getInventory().getItem(0)) && p.getMainHandItem().is(tool("mallet").getItem()),
                    "Expected inventory camera and equipped Mallet");
            return true;
        });
    }

    private void checkCreativeCatalog() {
        test.client("populate Creative inventory tabs and search", mc -> {
            CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
            var workshop = BuiltInRegistries.CREATIVE_MODE_TAB.getOptional(
                    Identifier.parse("block_and_brush:items")).orElseThrow();
            Item mallet = tool("mallet").getItem();
            require(workshop.getDisplayItems().stream().anyMatch(stack -> stack.is(mallet)),
                    "Creative workshop tab did not populate its regular Mallet");
            require(CreativeModeTabs.searchTab().getDisplayItems().stream().anyMatch(stack -> stack.is(mallet)),
                    "Creative search did not include the regular Mallet");
            for (String name : List.of("creative_mallet", "creative_paintbrush", "creative_sculptors_chisel",
                    "creative_architects_sketchbook", "creative_architects_camera")) {
                Item item = tool(name).getItem();
                require(CreativeModeTabs.allTabs().stream().noneMatch(tab ->
                                tab.getDisplayItems().stream().anyMatch(stack -> stack.is(item))
                                || tab.getSearchTabDisplayItems().stream().anyMatch(stack -> stack.is(item))),
                        name + " appeared in a populated Creative tab or search");
            }
            return true;
        });
    }

    private void checkSwapWhileFlying() {
        startFlight("the lens entitlement swap");
        test.client("clear the lens from the first saved flight", mc -> {
            if (!ArchitectsCamera.flying()) return false;
            require(ArchitectsCamera.canSwitchLens(), "Creative Camera in Survival lost grayscale before the swap");
            if (ArchitectsCamera.grayscale()) ArchitectsCamera.choose(new ArchitectsCamera.Choice("clear", 0));
            PlaytestFrame.hideGui(mc, true);
            return true;
        });
        test.frame("camera-clear", image -> {
            if (!targets(image, false)) return false;
            // Negative control: a no-op shader would return this exact frame.
            if (targets(image, true)) throw new IllegalStateException("Grayscale accepted unchanged color targets");
            return true;
        });
        test.client("start grayscale before replacing the active camera", mc -> {
            require(ArchitectsCamera.flying() && !ArchitectsCamera.grayscale(), "Expected clear flight before grayscale");
            ArchitectsCamera.choose(GRAYSCALE);
            require(ArchitectsCamera.grayscaleVisible(), "Creative Camera failed to enable grayscale without a lens");
            return true;
        });
        test.frame("camera-grayscale", image -> targets(image, true));
        test.server("replace the active camera in the same slot", p -> {
            require(!p.isCreative() && !p.isSpectator() && !p.getAbilities().instabuild && PlaytestInput.slot(p) == 0
                            && p.getMainHandItem().is(tool("creative_architects_camera").getItem()),
                    "Expected the Creative Camera in the active Survival slot");
            p.getInventory().setItem(0, tool("architects_camera"));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        test.client("the regular camera loses the detached view and grayscale entitlement", mc -> {
            var regular = tool("architects_camera").getItem();
            if (!mc.player.getMainHandItem().is(regular) || !ArchitectsCamera.cameraStack().is(regular)) return false;
            require(ArchitectsCamera.ready() && !ArchitectsCamera.active() && !ArchitectsCamera.flying()
                            && ArchitectsCamera.selected() == 0 && !ArchitectsCamera.grayscale()
                            && !ArchitectsCamera.canSwitchLens(),
                    "Replacing the active camera carried flight or lens entitlement to the regular stack");
            ArchitectsCamera.choose(GRAYSCALE);
            require(!ArchitectsCamera.grayscale(), "The regular camera enabled grayscale without a lens");
            return true;
        });
        test.frame("camera-restored", image -> targets(image, false));
        test.client("restore the HUD after checking the camera swap", mc -> {
            PlaytestFrame.hideGui(mc, false);
            return true;
        });
    }

    private static boolean targets(NativeImage image, boolean grayscale) {
        // Facing south at 70 degrees vertical FOV, the blocks 2.5 m ahead are
        // centered 0.286 frame heights either side of the glass. East is left.
        int h = image.getHeight(), cx = image.getWidth() / 2;
        int matches = 0;
        for (int i = -4; i <= 4; i++) {
            int offset = h * (28 + i) / 100;
            for (int j = -4; j <= 4; j++) {
                int y = h / 2 + h * j / 100;
                var yellow = new Sample(PlaytestFrame.pixel(image, cx - offset, y));
                var blue = new Sample(PlaytestFrame.pixel(image, cx + offset, y));
                // Retain light/dark contrast to reject blank or fogged frames.
                if (grayscale ? yellow.neutral() && blue.neutral() && yellow.green() > blue.green() + 35
                        : yellow.yellow() && blue.blueDominant()) matches++;
            }
        }
        return matches >= 65; // At least 80% of the 81 pairs.
    }

    private record Sample(int argb) {
        int red() { return (argb >>> 16) & 255; }
        int green() { return (argb >>> 8) & 255; }
        int blue() { return argb & 255; }
        boolean yellow() { return Math.min(red(), green()) > blue() + 35; }
        boolean blueDominant() { return blue() > Math.max(red(), green()) + 25; }
        boolean neutral() {
            return Math.max(red(), Math.max(green(), blue())) - Math.min(red(), Math.min(green(), blue())) <= 5;
        }
    }

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("block_and_brush:" + name)).orElseThrow());
    }

    private void startFlight(String description) {
        test.client("Attack the glass with the camera for " + description, mc -> {
            if (!ArchitectsCamera.ready() || !ArchitectsCamera.holdingCamera(mc)
                    || !(mc.hitResult instanceof BlockHitResult hit) || !TARGET.equals(hit.getBlockPos())) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
    }

    private void save(int index, boolean creative) {
        startFlight("view " + (index + 1));
        test.client("detach at eye level and fly " + (index == 0 ? "up" : "right"), mc -> {
            if (!ArchitectsCamera.flying()) return false;
            require(ArchitectsCamera.currentPose().position().distanceTo(mc.player.getEyePosition()) < .01,
                    "Flight did not start at the player's eyes");
            require(!mc.player.isCreative() && ArchitectsCamera.canSwitchLens() == creative,
                    "Wrong lens entitlement when starting a Survival flight");
            if (creative) {
                require(!mc.player.getInventory().contains(tool("camera_grayscale_lens"))
                                && !mc.player.getInventory().contains(tool("camera_clear_lens")),
                        "Remove spare lenses before checking the Creative Camera");
                ArchitectsCamera.choose(GRAYSCALE);
                require(ArchitectsCamera.grayscaleVisible(), "Creative Camera failed to select grayscale in Survival");
            }
            (index == 0 ? mc.options.keyJump : mc.options.keyRight).setDown(true);
            return true;
        });
        test.client("Use to save detached view " + (index + 1), mc -> {
            var pose = ArchitectsCamera.currentPose();
            if (index == 0 ? pose.y() < mc.player.getEyeY() + 1 : pose.x() > START.x - 1) return false;
            (index == 0 ? mc.options.keyJump : mc.options.keyRight).setDown(false);
            saved[index] = pose;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.client("leave flight after saving view " + (index + 1), mc ->
                !ArchitectsCamera.active() && ArchitectsCamera.hasViews() && mc.player.position().distanceTo(START) < .01);
    }

    private void cycle(int slot) {
        test.client("press ] holding the Mallet for slot " + slot, mc -> {
            if (!ArchitectsCamera.ready() || !mc.player.getMainHandItem().is(tool("mallet").getItem())) return false;
            KeyMapping.click(PlaytestInput.binding(MalletWheelInput.DEFAULT_CYCLE_CAMERA));
            return true;
        });
        test.client(slot == 0 ? "return to player view" : "restore saved pose " + slot, mc -> {
            if (ArchitectsCamera.selected() != slot) return false;
            require(!ArchitectsCamera.flying() && mc.player.position().distanceTo(START) < .01, "Unexpected flight or movement");
            require(!ArchitectsCamera.grayscale(), "Regular camera restored the saved Creative-only lens");
            return slot == 0 ? !ArchitectsCamera.active() && ArchitectsCamera.currentPose() == null
                    : ArchitectsCamera.active() && saved[slot - 1].equals(ArchitectsCamera.currentPose());
        });
    }
}
