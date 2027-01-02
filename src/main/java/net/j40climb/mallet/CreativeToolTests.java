package net.j40climb.mallet;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.BrushPackets.Action;
import net.j40climb.mallet.BrushPackets.Request;
import net.j40climb.mallet.BrushPackets.Sculpt;
import net.j40climb.mallet.BrushPackets.Seen;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Plan;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.Vec3;

/** Exercise the shared edit handlers with Creative variants and a real Survival player. */
final class CreativeToolTests {
    private static final BlockPos TARGET = new BlockPos(3, 2, 1);
    private static final Direction FACE = Direction.SOUTH;
    private static final int STOCK_SLOT = 10;
    private static final int RESERVE_SLOT = 11;
    private final GameTestHelper helper;
    private final ServerPlayer player;
    private final ItemStack reserve = new ItemStack(Items.BRICKS, 2);
    private long id;

    static void run(GameTestHelper helper) {
        try (var fixture = SurvivalPlayer.join(helper, "creative-tools", new BlockPos(4, 1, 6))) {
            //? if neoforge {
            net.neoforged.neoforge.network.registration.NetworkRegistry.onMinecraftRegister(
                    fixture.player().connection.getConnection(),
                    Set.of(BrushPackets.Ghost.TYPE.id(), BrushPackets.Result.TYPE.id()));
            //?}
            var test = new CreativeToolTests(helper, fixture.player());
            test.catalogAndCaps();
            test.mallet();
            test.chisel();
            test.sketchbook();
            test.paintAndReplay();
            test.gameModeChange();
            test.assertSurvival();
            helper.succeed();
        }
    }

    private CreativeToolTests(GameTestHelper helper, ServerPlayer player) {
        this.helper = helper;
        this.player = player;
        reserve.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved bricks"));
        helper.setBlock(TARGET, Blocks.STONE);
    }

    private void catalogAndCaps() {
        for (var tool : Tool.values()) {
            var basic = stack(tool.id);
            var creative = equip("creative_" + tool.id);
            var item = ToolItem.held(player);
            helper.assertTrue(item.tool == tool && ToolItem.creativeBuilding(player), "Wrong creative variant for " + tool);
            assertVariantGlint(creative, basic, tool.id);
            if (tool.usesMalletPreview()) {
                var ordinary = (ToolItem) stack(tool == Tool.MALLET ? "masterwork_mallet" : tool.id).getItem();
                helper.assertTrue(item.tier == ordinary.tier, "Creative " + tool + " should use the existing tier geometry");
            } else {
                PreviewService.checkSize(tool, item.tier, ToolItem.creativeBuilding(player), Plan.MAX_CELLS);
                assertRefusedSize(tool, item.tier, ToolItem.creativeBuilding(player), Plan.MAX_CELLS + 1);
                hold(basic);
                assertRefusedSize(tool, ToolItem.held(player).tier, ToolItem.creativeBuilding(player), Tool.Tier.BASIC.limit + 1);
            }
        }
        var camera = equip("creative_architects_camera");
        var ordinary = stack("architects_camera");
        assertVariantGlint(camera, ordinary, "architects_camera");
        helper.assertTrue(CameraItems.isCamera(camera) && CameraItems.hasGrayscale(player, camera)
                        && !CameraItems.hasGrayscale(player, ordinary) && !ToolItem.creativeBuilding(player),
                "Creative camera should offer grayscale with no lens and leave ordinary camera and building unchanged");
        assertSurvival();
    }

    private void assertVariantGlint(ItemStack creative, ItemStack ordinary, String name) {
        helper.assertTrue(creative.getItem() != ordinary.getItem() && creative.hasFoil() && !ordinary.hasFoil(),
                "Expected a distinct Creative " + name + " with glint");
    }

    private void assertRefusedSize(Tool tool, Tool.Tier tier, boolean free, int size) {
        try {
            PreviewService.checkSize(tool, tier, free, size);
        } catch (IllegalStateException | IllegalArgumentException expected) {
            return;
        }
        helper.assertTrue(false, tool + " accepted an oversized plan of " + size + " blocks");
    }

    private void mallet() {
        equip("creative_mallet");
        ToolItem.setMode(player, "line");
        var wool = WorkshopStates.block("minecraft:white_wool");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(wool.asItem()));
        offerMallet(TARGET);
        malletAction(Action.POINT);
        var quote = offerMallet(TARGET);
        helper.assertTrue(quote.creative() && quote.message().isEmpty(), "Creative Mallet line was blocked: " + quote);
        helper.assertTrue("OK".equals(MalletService.click(player, helper.absolutePos(TARGET), FACE)),
                "Creative Mallet could not place a line");
        helper.assertBlockPresent(wool, TARGET.south());
        count(wool.asItem(), 1);
        replay("undo", true);
        helper.assertBlockPresent(Blocks.AIR, TARGET.south());
        count(wool.asItem(), 1);
        helper.assertTrue(player.getOffhandItem().is(wool.asItem()), "Mallet changed its offhand swatch");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        assertSurvival();
    }

    private void chisel() {
        equip("creative_sculptors_chisel");
        ToolItem.setMode(player, "branch");
        var start = TARGET.west();
        var end = TARGET.east();
        helper.setBlock(start, Blocks.STONE);
        helper.setBlock(end, Blocks.STONE);
        var straight = ChiselSettings.DEFAULT.adjust("profile", -1).adjust("curvature", -15).adjust("irregularity", -2);
        sculpt(start, straight);
        ChiselService.packet(player, new Seen(id, Action.POINT));
        sculpt(end, straight);
        ChiselService.packet(player, new Seen(id, Action.BUILD));
        var log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        for (var pos : List.of(start, TARGET, end))
            helper.assertTrue(helper.getBlockState(pos.south()).equals(log), "Creative Chisel did not place a free branch at " + pos);
        count(Items.OAK_LOG, 0);
        replay("undo", true);
        for (var pos : List.of(start, TARGET, end)) helper.assertBlockPresent(Blocks.AIR, pos.south());
        count(Items.OAK_LOG, 0);
        helper.setBlock(start, Blocks.AIR);
        helper.setBlock(end, Blocks.AIR);
        assertSurvival();
    }

    private void sketchbook() {
        equip("creative_architects_sketchbook");
        ToolItem.setMode(player, "copy");
        helper.setBlock(TARGET, Blocks.COMMAND_BLOCK);
        offerMallet(TARGET);
        malletAction(Action.POINT);
        var protectedQuote = offerMallet(TARGET);
        helper.assertTrue(!protectedQuote.message().isEmpty(), "Creative Sketchbook accepted an operator block");
        malletAction(Action.ANCHOR);
        malletAction(Action.BUILD);
        helper.assertBlockPresent(Blocks.COMMAND_BLOCK, TARGET);
        helper.assertTrue(ToolItem.held(player).mode(player).equals("copy"), "Protected capture changed the clipboard mode");

        ToolItem.setMode(player, "copy");
        helper.setBlock(TARGET, Blocks.BRICKS);
        offerMallet(TARGET);
        malletAction(Action.POINT);
        var copy = offerMallet(TARGET);
        helper.assertTrue(copy.message().isEmpty(), "Expected a valid one-block copy: " + copy);
        malletAction(Action.ANCHOR);
        malletAction(Action.BUILD);
        helper.assertTrue(ToolItem.held(player).mode(player).equals("paste"), "Copy did not open Paste");
        var paste = offerMallet(TARGET);
        helper.assertTrue(paste.creative() && paste.message().isEmpty(), "Creative paste was blocked: " + paste);
        malletAction(Action.ANCHOR);
        malletAction(Action.BUILD);
        helper.assertBlockPresent(Blocks.BRICKS, TARGET.south());
        count(Items.BRICKS, 0);
        replay("undo", true);
        helper.assertBlockPresent(Blocks.AIR, TARGET.south());
        count(Items.BRICKS, 0);
        helper.setBlock(TARGET, Blocks.STONE);
        assertSurvival();
    }

    private void paintAndReplay() {
        var creative = equip("creative_paintbrush");
        var regular = stack("paintbrush");
        player.getInventory().setItem(RESERVE_SLOT, reserve.copy());
        var freeQuote = paintQuote();
        helper.assertTrue(freeQuote.creative() && freeQuote.message().isEmpty(), "Creative paint needed stock: " + freeQuote);
        confirm(freeQuote);
        checkPaint(Blocks.BRICKS, 2, 0);

        // Swap in the same slot between the edit and replay, with no intervening tick,
        // preview, or payment change. A refused replay must leave the same entry actionable.
        hold(regular);
        replay("undo", false);
        checkPaint(Blocks.BRICKS, 2, 0);
        hold(creative);
        replay("undo", true);
        checkPaint(Blocks.STONE, 2, 0);
        hold(regular);
        replay("redo", false);
        checkPaint(Blocks.STONE, 2, 0);
        hold(creative);
        replay("redo", true);
        checkPaint(Blocks.BRICKS, 2, 0);
        replay("undo", true);
        checkPaint(Blocks.STONE, 2, 0);

        hold(regular);
        var shortQuote = paintQuote();
        helper.assertTrue(!shortQuote.creative() && !shortQuote.message().isEmpty(), "Ordinary Paintbrush inherited free editing");
        confirm(shortQuote);
        checkPaint(Blocks.STONE, 2, 0);
        player.getInventory().setItem(STOCK_SLOT, new ItemStack(Items.BRICKS));
        BrushService.dispatch(player, new Request("cancel", 0, null, null, null));
        var paidQuote = paintQuote();
        helper.assertTrue(!paidQuote.creative() && paidQuote.message().isEmpty(), "Funded ordinary paint was blocked: " + paidQuote);
        confirm(paidQuote);
        checkPaint(Blocks.BRICKS, 2, 1);
        hold(creative);
        replay("undo", false);
        checkPaint(Blocks.BRICKS, 2, 1);
        hold(regular);
        replay("undo", true);
        checkPaint(Blocks.STONE, 3, 0);
        hold(creative);
        replay("redo", false);
        checkPaint(Blocks.STONE, 3, 0);
        hold(regular);
        replay("redo", true);
        checkPaint(Blocks.BRICKS, 2, 1);
        replay("undo", true);
        checkPaint(Blocks.STONE, 3, 0);
        assertSurvival();
    }

    private void gameModeChange() {
        equip("creative_paintbrush");
        var preview = paintQuote();
        helper.assertTrue(preview.creative() && preview.message().isEmpty(), "Expected a free Survival preview");
        BrushService.packet(player, new Request("seen", preview.id(), null, null, null));
        player.setGameMode(GameType.CREATIVE);
        helper.assertTrue(player.isCreative() && ToolItem.creativeBuilding(player), "Expected actual Creative with the same tool");
        BrushService.packet(player, new Request("confirm", preview.id(), null, null, null));
        checkPaint(Blocks.STONE, 3, 0);
        player.setGameMode(GameType.SURVIVAL);
        BrushService.dispatch(player, new Request("cancel", 0, null, null, null));
        confirm(paintQuote());
        checkPaint(Blocks.BRICKS, 3, 0);
    }

    private BrushPreview paintQuote() {
        aim(TARGET);
        ToolItem.setMode(player, "paint");
        var chosen = BrushService.dispatch(player, new Request("toggle", 0, null, helper.absolutePos(TARGET), FACE));
        var settings = BrushSettings.defaults("paint", List.of("minecraft:bricks"), 71);
        return BrushService.dispatch(player, new Request("update", chosen.id(), settings, null, null));
    }

    private void confirm(BrushPreview quote) {
        BrushService.packet(player, new Request("seen", quote.id(), null, null, null));
        BrushService.packet(player, new Request("confirm", quote.id(), null, null, null));
    }

    private void checkPaint(Block result, int bricks, int stone) {
        helper.assertBlockPresent(result, TARGET);
        count(Items.BRICKS, bricks);
        count(Items.STONE, stone);
        helper.assertTrue(ItemStack.matches(reserve, player.getInventory().getItem(RESERVE_SLOT)),
                "Paint or replay altered the named bricks");
    }

    private MalletPreview offerMallet(BlockPos target) {
        var point = aim(target);
        var preview = MalletService.offer(player, ++id, helper.absolutePos(target), FACE, List.of(), point);
        malletAction(Action.DISPLAY);
        return preview;
    }

    private void malletAction(Action action) {
        MalletService.packet(player, new Seen(id, action));
    }

    private void sculpt(BlockPos target, ChiselSettings settings) {
        aim(target);
        ChiselService.packet(player, new Sculpt(++id, helper.absolutePos(target), FACE, settings));
        ChiselService.packet(player, new Seen(id, Action.DISPLAY));
    }

    private Vec3 aim(BlockPos target) {
        var hit = helper.absolutePos(target);
        player.lookAt(Anchor.EYES, Vec3.atCenterOf(hit).relative(FACE, .5));
        var ray = ToolTarget.pick(player);
        helper.assertTrue(ray != null && ray.getBlockPos().equals(hit) && ray.getDirection() == FACE,
                "Expected an unobstructed south face at " + target);
        return ray.getLocation();
    }

    private void replay(String action, boolean succeeds) {
        int result = ToolItem.history(player, action);
        helper.assertTrue(result == (succeeds ? 1 : 0),
                action + " with " + player.getMainHandItem() + " should " + (succeeds ? "succeed" : "be refused"));
    }

    private void count(Item item, int expected) {
        int actual = player.getInventory().countItem(item);
        helper.assertTrue(actual == expected, "Expected " + expected + " " + item + ", got " + actual);
        helper.assertEntityNotPresent(BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace("item")).orElseThrow());
    }

    private void assertSurvival() {
        var abilities = player.getAbilities();
        helper.assertTrue(!player.isCreative() && !player.isSpectator() && !abilities.instabuild
                        && !abilities.mayfly && !abilities.flying && !abilities.invulnerable && abilities.mayBuild,
                "A Creative variant changed the player's Survival abilities");
    }

    private ItemStack equip(String name) {
        var stack = stack(name);
        hold(stack);
        return stack;
    }

    private void hold(ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    private static ItemStack stack(String name) {
        var id = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, name);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
    }
}
