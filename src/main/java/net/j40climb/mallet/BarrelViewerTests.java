package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.edit.Engine;
import net.j40climb.mallet.edit.Journal;
import net.j40climb.mallet.edit.Plan;
import net.j40climb.mallet.storage.PlayerMaterials;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
//? if >=26.1 {
import net.minecraft.world.inventory.ContainerInput;
//?} else {
/*import net.minecraft.world.inventory.ClickType;
*///?}
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Two live server menus must keep sharing the original holder across failed Undo. */
final class BarrelViewerTests implements Engine.Store {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private final GameTestHelper helper;
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer editor, guest;
    private final ItemStack left = named("Left", 3), right = named("Right", 7);
    private final IllegalStateException failure = new IllegalStateException("Injected Undo save failure");
    private Journal journal = new Journal();
    private final Engine engine = new Engine(this);
    private boolean rejectSave;
    private BarrelBlockEntity original;
    private ChestMenu a, b;

    static void run(GameTestHelper helper) {
        var first = SurvivalPlayer.join(helper, "barrel-editor", CENTER.south(2));
        try {
            var second = SurvivalPlayer.join(helper, "barrel-guest", CENTER.north(2));
            try {
                var test = new BarrelViewerTests(helper, first.player(), second.player());
                test.interruptUndo();
                helper.runAfterDelay(1, () -> {
                    try (first; second) {
                        test.recover();
                        helper.succeed();
                    }
                });
            } catch (RuntimeException | Error e) {
                second.close();
                throw e;
            }
        } catch (RuntimeException | Error e) {
            first.close();
            throw e;
        }
    }

    private BarrelViewerTests(GameTestHelper helper, ServerPlayer editor, ServerPlayer guest) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.pos = helper.absolutePos(CENTER);
        this.editor = editor;
        this.guest = guest;
    }

    private static ItemStack named(String name, int count) {
        var stack = new ItemStack(Items.DIAMOND, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    @Override public Journal load() { return journal; }

    @Override public void save(Journal next) {
        if (rejectSave) {
            checkSpill("inside failed save");
            rejectSave = false;
            throw failure;
        }
        journal = next;
    }

    private void interruptUndo() {
        editor.setGameMode(GameType.CREATIVE);
        helper.assertTrue(editor.isCreative() && !guest.isCreative() && !editor.getUUID().equals(guest.getUUID()),
                "Expected distinct Creative editor and Survival guest");
        var cell = new Plan.Point(pos.getX(), pos.getY(), pos.getZ());
        var change = new Plan.Change(cell, Plan.EMPTY, new Plan.Cell("minecraft:barrel", null));
        engine.apply(editor.getUUID(), true, new BuildService.World(level, editor), PlayerMaterials.resolve(editor),
                new Plan("texture", List.of(change)));
        original = (BarrelBlockEntity) level.getBlockEntity(pos);
        original.setItem(0, left.copy());
        original.setItem(26, right.copy());
        a = open(editor);
        b = open(guest);
        checkLive("before Undo", true, false);
        var before = journal;
        rejectSave = true;
        try {
            undo();
            throw new AssertionError("Undo skipped the injected journal failure");
        } catch (IllegalStateException e) {
            if (e != failure || e.getSuppressed().length != 0) throw e;
        }
        helper.assertTrue(!rejectSave && journal == before, "Failed Undo advanced history or skipped save");
        checkLive("immediately after rollback", true, false);
    }

    private void undo() {
        engine.replay(editor.getUUID(), true, new BuildService.World(level, editor), PlayerMaterials.resolve(editor), false);
    }

    private void recover() {
        // Do not reopen, refresh, or repopulate either menu before these checks.
        checkLive("next tick", true, false);
        roundTrip(true);
        editor.closeContainer();
        helper.assertTrue(editor.containerMenu == editor.inventoryMenu, "Editor did not close");
        checkLive("after editor closed", false, false);
        roundTrip(false);
        guest.closeContainer();
        helper.assertTrue(guest.containerMenu == guest.inventoryMenu
                        && !level.getBlockState(pos).getValue(BlockStateProperties.OPEN),
                "Last viewer did not close the barrel");
        checkInventories("after both closed");
        var oldA = a;
        var oldB = b;
        a = open(editor);
        b = open(guest);
        helper.assertTrue(a != oldA && b != oldB, "Expected new menus on reopen");
        checkLive("after both reopened", true, false);
        undo();
        checkSpill("after successful retry");
        editor.closeContainer();
        guest.closeContainer();
        checkInventories("after closing invalid menus");
        checkDrops("after closing invalid menus");
    }

    private ChestMenu open(ServerPlayer player) {
        player.openMenu(level.getBlockState(pos).getMenuProvider(level, pos));
        helper.assertTrue(player.containerMenu instanceof ChestMenu, "Barrel menu did not open");
        return (ChestMenu) player.containerMenu;
    }

    private void roundTrip(boolean both) {
        click();
        checkLive("guest picked up Left", both, true);
        click();
        checkLive("guest returned Left", both, false);
    }

    private void click() {
        //? if >=26.1 {
        b.clicked(0, 0, ContainerInput.PICKUP, guest);
        //?} else {
        /*b.clicked(0, 0, ClickType.PICKUP, guest);
        *///?}
    }

    private void checkLive(String step, boolean both, boolean carried) {
        helper.assertTrue(level.getBlockEntity(pos) == original && !original.isRemoved(),
                "Replaced or detached original barrel " + step);
        helper.assertTrue(level.getBlockState(pos).getValue(BlockStateProperties.OPEN), "Barrel closed " + step);
        helper.assertTrue(a != b && (!both || editor.containerMenu == a && a.stillValid(editor))
                        && guest.containerMenu == b && b.stillValid(guest),
                "Original menus not usable " + step);
        helper.assertTrue(a.getContainer() == original && b.getContainer() == original,
                "Viewer detached from live holder " + step);
        helper.assertTrue(a.getCarried().isEmpty() && ItemStack.matches(carried ? left : ItemStack.EMPTY, b.getCarried()),
                "Wrong viewer cursor " + step);
        for (int i = 0; i < 27; i++) {
            var expected = i == 0 && !carried ? left : i == 26 ? right : ItemStack.EMPTY;
            helper.assertTrue(ItemStack.matches(expected, original.getItem(i))
                            && ItemStack.matches(expected, a.getSlot(i).getItem())
                            && ItemStack.matches(expected, b.getSlot(i).getItem()),
                    "Barrel and viewer slots disagree at " + i + " " + step);
        }
        checkInventories(step);
        helper.assertTrue(drops().isEmpty(), "Unexpected ground copy " + step);
    }

    private void checkInventories(String step) {
        for (var player : List.of(editor, guest)) {
            helper.assertTrue(level.getServer().getPlayerList().getPlayer(player.getUUID()) == player,
                    "Lost connected viewer " + step);
            helper.assertTrue(player.getInventory().isEmpty() && player.inventoryMenu.getCarried().isEmpty(),
                    "Unexpected inventory or cursor copy for " + player.getName().getString() + " " + step);
        }
    }

    private List<ItemEntity> drops() {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3));
    }

    private void checkSpill(String step) {
        helper.assertTrue(level.getBlockState(pos).isAir() && level.getBlockEntity(pos) == null,
                "Undo did not remove the barrel " + step);
        helper.assertTrue(editor.containerMenu == a && guest.containerMenu == b
                        && !a.stillValid(editor) && !b.stillValid(guest), "Expected two invalidated menus " + step);
        helper.assertTrue(original.isEmpty() && a.getCarried().isEmpty() && b.getCarried().isEmpty(),
                "Detached holder or cursor retained contents " + step);
        for (int i = 0; i < 27; i++) {
            helper.assertTrue(a.getSlot(i).getItem().isEmpty() && b.getSlot(i).getItem().isEmpty(),
                    "Detached slot " + i + " retained contents " + step);
        }
        checkInventories(step);
        checkDrops(step);
    }

    private void checkDrops(String step) {
        var drops = drops();
        helper.assertTrue(drops.size() == 2 && drops.stream().anyMatch(d -> ItemStack.matches(left, d.getItem()))
                        && drops.stream().anyMatch(d -> ItemStack.matches(right, d.getItem())),
                "Expected exactly one of each named stack on the ground " + step);
    }
}
