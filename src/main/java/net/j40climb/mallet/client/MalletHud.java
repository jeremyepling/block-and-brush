package net.j40climb.mallet.client;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Aiming never opens a screen. Keep the crosshair, hotbar and vanilla action bar clear. */
final class MalletHud {
    static final Identifier ID = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet_preview");
    private static final int LEFT = 12, RIGHT = 210, HALF = 112;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffb5b7ba, WARNING = 0xffff9991;
    private static final int CONTROL_ROW = 15, DIVIDER = 6;
    private static final Map<String, ItemStack> ITEMS = new HashMap<>();
    private static Map<String, Integer> lastCosts, lastStock;
    private static HudSupplies supplies;
    private static List<String> palette;
    private static SwatchFace swatches;
    private static final Map<Roof.Style, List<String>> ROOF_ICONS = Map.of(
            Roof.Style.GABLE, List.of("     #", "    ###", "   #####", "  #######", " #########", "###########"),
            Roof.Style.HIP, List.of("   #####", "  ##.####", " ##.####.#", "##.####.###", "###########", ""),
            Roof.Style.CONE, List.of("     #", "    ###", "    ###", "   #####", "  #######", "   #####"),
            Roof.Style.SHED, List.of("         ##", "       ####", "     ######", "   ########", " ##########", "###########"),
            Roof.Style.FLAT, List.of("", "", "", "##       ##", "###########", "###########"));

    private static ItemStack item(String id) {
        return ITEMS.computeIfAbsent(id, key -> {
            //? if >=26.1 {
            return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(key)));
            //?} else {
            /*return new ItemStack(BuiltInRegistries.ITEM.get(Identifier.parse(key)));
            *///?}
        });
    }

    private static String label(String key, Object... args) {
        return Component.translatable("mallet.builders_workshop." + key, args).getString();
    }

    private static String mode(String key) {
        return Component.translatable("wheel.builders_workshop." + key).getString();
    }

    //? if <26.4 {
    static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
    //?} else {
    /*static void draw(GuiGraphicsExtractor g) {
    *///?}
        var p = WorkshopTarget.visualPreview();
        boolean adjusting = WorkshopTarget.adjusting();
        boolean brush = WorkshopTarget.brushTargeting();

        var mc = Minecraft.getInstance();
        //? if <26.3 {
        if (mc.options.hideGui) return;
        //?} else {
        /*if (mc.gui.hud.isHidden()) return;
        *///?}
        if (ArchitectsCamera.active() || ArchitectsCamera.holdingCamera(mc)) {
            if (MalletWheelInput.screen(mc) == null) camera(g, mc);
            return;
        }
        var measure = WorkshopTarget.measure();
        if (p == null && !adjusting && !brush && measure.equals(MalletMeasure.NONE)) return;
        var attack = mc.options.keyAttack;
        var use = mc.options.keyUse;
        if (brush || p != null && p.chisel() != null) {
            // Keep the panels clear of the crosshair and hotbar at high GUI scales.
            float scale = Math.min(1f, Math.min((g.guiWidth() / 2f - 8) / (RIGHT + 6),
                    (g.guiHeight() - 48) / (brush ? 256f : 288f)));
            if (scale < 1f) RadialButton.push(g, 0, 0, scale);
            if (brush) brush(g, mc);
            else chisel(g, mc, p);
            if (scale < 1f) RadialButton.pop(g);
            return;
        }
        String toggle = adjusting ? "release" : "anchor";
        if (p == null) {
            if (adjusting) {
                // Keep release visible while waiting for the adjusted preview.
                g.fill(6, 6, RIGHT + 6, 25, 0xdc18191b);
                control(g, mc.font, attack, toggle, 11, TEXT);
            }
            if (!measure.equals(MalletMeasure.NONE)) measuring(g, mc.font, adjusting ? 29 : 6, measure);
            return;
        }
        var font = mc.font;
        boolean breaking = p.mode().equals("break");
        boolean movingBox = p.mode().equals("move");

        boolean line = p.shape().equals("line");
        boolean circle = p.shape().equals("circle");
        boolean surfaceMode = net.j40climb.mallet.Tool.usesSurface(p.shape());
        boolean placingRoof = p.mode().equals("roof");
        Roof roof = p.roof();
        boolean cone = roof != null && roof.style() == Roof.Style.CONE;
        boolean selected = surfaceMode && !p.selected().isEmpty();
        boolean switchAxis = movingBox && adjusting || selected;
        int points = p.vertices().size();
        boolean drawing = line && points > 0;
        if (line) toggle = drawing ? "add_point" : "start_line";
        if (surfaceMode) toggle = selected ? "add_selection" : "select_group";
        if (circle) toggle = adjusting ? "move_center" : "set_center";
        if (breaking || movingBox || placingRoof)
            toggle = MalletHudState.cornerAction(adjusting, points);
        boolean adjustable = roof == null && !placingRoof && MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && (adjustable || roof != null);
        if (edit && roof != null && !adjusting) toggle = "edit_roof";
        boolean moving = adjusting && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = roof == null && (p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0);
        boolean ready = p.message().isBlank();
        boolean unchanged = (edit || movingBox) && p.message().equals("Nothing to change");
        var impact = MalletImpact.of(p.mode(), p.footprint().size(), p.placements().size(),
                p.removed().size(), p.blocked().size(), p.message());
        var warning = warningLines(font, unchanged || impact.skipped() > 0 ? "" : p.message());
        boolean coneHint = placingRoof && cone && adjusting;
        var hud = MalletHudState.of(p.mode(), adjusting, points, p.selected().size(), p.height(),
                adjustable || roof != null, ready, offset);
        boolean modifiers = hud.cycle() && adjustable && (!moving || edit);
        boolean scrollAction = !hud.cycle() && !hud.scroll().isEmpty();
        var settings = hud.cycle() ? malletSettings(p, depth) : Settings.NONE;
        int controlHeight = CONTROL_ROW * (2 + (hud.cycle() || switchAxis ? 1 : 0) + (scrollAction ? 1 : 0)
                + (modifiers ? 1 : 0) + (coneHint ? 1 : 0));
        var motion = WorkshopTarget.motionAxis();
        String stage = hud.stage().equals("moving")
                ? label("moving", (motion != null ? motion : p.facing().getAxis()).name())
                : selected && motion != null ? label("selected_axis", motion.name()) : label(hud.stage());
        String title = roof != null && !hud.cycle() ? roofStyle(roof)
                : line ? label(points == 1 ? "one_point" : "points", points)
                : selected || hud.cornerBox() ? label("selected", breaking ? p.removed().size() : p.selected().size()) : "";
        String detail = roof != null || adjustable ? p.width() + "×" + (depth ? p.length() : p.height())
                : hud.cornerBox() ? p.width() + "×" + p.height() + "×" + p.length()
                : drawing && p.length() > 0 ? label(p.length() == 1 ? "one_segment_block" : "segment_blocks", p.length())
                : circle ? label("radius") + " " + p.width()
                : p.mode().equals("fill") ? (p.extension().isEmpty() ? "" : label("open_columns",p.extension().size()))
                : surfaceMode ? label("distance") + " " + signed(p.height()) : "";
        if (adjustable && p.rise() > 0) detail += "  " + label("rise") + " " + p.rise();
        boolean summary = !title.isEmpty() || !detail.isEmpty();
        int stateHeight = (summary ? 12 : 0) + settings.height() + (roof != null && !hud.cycle() ? 12 : 0)
                + (offset ? 12 : 0) + warning.size() * 12;
        int height = controlHeight + (stateHeight > 0 ? DIVIDER + stateHeight : 0);
        boolean showResources = (!(breaking || movingBox) || hud.cornerBox()) && impact.visible(p.creative());
        int replaced = p.moveReplacements().size();
        int bottom = 6 + 18 + height;
        if (!measure.equals(MalletMeasure.NONE)) bottom += 21 + measureHeight(measure);
        if (showResources) bottom += 21 + resourceHeight(impact, replaced, p.creative(), p.costs(), p.stock());
        float scale = Math.min(1f, Math.min((g.guiWidth() / 2f - 8) / (RIGHT + 6), (g.guiHeight() - 48f) / bottom));
        if (scale < 1f) RadialButton.push(g, 0, 0, scale);
        String modeName = mode(edit && roof != null ? "roof" : p.mode());
        int y = section(g, font, 6, modeName, status(stage, hud.cancel()), height);
        control(g, font, attack, toggle, y, TEXT);
        control(g, font, use, hud.use(), y + CONTROL_ROW, hud.enabled() ? TEXT : QUIET);
        y += 2 * CONTROL_ROW;
        if (hud.cycle()) {
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey());
            y += CONTROL_ROW;
        } else if (switchAxis) {
            control(g, font, mc.options.keyPickItem, "switch_move_axis", y, TEXT, WorkshopTarget.axisKey());
            y += CONTROL_ROW;
        }
        if (scrollAction) {
            mouse(g, LEFT, y - 1, 1);
            text(g, font, label(hud.scroll()), LEFT + 12, y, RIGHT - LEFT - 12, TEXT);
            y += CONTROL_ROW;
        }
        String modifier = "";
        if (modifiers) {
            String active = WorkshopTarget.activeAxis(p.shape());
            if (moving) {
                choice(g, font, LEFT, y, "Ctrl", label("sideways"), active.equals("right"));
                choice(g, font, HALF, y, "Alt", label("vertical"), active.equals("up"));
            } else {
                choice(g, font, LEFT, y, "Ctrl", label("preset"), active.equals("preset"));
                if (p.shape().equals("roof"))
                    choice(g, font, HALF, y, "Alt", label("rise"), active.equals("rise"));
                if (active.equals("preset")) modifier = label("preset") + " " + detail;
                if (active.equals("rise")) modifier = label("rise") + " " + p.rise();
            }
            y += CONTROL_ROW;
        }
        if (coneHint) {
            text(g, font, label("roof_cone_hint"), LEFT, y, RIGHT - LEFT, QUIET);
            y += CONTROL_ROW;
        }

        if (stateHeight > 0) y = divider(g, y);
        if (summary) {
            int titleX = LEFT;
            if (roof != null) {
                roofIcon(g, roof.style(), LEFT, y + 1, WheelPalette.HONEY);
                titleX += 15;
            }
            text(g, font, title, titleX, y, RIGHT - titleX - font.width(detail) - 4, TEXT);
            text(g, font, detail, title.isEmpty() ? titleX : RIGHT - font.width(detail), y, RIGHT - titleX, TEXT);
            y += 12;
        }
        y = settings.draw(g, font, y, modifier);
        if (roof != null && !hud.cycle()) {
            String amounts = label("rise") + " " + roof.rise() + "  ·  "
                    + label("overhang") + " " + roof.overhang() + "  ·  "
                    + label("elevation") + " " + signed(roof.elevation());
            text(g, font, amounts, LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (offset) {
            String xyz = movingBox ? "X " + signed(p.moveX()) + "  Y " + signed(p.moveY()) + "  Z " + signed(p.moveZ())
                    : "X " + p.moveX() + "  Y " + p.moveY() + "  Z " + p.moveZ();
            text(g, font, label("offset", xyz), LEFT, y, RIGHT - LEFT, TEXT);
            y += 12;
        }
        y = warning(g, font, warning, y);

        if (!measure.equals(MalletMeasure.NONE)) y = measuring(g, font, y + 4, measure);
        if (showResources) {
            String status = unchanged || !ready ? "no_change" : !hud.enabled() ? "pending_cost" : "no_cost";
            resources(g, font, y, changes(impact), impact, replaced, p.creative(), p.costs(), p.stock(), status);
        }
        if (scale < 1f) RadialButton.pop(g);
    }

    private static int measureHeight(MalletMeasure measure) {
        return (measure.height() == null ? 0 : 12) + (measure.runs().isEmpty() ? 0 : 12);
    }

    private static String measured(int blocks) {
        return label(blocks % 2 == 0 ? "measure_even" : "measure_odd", blocks);
    }

    private static int measuring(GuiGraphicsExtractor g, Font font, int top, MalletMeasure measure) {
        int y = section(g, font, top, label("measuring"), "", measureHeight(measure));
        var height = measure.height();
        if (height != null) {
            String value = measured(height.min());
            if (height.max() != height.min()) value += " – " + measured(height.max());
            int x = RIGHT - font.width(value);
            text(g, font, label("total_height"), LEFT, y, x - LEFT - 4, QUIET);
            text(g, font, value, x, y, RIGHT - LEFT, TEXT);
            y += 12;
        }
        if (!measure.runs().isEmpty()) {
            int width = (RIGHT - LEFT) / measure.runs().size();
            int x = LEFT;
            for (var run : measure.runs()) {
                text(g, font, run.axis().name(), x, y, 10, QUIET);
                text(g, font, measured(run.length()), x + 10, y, width - 12, TEXT);
                x += width;
            }
            y += 12;
        }
        return y;
    }

    private static String chiselOption(ChiselSettings settings, String axis) {
        String value = settings.value(axis);
        if (Character.isLetter(value.charAt(0))) value = label("chisel_" + value.toLowerCase(Locale.ROOT));
        return switch (axis) {
            case "subtract", "hollow", "mix" -> value;
            case "width", "height", "depth", "rotation" -> label(axis) + " " + value;
            default -> label("chisel_" + axis) + " " + value;
        };
    }

    private static void camera(GuiGraphicsExtractor g, Minecraft mc) {
        var font = mc.font;
        boolean active = ArchitectsCamera.active(), flying = ArchitectsCamera.flying();
        var wheel = ArchitectsCamera.wheel();
        var cycle = ArchitectsCamera.cycleKey();
        float scale = Math.min(1f, (g.guiWidth() / 2f - 8) / (RIGHT + 6));
        if (scale < 1f) RadialButton.push(g, 0, 0, scale);
        if (!ArchitectsCamera.ready() || wheel == null || cycle == null) {
            int y = section(g, font, 6, label("camera"), "", 12);
            text(g, font, label("camera_locked"), LEFT, y, RIGHT - LEFT, WARNING);
        } else {
            String status = active ? label(flying ? "cancel" : "camera_exit") : "";
            int y = section(g, font, 6, label("camera"), status, CONTROL_ROW * (active ? 4 : 3));
            if (flying) {
                control(g, font, mc.options.keyUse, "camera_save", y, TEXT);
                String move = label("camera_fly", mc.options.keyJump.getTranslatedKeyMessage(),
                        mc.options.keyShift.getTranslatedKeyMessage());
                text(g, font, move, LEFT, y + CONTROL_ROW, RIGHT - LEFT, TEXT);
                text(g, font, label("camera_speed"), LEFT, y + 2 * CONTROL_ROW, RIGHT - LEFT, QUIET);
                y += 3 * CONTROL_ROW;
            } else {
                control(g, font, mc.options.keyAttack, active ? "camera_edit" : "camera_enter", y, TEXT);
                if (active) {
                    y += CONTROL_ROW;
                    control(g, font, mc.options.keyScreenshot, "camera_shot", y, TEXT);
                }
                control(g, font, cycle, "camera_cycle", y + CONTROL_ROW, TEXT);
                y += 2 * CONTROL_ROW;
            }
            control(g, font, wheel, flying ? "camera_lens" : "camera_wheel", y, TEXT);
            var pose = ArchitectsCamera.currentPose();
            int id = ArchitectsCamera.selected();
            String lens = mode(ArchitectsCamera.grayscaleVisible() ? "camera_grayscale" : "camera_clear");
            String name = id > 0 ? label("camera_number", id) : label("camera_new");
            y = section(g, font, y + CONTROL_ROW + 5, name, lens, pose == null ? 0 : 12);
            if (pose != null) {
                String details = label(ArchitectsCamera.grounded(pose) ? "camera_tripod" : "camera_balloon");
                if (flying) details += String.format(Locale.ROOT, "  ·  %.1f m/s", ArchitectsCamera.speed() * 10);
                text(g, font, details, LEFT, y, RIGHT - LEFT, TEXT);
            }
        }
        if (scale < 1f) RadialButton.pop(g);
    }

    private static void chisel(GuiGraphicsExtractor g, Minecraft mc, MalletPreview p) {
        var font = mc.font;
        var settings = p.chisel();
        int points = p.vertices().size();
        boolean pinned = points > 0;
        boolean ready = WorkshopTarget.previewReady() && p.message().isBlank();
        boolean path = settings.mode() == ChiselSettings.Mode.BRANCH || settings.mode() == ChiselSettings.Mode.TRAIL;
        String click = settings.mode() == ChiselSettings.Mode.FORM ? (pinned ? "move_center" : "set_center")
                : path && !pinned ? "pick_start" : "add_point";
        var options = new Settings<>(settings.axes(), pinned ? WorkshopTarget.chiselAxis() : null,
                axis -> chiselOption(settings, axis));
        var warning = warningLines(font, p.message());
        String stage = !WorkshopTarget.previewReady() ? "updating" : ready ? "ready" : pinned ? "adjusting" : "aiming";
        int height = CONTROL_ROW * (pinned ? 3 : 2) + DIVIDER + 12 + options.height() + warning.size() * 12;
        int y = section(g, font, 6, mode(p.mode()), status(label(stage), pinned), height);
        control(g, font, mc.options.keyAttack, click, y, TEXT);
        control(g, font, mc.options.keyUse, path ? "build_line" : "apply_edit", y + CONTROL_ROW, ready ? TEXT : QUIET);
        y += 2 * CONTROL_ROW;
        if (pinned) {
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey());
            y += CONTROL_ROW;
        }

        y = divider(g, y);
        text(g, font, label(points == 1 ? "one_point" : "points", points), LEFT, y, RIGHT - LEFT, TEXT);
        y = options.draw(g, font, y + 12);
        y = warning(g, font, warning, y);
        var impact = MalletImpact.of(p.mode(), p.footprint().size(), p.placements().size(),
                p.removed().size(), p.blocked().size(), p.message());
        if (!impact.visible(p.creative())) return;
        resources(g, font, y, changes(impact), impact, 0, p.creative(), p.costs(), p.stock(), warning.isEmpty() ? "no_cost" : "no_change");
    }

    private static String changes(MalletImpact impact) {
        String changes = impact.place() > 0 ? label("place_count", impact.place()) : "";
        if (impact.remove() > 0)
            changes += (changes.isEmpty() ? "" : "  /  ") + label("remove_count", impact.remove());
        return changes;
    }

    private static void brush(GuiGraphicsExtractor g, Minecraft mc) {
        var preview = BrushClient.selection();
        boolean selected = preview != null && !BrushClient.choosing();
        if (preview == null && WorkshopTarget.lines().isEmpty()) return;
        var font = mc.font;
        List<String> options = selected ? BrushClient.adjustments() : List.of();
        var hud = MalletHudState.brush(selected ? preview : null, BrushClient.ready(), BrushClient.comparing(), options.size());
        String wheel = preview == null ? WorkshopTarget.brushMode() : preview.settings().wheelMode();
        var warning = warningLines(font, selected ? preview.message() : "");
        var adjustments = selected ? new Settings<>(options, BrushClient.adjustment(), key ->
                Component.translatable("brush.builders_workshop." + key).getString() + " "
                        + MalletHudState.brushValue(preview.settings(), key)) : Settings.NONE;
        int controls = CONTROL_ROW * (2 + (hud.cycle() ? 1 : 0) + (BrushClient.editKey() == null ? 0 : 1));
        int height = controls + DIVIDER + (selected ? 24 + adjustments.height() + warning.size() * 12 : 18);
        int y = section(g, font, 6, mode(wheel), status(label(hud.stage()), hud.cancel()), height);
        control(g, font, mc.options.keyAttack, selected ? "toggle_surface" : "select_surface", y, TEXT);
        control(g, font, mc.options.keyUse, hud.use(), y + CONTROL_ROW, hud.enabled() ? TEXT : QUIET);
        y += 2 * CONTROL_ROW;
        if (hud.cycle()) {
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey());
            y += CONTROL_ROW;
        }
        String hint = selected ? BrushClient.compareHint().getString() : "";
        if (BrushClient.editKey() != null) {
            pairedControl(g, font, BrushClient.editKey(), "edit_mix", y, hint);
            y += CONTROL_ROW;
        }
        y = divider(g, y);
        if (!selected) {
            var held = mc.player.getMainHandItem();
            g.item(held, LEFT, y - 1);
            String prompt = preview == null ? held.getHoverName().getString() : preview.label();
            text(g, font, prompt, LEFT + 19, y + 3, RIGHT - LEFT - 19, TEXT);
            return;
        }

        var settings = preview.settings();
        int count = WorkshopTarget.selectedCount();
        int changed = preview.blocks().size();
        if (palette != settings.mix()) {
            palette = settings.mix();
            var hit = ToolTarget.pick(mc.player);
            swatches = new SwatchFace(hit == null ? Direction.NORTH : hit.getDirection());
        }
        int shades = wheel.equals("texture") ? palette.size() : 1;
        int left = RIGHT - shades * 21;
        for (int i = 0; i < shades; i++) swatches.draw(g, item(palette.get(i)), left + i * 21, y);
        if (wheel.equals("texture")) {
            String pattern = Component.translatable("brush.builders_workshop." + settings.pattern()).getString();
            text(g, font, pattern, LEFT, y + 1, left - LEFT - 3, TEXT);
        }
        text(g, font, count > 0 ? label("selected", count) : preview.label(),
                LEFT, y + (wheel.equals("texture") ? 12 : 6), left - LEFT - 3, TEXT);
        y = adjustments.draw(g, font, y + 24);
        y = warning(g, font, warning, y);
        var impact = new MalletImpact(0, 0, 0, Math.max(0, count - changed), preview.blocked().size());
        resources(g, font, y, label("change_count", changed), impact, 0, preview.creative(), preview.costs(),
                preview.stock(), changed == 0 ? "no_change" : "no_cost");
    }

    private static int resourceHeight(MalletImpact impact, int replaced, boolean creative,
                                      Map<String, Integer> costs, Map<String, Integer> stock) {
        if (supplies == null || lastCosts != costs || lastStock != stock || supplies.creative() != creative) {
            supplies = HudSupplies.of(creative, costs, stock);
            lastCosts = costs;
            lastStock = stock;
        }
        boolean split = impact.retained() > 0 && impact.obstructed() > 0;
        return supplies.height() + (impact.hasDetails() ? 12 : 0) + (replaced > 0 ? 12 : 0)
                + (split ? 12 : 0);
    }

    private static void resources(GuiGraphicsExtractor g, Font font, int y, String changes, MalletImpact impact,
                                  int replaced, boolean creative, Map<String, Integer> costs,
                                  Map<String, Integer> stock, String status) {
        boolean split = impact.retained() > 0 && impact.obstructed() > 0;
        int resourceHeight = resourceHeight(impact, replaced, creative, costs, stock);
        y = section(g, font, y + 4, label("resources"), changes, resourceHeight);
        if (replaced > 0) {
            text(g,font,label("replace_count",replaced),LEFT,y,RIGHT - LEFT,WARNING);
            y += 12;
        }
        if (impact.hasDetails()) {
            if (impact.skipped() > 0)
                text(g, font, label(impact.skipped() == 1 ? "skip_one" : "skip_many", impact.skipped()),
                        LEFT, y, RIGHT - LEFT, WARNING);
            if (impact.obstructed() > 0)
                text(g, font, label("blocked_count", impact.obstructed()), LEFT, y, RIGHT - LEFT, WARNING);
            if (split) y += 12;
            if (impact.retained() > 0)
                text(g, font, label("unchanged_count", impact.retained()), LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (creative) return;
        if (supplies.items().isEmpty()) {
            text(g, font, label(status), LEFT, y, RIGHT - LEFT, QUIET);
        } else {
            for (var id : supplies.items()) {
                var stack = item(id);
                int cost = costs.get(id), held = stock.getOrDefault(id, 0);
                String amount = cost < 0 ? Component.translatable("brush.builders_workshop.refund", -cost).getString()
                        : label("supply", cost, held);
                int x = RIGHT - font.width(amount);
                g.item(stack, LEFT, y - 1);
                text(g, font, stack.getHoverName().getString(), LEFT + 19, y + 3, x - LEFT - 23, TEXT);
                text(g, font, amount, x, y + 3, RIGHT - LEFT, cost > held ? WARNING : QUIET);
                y += 18;
            }
            if (supplies.more() > 0) text(g, font, label("more", supplies.more()), LEFT, y, RIGHT - LEFT, QUIET);
        }
    }

    private static String status(String stage, boolean cancel) {
        return cancel ? stage + "  ·  " + label("cancel") : stage;
    }

    private static int divider(GuiGraphicsExtractor g, int y) {
        g.fill(LEFT, y + 1, RIGHT, y + 2, 0x38ffffff);
        return y + DIVIDER;
    }

    private static List<FormattedCharSequence> warningLines(Font font, String message) {
        return message.isBlank() ? List.of() : font.split(Component.literal(message), RIGHT - LEFT);
    }

    private static int warning(GuiGraphicsExtractor g, Font font, List<FormattedCharSequence> lines, int y) {
        for (var line : lines) {
            //? if >=26.1 {
            g.text(font, line, LEFT, y, WARNING, false);
            //?} else {
            /*g.drawString(font, line, LEFT, y, WARNING, false);
            *///?}
            y += 12;
        }
        return y;
    }

    private static int section(GuiGraphicsExtractor g, Font font, int top, String title, String status, int height) {
        g.fill(6, top, RIGHT + 6, top + 13, 0xf0353535);
        if (height > 0) g.fill(6, top + 13, RIGHT + 6, top + 18 + height, 0xdc18191b);
        text(g, font, title, LEFT, top + 3, RIGHT - LEFT - font.width(status) - 4, TEXT);
        text(g, font, status, RIGHT - font.width(status), top + 3, RIGHT - LEFT, QUIET);
        return top + 17;
    }

    private static String roofStyle(Roof roof) {
        return label("roof_" + roof.style().name().toLowerCase(Locale.ROOT));
    }

    /** The strip always describes the wheel. The list stays in cycle order as the active setting changes. */
    private record Settings<T>(List<T> keys, T active, Function<T, String> describe) {
        static final Settings<String> NONE = new Settings<>(List.of(), null, Function.identity());
        private static final int STRIP = 19, ROW = 14;

        int height() {
            int rows = keys.size() == 1 && active != null ? 0 : (keys.size() + 1) / 2;
            return (active == null ? 0 : STRIP) + rows * ROW;
        }

        int draw(GuiGraphicsExtractor g, Font font, int top) {
            return draw(g, font, top, "");
        }

        int draw(GuiGraphicsExtractor g, Font font, int top, String modifier) {
            int y = top;
            String current = active == null ? "" : modifier.isEmpty() ? describe.apply(active) : modifier;
            if (active != null) {
                g.fill(LEFT, y, RIGHT, y + 15, 0x38f0cd83);
                g.fill(LEFT, y + 14, RIGHT, y + 15, WheelPalette.HONEY);
                String hint = label("scroll_setting");
                if (font.width(hint) + font.width(current) > RIGHT - LEFT - 24) hint = label("scroll");
                mouse(g, LEFT + 3, y + 2, 1);
                text(g, font, hint, LEFT + 16, y + 3, RIGHT - LEFT - 20, QUIET);
                int x = Math.max(LEFT + 20 + font.width(hint), RIGHT - 4 - font.width(current));
                text(g, font, current, x, y + 3, RIGHT - x - 4, TEXT);
                y += STRIP;
                if (keys.size() == 1) return y;
            }
            int width = (RIGHT - LEFT) / 2;
            for (int i = 0; i < keys.size(); i++) {
                var key = keys.get(i);
                boolean selected = modifier.isEmpty() && key.equals(active);
                int x = LEFT + i % 2 * width;
                int row = y + 2 + i / 2 * ROW;
                if (selected) pointer(g, x, row);
                text(g, font, selected ? current : describe.apply(key), x + 7, row, width - 8, selected ? TEXT : QUIET);
            }
            return top + height();
        }
    }

    private static void pointer(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < 3; i++) g.fill(x + i, y + 1 + i, x + i + 1, y + 6 - i, WheelPalette.HONEY);
    }

    private static Settings<?> malletSettings(MalletPreview p, boolean depth) {
        var roof = p.roof();
        if (roof != null)
            return new Settings<>(MalletControls.RoofAxis.options(roof.style()), WorkshopTarget.roofAxis(),
                    axis -> label(axis.action) + " " + switch (axis) {
                        case STYLE -> roofStyle(roof);
                        case RISE -> Integer.toString(roof.rise());
                        case OVERHANG -> Integer.toString(roof.overhang());
                        case ROTATION -> roof.rotation() * 90 + "°";
                        case ELEVATION -> signed(roof.elevation());
                    });
        return new Settings<>(MalletControls.Axis.options(p.mode()), WorkshopTarget.axis(), axis -> switch (axis) {
            case WIDTH -> label("width") + " " + p.width();
            case HEIGHT -> depth ? label("depth") + " " + p.length() : label("height") + " " + p.height();
            case MOVE -> {
                var direction = WorkshopTarget.arrowDirection(p);
                var along = switch (WorkshopTarget.activeAxis(p.shape())) {
                    case "right" -> direction.getClockWise().getAxis();
                    case "up" -> Direction.Axis.Y;
                    default -> direction.getAxis();
                };
                yield label("move") + " " + along.name() + " " + signed(along.choose(p.moveX(), p.moveY(), p.moveZ()));
            }
        });
    }

    private static String signed(int amount) {
        return amount > 0 ? "+" + amount : Integer.toString(amount);
    }

    private static void roofIcon(GuiGraphicsExtractor g, Roof.Style style, int x, int y, int color) {
        int row = 0;
        for (String pixels : ROOF_ICONS.get(style)) {
            for (int col = 0; col < pixels.length(); col++) {
                if (pixels.charAt(col) == '#') g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
            row++;
        }
    }

    private static void pairedControl(GuiGraphicsExtractor g, Font font, KeyMapping binding, String key,
                                      int y, String hint, Object... suffix) {
        int hintX = Math.max(LEFT + 74, RIGHT - font.width(hint));
        control(g, font, binding, key, y, TEXT, hintX - 4, suffix);
        text(g, font, hint, hintX, y, RIGHT - hintX, QUIET);
    }

    private static void control(GuiGraphicsExtractor g, Font font, KeyMapping binding, String key,
                                int y, int color, Object... suffix) {
        control(g, font, binding, key, y, color, RIGHT, suffix);
    }

    // Resolve the actual binding so swapped mouse buttons and keyboard remaps stay accurate.
    private static void control(GuiGraphicsExtractor g, Font font, KeyMapping binding, String key,
                                int y, int color, int right, Object[] suffix) {
        int button = switch (binding.saveString()) {
            case "key.mouse.left" -> 0;
            case "key.mouse.middle" -> 1;
            case "key.mouse.right" -> 2;
            default -> -1;
        };
        Object[] args = new Object[suffix.length + 1];
        args[0] = button < 0 ? binding.getTranslatedKeyMessage() : "";
        System.arraycopy(suffix, 0, args, 1, suffix.length);
        int x = LEFT;
        if (button >= 0) {
            mouse(g, x, y - 1, button);
            x += 12;
        }
        text(g, font, label(key, args).stripLeading(), x, y, right - x, color);
    }

    private static void mouse(GuiGraphicsExtractor g, int x, int y, int button) {
        int body = 0xffc8c8c8, inset = 0xff494949;
        g.fill(x + 1, y, x + 8, y + 10, body);
        g.fill(x, y + 1, x + 9, y + 9, body);
        g.fill(x + 2, y + 10, x + 7, y + 11, body);
        g.fill(x + 1, y + 1, x + 8, y + 6, 0xff222222);
        for (int i = 0; i < 3; i++) {
            int left = x + (i == 0 ? 1 : i == 1 ? 4 : 6);
            g.fill(left, y + 1, left + (i == 1 ? 1 : 2), y + (i == 1 ? 4 : 5),
                    i == button ? WheelPalette.HONEY : inset);
        }
    }

    private static void choice(GuiGraphicsExtractor g, Font font, int x, int y, String key, String name, boolean active) {
        String value = key + "  " + name;
        if (active) pointer(g, x, y);
        text(g, font, value, x + 7, y, RIGHT - HALF - 7, active ? TEXT : QUIET);
    }

    private static void text(GuiGraphicsExtractor g, Font font, String value, int x, int y, int width, int color) {
        if (width < 8) return;
        if (font.width(value) > width) value = font.plainSubstrByWidth(value, width - 7) + "…";
        //? if >=26.1 {
        g.text(font, value, x, y, color, false);
        //?} else {
        /*g.drawString(font, value, x, y, color, false);
        *///?}
    }

    private MalletHud() {}
}
