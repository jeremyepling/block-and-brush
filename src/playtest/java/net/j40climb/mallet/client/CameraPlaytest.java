package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;

import net.j40climb.mallet.CameraItems;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Fly from the same player twice, then revisit both views with the Mallet equipped. */
final class CameraPlaytest {
    private static final Vec3 START = new Vec3(10.5, 161, 2.5);
    private static final BlockPos TARGET = new BlockPos(10, 162, 5);
    private final BrushPlaytest test;
    private final Pose[] saved = new Pose[2];

    CameraPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("equip the camera facing a Survival target", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(BlockPos.containing(START).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(TARGET, Blocks.GLASS.defaultBlockState());
            PlaytestWorld.teleport(p, level, START.x, START.y, START.z, 0);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, tool("architects_camera"));
            p.getInventory().setItem(1, tool("mallet"));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        save(0);
        save(1);
        test.select(1);
        cycle(1);
        cycle(2);
        cycle(0);
        test.server("Block & Brush camera complete", p -> {
            require(!p.isCreative() && p.position().distanceTo(START) < .01, "Camera moved the player");
            require(PlaytestWorld.level(p).getBlockState(TARGET).is(Blocks.GLASS), "Camera damaged the target");
            require(CameraItems.isCamera(p.getInventory().getItem(0)) && p.getMainHandItem().is(tool("mallet").getItem()),
                    "Expected inventory camera and equipped Mallet");
            return true;
        });
    }

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("block_and_brush:" + name)).orElseThrow());
    }

    private void save(int index) {
        test.client("Attack the glass with the camera for view " + (index + 1), mc -> {
            if (!ArchitectsCamera.ready() || !ArchitectsCamera.holdingCamera(mc)
                    || !(mc.hitResult instanceof BlockHitResult hit) || !TARGET.equals(hit.getBlockPos())) return false;
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
        test.client("detach at eye level and fly " + (index == 0 ? "up" : "right"), mc -> {
            if (!ArchitectsCamera.flying()) return false;
            require(ArchitectsCamera.currentPose().position().distanceTo(mc.player.getEyePosition()) < .01,
                    "Flight did not start at the player's eyes");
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
            return slot == 0 ? !ArchitectsCamera.active() && ArchitectsCamera.currentPose() == null
                    : ArchitectsCamera.active() && saved[slot - 1].equals(ArchitectsCamera.currentPose());
        });
    }
}
