package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.BrushMemory;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.DimensionProbe;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.client.MalletControls.ExtrudeSetting;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Two real face hits from a single viewpoint, followed by Use and Survival Undo. */
final class BoxPlaytest {
    private static final BlockPos FIRST = new BlockPos(6, 151, 6), LAST = FIRST.offset(2, 2, 2);
    private static final Block RED = PlaytestWorld.RED_WOOL, BLUE = PlaytestWorld.BLUE_WOOL, WHITE = PlaytestWorld.WHITE_WOOL;
    private static final List<Block> STOCK = List.of(RED, BLUE, WHITE, Blocks.STONE);
    private final BrushPlaytest test;
    private ItemStack original, replacement;

    BoxPlaytest(BrushPlaytest test) { this.test = test; }

    void steps() {
        test.select(0);
        test.server("stock Survival Box materials once for all four edits", p -> {
            var level = PlaytestWorld.level(p);
            level.setBlockAndUpdate(new BlockPos(12, 150, 1), Blocks.STONE.defaultBlockState());
            PlaytestWorld.teleport(p, level, 12.5, 151, 1.5, 0);
            var bag = p.getInventory();
            bag.clearContent();
            bag.setItem(0, tool("mallet"));
            var brush = tool("paintbrush");
            DimensionProbe.savePreset(brush, BrushSettings.defaults("paint", List.of("minecraft:red_wool"), 71));
            DimensionProbe.savePreset(brush, new BrushSettings("texture", "vertical",
                    List.of("minecraft:blue_wool", "minecraft:red_wool", "minecraft:white_wool"),
                    false, 100, 3, 4, 71, BrushSettings.Tuning.DEFAULT));
            bag.setItem(1, brush);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(RED, 32));
            for (int i = 1; i < STOCK.size(); i++) bag.setItem(i + 8, new ItemStack(STOCK.get(i), 32));
            p.inventoryMenu.broadcastChanges();
            return true;
        });
        test.client("arrive at the Box platform", mc -> screen(mc) == null
                && Math.abs(mc.player.getY() - 151) < .01 && mc.player.getOffhandItem().getCount() == 32);
        for (String mode : List.of("outline", "extrude", "paint", "texture")) run(new Scene(mode));
        test.server("Block & Brush Box complete", p -> balanced(p, Map.of()));
    }

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("block_and_brush:" + name)).orElseThrow());
    }

    /** Independent 3x3x3 layouts. The same stone sentinel touches the box just beyond its west edge. */
    private static final class Scene {
        final String mode;
        final boolean outline, extrude, brush;
        final Map<BlockPos, Block> before = new LinkedHashMap<>(), changes = new LinkedHashMap<>();
        final Map<Block, Integer> cost = new LinkedHashMap<>();

        Scene(String mode) {
            this.mode = mode;
            outline = mode.equals("outline");
            extrude = mode.equals("extrude");
            brush = !outline && !extrude;
            before.put(FIRST.west(), Blocks.STONE);
            if (outline) {
                before.put(FIRST.below(), Blocks.STONE);
                before.put(LAST.south(), Blocks.STONE);
            }
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
                var p = FIRST.offset(x, y, z);
                if (outline) {
                    // All eight corners and the midpoint of each of the twelve edges.
                    if ((x != 1 && y != 1) || (x != 1 && z != 1) || (y != 1 && z != 1)) changes.put(p, RED);
                } else if (extrude) {
                    // Three stepped fronts. The isolated back layer behind x=0 must not fill its gap.
                    if (z == x || z == 2) before.put(p, Blocks.STONE);
                    if (z == x) changes.put(p.north(), Blocks.STONE);
                } else {
                    before.put(p, Blocks.STONE);
                    if (mode.equals("paint")) changes.put(p, RED);
                    if (mode.equals("texture")) changes.put(p, List.of(BLUE, RED, WHITE).get(y));
                }
            }
            changes.forEach((p, block) -> {
                cost.merge(block, 1, Integer::sum);
                if (before.containsKey(p)) cost.merge(before.get(p), -1, Integer::sum);
            });
        }

        boolean matches(Level level, boolean applied) {
            for (var pos : volume()) {
                var state = level.getBlockState(pos);
                Block expected = before.getOrDefault(pos, Blocks.AIR);
                if (applied) expected = changes.getOrDefault(pos, expected);
                if (!matchesBlock(state, expected)) return false;
            }
            return true;
        }

        void verify(Map<Point, String> plan, Map<String, Integer> costs) {
            require(plan.size() == changes.size() && costs.size() == cost.size(), mode + " wrong Box plan " + plan + costs);
            cost.forEach((block, count) -> require(count.equals(costs.get(BuiltInRegistries.BLOCK.getKey(block).toString())),
                    mode + " wrong Box cost " + costs));
            changes.forEach((pos, block) -> {
                var point = new Point(pos.getX(), pos.getY(), pos.getZ());
                require(plan.containsKey(point) && matchesBlock(WorkshopStates.decode(plan.get(point)), block),
                        mode + " wrong preview at " + pos + ": " + plan.get(point));
            });
        }
    }

    private static Iterable<BlockPos> volume() {
        return BlockPos.betweenClosed(FIRST.offset(-1, -1, -1), LAST.offset(1, 1, 1));
    }

    private static boolean matchesBlock(BlockState state, Block block) {
        return state != null && state.is(block);
    }

    private static boolean balanced(ServerPlayer p, Map<Block, Integer> cost) {
        require(!p.isCreative() && p.getAbilities().mayBuild, "Expected Survival");
        for (var block : STOCK) {
            int count = p.getInventory().countItem(block.asItem());
            require(count == 32 - cost.getOrDefault(block, 0), "Wrong Box inventory for " + block + ": " + count);
        }
        return true;
    }

    private void run(Scene scene) {
        var mode = scene.mode;
        String toolName = scene.brush ? "paintbrush" : "mallet";
        if (mode.equals("paint")) test.select(1);
        test.server("prepare " + mode + " Box and adjacent sentinel", p -> {
            for (var pos : volume())
                p.level().setBlockAndUpdate(pos, scene.before.getOrDefault(pos, Blocks.AIR).defaultBlockState());
            return balanced(p, Map.of());
        });
        test.client("choose " + mode + " on the held " + toolName, mc -> {
            if (!scene.matches(mc.level, false) || !mc.player.getMainHandItem().is(tool(toolName).getItem())) return false;
            MalletWheelInput.send(mc, "mallet mode " + mode);
            return true;
        });
        test.feedback(toolName + " · " + mode);
        if (scene.outline) {
            test.client("Outline starts in Air. Middle-click for Path", mc -> {
                if (!WorkshopTarget.canSwitchSelection() || !WorkshopTarget.selectionLabel().equals("selection_air"))
                    return false;
                KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
                return true;
            });
        }
        test.client(mode + " middle-click from default selection", mc -> {
            if (!WorkshopTarget.canSwitchSelection()
                    || scene.outline && !WorkshopTarget.selectionLabel().equals("selection_path")) return false;
            require(!WorkshopTarget.boxSelection(), mode + " already in Box");
            KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
            return true;
        });
        test.client(mode + " switched to Box", mc -> WorkshopTarget.boxSelection() && WorkshopTarget.canSwitchSelection());
        if (mode.equals("paint")) interrupt(scene);
        attack(scene, scene.outline ? FIRST.below() : FIRST, scene.outline ? Direction.UP : Direction.NORTH, true);
        test.client(mode + " acquired the first corner", mc -> scene.brush ? FIRST.equals(BrushClient.boxStart())
                : WorkshopTarget.previewReady() && WorkshopTarget.preview().vertices().equals(List.of(FIRST)));
        attack(scene, scene.outline ? LAST.south() : LAST, scene.outline ? Direction.NORTH : Direction.EAST, false);
        if (scene.extrude) {
            test.client("fresh Obstacle Extrude locks nine cells and hides Distance", mc -> {
                if (!WorkshopTarget.previewReady() || WorkshopTarget.preview().selected().isEmpty()) return false;
                var ghost = WorkshopTarget.preview();
                var cycle = WorkshopTarget.extrusion();
                var selected = Set.copyOf(ghost.selected());
                require(selected.size() == 9 && scene.changes.keySet().stream().allMatch(p -> selected.contains(p.south()))
                        && ghost.height() == 0, "Wrong Extrude selection " + selected);
                require(ghost.stop() == ExtrudeStop.OBSTACLE && cycle != null && cycle.stop() == ExtrudeStop.OBSTACLE
                        && cycle.active() == ExtrudeSetting.STOP && !cycle.options().contains(ExtrudeSetting.DISTANCE),
                        "Expected Obstacle on the active Stop control without Distance");
                return ReachPlaytest.scroll(mc, -1, 0);
            });
            test.client("Manual restores Distance and middle-click cycles to it", mc -> {
                if (!WorkshopTarget.previewReady() || WorkshopTarget.preview().stop() != ExtrudeStop.MANUAL) return false;
                var cycle = WorkshopTarget.extrusion();
                require(cycle != null && cycle.active() == ExtrudeSetting.STOP
                        && cycle.options().contains(ExtrudeSetting.DISTANCE), "Expected Distance under Manual");
                KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
                KeyMapping.click(mc.options.keyPickItem.getDefaultKey());
                return true;
            });
            test.client("scroll Manual Distance down one notch", mc -> {
                var cycle = WorkshopTarget.extrusion();
                if (cycle == null || cycle.active() != ExtrudeSetting.DISTANCE) return false;
                return ReachPlaytest.scroll(mc, -1, 0);
            });
        }
        if (scene.brush) {
            long[] sampled = {0};
            test.client(mode + " load the complete saved treatment on the sampled Box", mc -> {
                var selection = BrushClient.selection();
                if (selection == null || BrushClient.busySelecting()) return false;
                require(selection.settings().wheelMode().equals(mode) && WorkshopTarget.selectedCount() == 27
                        && selection.source().equals("minecraft:stone"), "Wrong initial Box " + selection);
                sampled[0] = selection.id();
                var preset = BrushMemory.mixes(mc.player.getMainHandItem()).stream()
                        .filter(entry -> entry.wheelMode().equals(mode)).findFirst().orElseThrow();
                BrushNetwork.send("load", sampled[0], preset);
                return true;
            });
            test.client(mode + " receive the loaded Box", mc -> BrushClient.selection() != null
                    && BrushClient.selection().id() > sampled[0]);
        }
        test.client(mode + " rendered the expected Box preview", mc -> preview(scene));
        test.server(mode + " preview spent nothing and changed no cells", p -> {
            require(scene.matches(p.level(), false), mode + " edited before Use");
            return balanced(p, Map.of());
        });
        test.client(mode + " right-click the rendered Box", mc -> {
            if (!preview(scene)) return false;
            KeyMapping.click(mc.options.keyUse.getDefaultKey());
            return true;
        });
        test.server(mode + " Box applied exactly once with correct Survival stock", p ->
                scene.matches(p.level(), true) && balanced(p, scene.cost));
        test.client(mode + " Box released the selection and synced the edit before Undo", mc -> {
            if (!scene.matches(mc.level, true) || !WorkshopTarget.canSwitchSelection() || BrushTerrain.current() != null)
                return false;
            MalletWheelInput.send(mc, "mallet undo");
            return true;
        });
        test.feedback("undo · OK");
        test.server(mode + " Box Undo restored every cell and material", p -> {
            require(scene.matches(p.level(), false), mode + " Undo left a changed cell");
            return balanced(p, Map.of());
        });
        test.client(mode + " Box Undo synced to the client", mc -> scene.matches(mc.level, false));
    }

    private static boolean preview(Scene scene) {
        if (!WorkshopTarget.boxSelection()) return false;
        if (scene.brush) {
            var selection = BrushClient.selection();
            if (selection == null) return false;
            require(selection.settings().wheelMode().equals(scene.mode)
                    && selection.face() == Direction.NORTH && selection.label().equals("Box · 27 blocks")
                    && WorkshopTarget.selectedCount() == 27 && selection.message().isBlank(),
                    scene.mode + " wrong brush Box " + selection);
            if (!BrushClient.ready()) return false;
            scene.verify(selection.blocks(), selection.costs());
            var terrain = BrushTerrain.current();
            require(terrain != null && terrain.size() == scene.changes.size(), "Missing Box terrain");
            scene.changes.forEach((pos, block) ->
                    require(matchesBlock(terrain.get(pos.asLong()), block), "Wrong Box terrain at " + pos));
        } else {
            if (!WorkshopTarget.previewReady()) return false;
            var ghost = WorkshopTarget.preview();
            if (scene.outline ? !WorkshopTarget.adjusting() : ghost.height() == 0) return false;
            require(ghost.mode().equals(scene.outline ? "line" : "extrude") && ghost.message().isBlank()
                    && ghost.blocked().isEmpty(), "Unexpected Mallet Box " + ghost);
            scene.verify(ghost.placements(), ghost.costs());
        }
        return true;
    }

    private void attack(Scene scene, BlockPos pos, Direction face, boolean first) {
        test.client("aim at " + pos + " " + face, mc -> {
            var eye = mc.player.getEyePosition();
            double x = pos.getX() + .5 + .5 * face.getStepX() - eye.x;
            double y = pos.getY() + .5 + .5 * face.getStepY() - eye.y;
            double z = pos.getZ() + .5 + .5 * face.getStepZ() - eye.z;
            mc.player.setYRot((float) -Math.toDegrees(Math.atan2(x, z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(y, Math.hypot(x, z))));
            return true;
        });
        test.server("server ray reaches " + pos + " " + face, p -> aimed(p, pos, face));
        test.client(scene.mode + " left-click " + pos + " " + face, mc -> {
            if (screen(mc) != null || !aimed(mc.player, pos, face) || !WorkshopTarget.boxSelection()) return false;
            if (!scene.brush) {
                if (!WorkshopTarget.previewReady()) return false;
                var preview = WorkshopTarget.preview();
                if (preview.vertices().isEmpty() != first) return false;
                if (!first && (scene.outline ? preview.placements().size() != 20 : preview.candidate().size() != 9))
                    return false;
            }
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
            return true;
        });
    }

    private static boolean aimed(Player player, BlockPos pos, Direction face) {
        var hit = ToolTarget.pick(player);
        return hit != null && hit.getBlockPos().equals(pos) && hit.getDirection() == face;
    }

    private void interrupt(Scene scene) {
        var other = FIRST.above();
        attack(scene, other, Direction.NORTH, true);
        test.client("replace the brush in its slot with a Box corner pending", mc -> {
            if (!other.equals(BrushClient.boxStart())) return false;
            original = mc.player.getMainHandItem();
            replacement = original.copy();
            mc.player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
            return true;
        });
        test.client("same-slot replacement retired the old Box before any new input", mc -> {
            require(mc.player.getMainHandItem() == replacement && PlaytestInput.slot(mc.player) == 1
                    && aimed(mc.player, other, Direction.NORTH) && WorkshopTarget.boxSelection()
                    && BrushClient.boxStart() == null && BrushClient.selection() == null && BrushTerrain.current() == null,
                    "Pending corner survived replacement or the test changed aim or tool");
            mc.player.setItemInHand(InteractionHand.MAIN_HAND, original);
            return true;
        });
        test.server("interrupted Box left all cells and inventory intact", p -> {
            require(scene.matches(p.level(), false), "Interrupted corner changed the wall");
            return balanced(p, Map.of());
        });
    }
}
