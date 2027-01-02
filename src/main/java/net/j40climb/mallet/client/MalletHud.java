package net.j40climb.mallet.client;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.client.MalletControls.ExtrudeSetting;
import net.j40climb.mallet.client.camera.ArchitectsCamera;
import net.j40climb.mallet.ToolItem;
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

/** In-world tool hints. Only an actionable drag handle replaces the ordinary crosshair. */
final class MalletHud {
    static final Identifier ID = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet_preview");
    private static final int LEFT = 12, RIGHT = 210, HALF = 112;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffb5b7ba, WARNING = 0xffff9991;
    private static final int CONTROL_ROW = 15, DIVIDER = 6;
    private static final Map<String, ItemStack> ITEMS = new HashMap<>();
    private static Map<String, Integer> lastCosts, lastStock;
    private static HudSupplies supplies;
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
        return Component.translatable("mallet.block_and_brush." + key, args).getString();
    }

    private static String mode(String key) {
        return Component.translatable("wheel.block_and_brush." + key).getString();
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
        boolean switchSelection = WorkshopTarget.canSwitchSelection() && MalletWheelInput.screen(mc) == null;
        if (p == null && !adjusting && !brush && measure.equals(MalletMeasure.NONE) && !switchSelection) return;
        var attack = mc.options.keyAttack;
        if (brush || p != null && p.chisel() != null) {
            if (brush) brush(g, mc);
            else chisel(g, mc, p);
            return;
        }
        String toggle = adjusting ? "release" : "anchor";
        if (p == null) {
            boolean release = adjusting && !attack.isUnbound() && WorkshopTarget.aimingAtBlock();
            if (switchSelection && cycleBound(mc)) {
                g.fill(6, 6, RIGHT + 6, 25, 0xdc18191b);
                cycleControl(g, mc.font, mc, WorkshopTarget.selectionLabel(), 11);
            } else if (release) {
                // Keep release visible while waiting for the adjusted preview.
                g.fill(6, 6, RIGHT + 6, 25, 0xdc18191b);
                control(g, mc.font, attack, toggle, 11, TEXT);
            }
            if (!measure.equals(MalletMeasure.NONE)) measuring(g, mc.font, release || switchSelection ? 29 : 6, measure);
            return;
        }
        var font = mc.font;
        boolean breaking = p.mode().equals("break");
        boolean movingBox = MalletControls.transforms(p.mode());
        boolean paste = p.mode().equals("paste");
        boolean cutPaste = paste && !p.selected().isEmpty();

        boolean line = p.shape().equals("line");
        boolean circle = p.shape().equals("circle");
        boolean surfaceMode = net.j40climb.mallet.Tool.usesSurface(p.shape());
        boolean placingRoof = p.mode().equals("roof");
        Roof roof = p.roof();
        boolean cone = roof != null && roof.style() == Roof.Style.CONE;
        boolean selected = surfaceMode && !p.selected().isEmpty();
        var move = movingBox && adjusting ? WorkshopTarget.moveCycle() : null;
        int points = p.vertices().size();
        boolean box = WorkshopTarget.boxSelection();
        boolean drawing = line && !box && points > 0;
        if (line) toggle = drawing ? "add_point" : "start_line";
        if (surfaceMode) toggle = selected ? "add_selection" : "select_group";
        if (paste && adjusting) toggle = "move_paste";
        if (circle) toggle = adjusting ? "move_center" : "set_center";
        if (placingRoof || box) toggle = MalletHudState.cornerAction(adjusting, points);
        boolean adjustable = roof == null && !placingRoof && MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && (adjustable || roof != null);
        if (edit && roof != null && !adjusting) toggle = "edit_roof";
        boolean moving = adjusting && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = roof == null && (p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0 || p.turns() != 0 || p.flip() != 0);
        boolean aimed = WorkshopTarget.aimingAtBlock();
        boolean valid = (adjusting || selected || aimed) && p.message().isBlank();
        boolean showOffset = offset && !movingBox;
        boolean unchanged = (edit || movingBox) && p.message().equals("Nothing to change");
        var impact = MalletImpact.of(p.mode(), p.footprint().size(), p.placements().size(),
                p.removed().size(), p.blocked().size(), p.message());
        var warning = warningLines(font, unchanged || impact.skipped() > 0 ? "" : p.message());
        boolean coneHint = placingRoof && cone && adjusting;
        var hud = MalletHudState.of(p.mode(), adjusting, points, p.selected().size(), p.height(),
                adjustable || roof != null, valid, offset, p.stop(), WorkshopTarget.alternateSelection());
        boolean modifiers = hud.cycle() && adjustable && (!moving || edit);
        boolean canSelect = box ? !selected && (points == 0 || !p.candidate().isEmpty()) : !p.candidate().isEmpty();
        boolean canAttack = adjusting
                ? breaking || net.j40climb.mallet.Tool.capturing(p.mode()) || aimed
                : aimed && (!surfaceMode || canSelect)
                        && (!drawing || !p.closing() && p.length() > 1)
                        && (!movingBox || !paste && points == 0 || !p.arrows().isEmpty());
        var extrusion = selected ? WorkshopTarget.extrusion() : null;
        String cycle = switchSelection ? WorkshopTarget.selectionLabel()
                : extrusion != null || hud.cycle() || move != null ? "cycle" : "";
        String useHint = unchanged && adjusting ? "no_change" : cutPaste && adjusting ? "move_blocks" : hud.useHint();
        var editor = WorkshopTarget.comparisonEditor();
        var comparison = WorkshopTarget.comparisonKey();
        boolean rectangle = p.mode().equals("rectangle");
        boolean compare = editor != null && comparison != null && !comparison.isUnbound();
        boolean editing = editor != null && editor.active();
        boolean scrollResize = editing;
        boolean shiftFill = scrollResize && p.mode().equals("cube");
        String secondary = shiftFill ? "cube_shift_fill" : selected ? "direct_stop"
                : adjusting && roof!=null ? "direct_style" : adjusting && p.mode().equals("move") ? "direct_turn" : "";
        var direct = !editing ? WorkshopTarget.dragHint(mc) : null;
        if (adjusting && (p.mode().equals("move") || roof!=null)) canAttack = false;
        if (direct != null) {
            canAttack = true;
            toggle = direct.held() ? "rectangle_release" : "rectangle_hold";
            if (direct.held()) useHint = "";
        }
        if (editing) {
            canAttack = true;
            toggle = switch (editor.gesture()) {
                case "click" -> editor.grabbing() ? "rectangle_set" : "rectangle_grab";
                case "drag" -> editor.grabbing() ? "rectangle_release" : "rectangle_hold";
                default -> "";
            };
            if (editor.grabbing()) useHint = "";
        }
        var actions = Actions.of(mc, canAttack ? toggle : "", useHint, cycle,
                shiftFill ? "scroll_cube_resize" : scrollResize ? "scroll_rectangle"
                        : direct != null && !drawing && !WorkshopTarget.advancedSettings() ? "direct_nudge"
                        : extrusion != null ? extrusion.active().scroll(p.fillRows()) : surfaceMode ? ""
                        : move != null && move.direction() == null ? "scroll_setting" : hud.scroll());
        var settings = move != null ? moveSettings(p, move)
                : extrusion != null ? extrusionSettings(p, extrusion) : hud.cycle() ? malletSettings(p, depth) : Settings.NONE;
        int controlHeight = actions.height() + CONTROL_ROW * ((modifiers ? 1 : 0) + (coneHint ? 1 : 0));
        if (compare) controlHeight += CONTROL_ROW;
        if (!secondary.isEmpty()) controlHeight += CONTROL_ROW;
        var motion = WorkshopTarget.motionAxis();
        String stage = move != null && motion == null ? label("adjusting") : hud.stage().equals("moving")
                ? label("moving", (motion != null ? motion : p.facing().getAxis()).name())
                : label(hud.stage());
        String title = roof != null && !hud.cycle() ? roofStyle(roof)
                : p.mode().equals("cube") ? label(p.solidCube() ? "chisel_solid" : "chisel_hollow")
                : p.mode().equals("rectangle") ? label("selected",p.footprint().size())
                : line && box ? label("selected", p.footprint().size())
                : line ? label(points == 1 ? "one_point" : "points", points)
                : selected || hud.cornerBox() ? label("selected", breaking ? p.removed().size() : p.selected().size()) : "";
        String detail = roof != null || adjustable ? p.width() + "×" + (depth ? p.length() : p.height())
                : surfaceMode && box && points > 0 && !selected ? WorkshopTarget.boxDimensions(p.vertices().getFirst())
                : hud.cornerBox() || line && box || net.j40climb.mallet.Tool.buildsBox(p.mode()) || paste && p.width() > 0
                        ? p.width() + "×" + p.height() + "×" + p.length()
                : drawing && p.length() > 0 ? label(p.length() == 1 ? "one_segment_block" : "segment_blocks", p.length())
                : circle ? label("radius") + " " + p.width()
                : surfaceMode && !p.extension().isEmpty() ? label("open_columns",p.extension().size()) : "";
        if (rectangle) {
            if (points > 0 && !adjusting) stage = label("drawing");
            // Only two extents can change on a locked plane.
            detail = switch (WorkshopTarget.rectangleNormal()) {
                case X -> p.length() + "×" + p.height();
                case Y -> p.width() + "×" + p.length();
                case Z -> p.width() + "×" + p.height();
            };
        }
        String active = modifiers ? WorkshopTarget.activeAxis(p.shape()) : "";
        if (adjustable && p.rise() > 0 && !active.equals("rise")) detail += "  " + label("rise") + " " + p.rise();
        boolean summary = !active.equals("preset") && (!title.isEmpty() || !detail.isEmpty());
        int stateHeight = (summary ? 12 : 0) + settings.height() + (roof != null && !hud.cycle() ? 12 : 0)
                + (showOffset ? 12 : 0) + warning.size() * 12;
        int height = controlHeight + (stateHeight > 0 ? DIVIDER + stateHeight : 0);
        boolean showResources = (!(breaking || p.mode().equals("move")) || hud.cornerBox())
                && !net.j40climb.mallet.Tool.capturing(p.mode()) && impact.visible(p.creative());
        int replaced = p.moveReplacements().size();
        int bottom = 6 + 18 + height;
        if (!measure.equals(MalletMeasure.NONE)) bottom += 21 + measureHeight(measure);
        // At zero distance, fit the same resource header and first material as on either side of zero.
        if (showResources || useHint.equals("no_change")) {
            int rows = resourceHeight(impact, replaced, p.creative(), p.costs(), p.stock());
            bottom += 21 + (useHint.equals("no_change") && !p.creative() ? Math.max(18, rows) : rows);
        }
        boolean scaled = scalePanel(g, bottom);
        String modeName = cutPaste ? label("pending_cut") : mode(edit && roof != null ? "roof" : p.mode());
        if (editing && editor.grabbing()) stage = label("adjusting");
        String stageHint = editor != null && hud.cancel() ? stage + "  ·  " + label("back") : status(stage, hud.cancel());
        int y = section(g, font, 6, modeName, stageHint, height);
        y = actions.draw(g, mc, y);
        if (!secondary.isEmpty()) {
            control(g, font, mc.options.keyShift, secondary, y, TEXT);
            y += CONTROL_ROW;
        }
        if (compare) {
            control(g, font, comparison, "rectangle_" + editor.gesture(), y, TEXT);
            y += CONTROL_ROW;
        }
        Setting modifier = null;
        if (modifiers) {
            if (moving) {
                choice(g, font, LEFT, y, "Ctrl", label("sideways"), active.equals("right"));
                choice(g, font, HALF, y, "Alt", label("vertical"), active.equals("up"));
            } else {
                choice(g, font, LEFT, y, "Ctrl", label("preset"), active.equals("preset"));
                if (p.shape().equals("roof"))
                    choice(g, font, HALF, y, "Alt", label("rise"), active.equals("rise"));
                if (active.equals("preset")) modifier = new Setting(label("preset"), detail);
                if (active.equals("rise")) modifier = new Setting(label("rise"), Integer.toString(p.rise()));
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
        if (showOffset) {
            String xyz = "X " + p.moveX() + "  Y " + p.moveY() + "  Z " + p.moveZ();
            text(g, font, label("offset", xyz), LEFT, y, RIGHT - LEFT, TEXT);
            y += 12;
        }
        y = warning(g, font, warning, y);

        if (!measure.equals(MalletMeasure.NONE)) y = measuring(g, font, y + 4, measure);
        if (showResources) {
            String status = useHint.equals("no_change") ? "no_cost" : !valid ? "no_change" : !hud.enabled() ? "pending_cost" : "no_cost";
            resources(g, font, y, changes(impact), impact, replaced, p.creative(), p.costs(), p.stock(), status);
        }
        if (scaled) RadialButton.pop(g);
        var hint = WorkshopTarget.dragHint(mc);
        if (hint != null) dragCursor(g, mc, hint);
    }

    private static void dragCursor(GuiGraphicsExtractor g, Minecraft mc, ShapeEditor.Hint cursor) {
        int x = g.guiWidth()/2, y = g.guiHeight()/2;
        boolean held = cursor.held();
        int accent = held ? 0xffbdffec : 0xffffce62;
        RectangleCursor.draw(g,x,y,cursor.direction(),accent);

        var binding = mc.options.keyAttack;
        int button = mouseButton(binding);
        String key = held && WorkshopTarget.cube().limited() ? "drag_limit" : held ? "rectangle_release" : cursor.key();
        String hint = label(key,button < 0 ? HudShortcut.label(binding) : "").stripLeading();
        int icon = button >= 0 ? 13 : 0;
        int width = Math.min(icon + mc.font.width(hint), x-21);
        int left = x+12, top = y+12;
        g.fill(left-5,top-4,left+width+5,top+13,0xe6171c20);
        g.fill(left-5,top-4,left-4,top+13,accent);
        if (button >= 0) mouse(g,left,top-1,button);
        text(g,mc.font,hint,left+icon,top+1,width-icon,held ? accent : TEXT);
    }

    // Fit the actual rows, warnings and supplies above the hotbar and left of the crosshair.
    private static boolean scalePanel(GuiGraphicsExtractor g, int bottom) {
        float scale = Math.min((g.guiWidth() / 2f - 8) / (RIGHT + 6), (g.guiHeight() - 48f) / bottom);
        if (scale >= 1f) return false;
        RadialButton.push(g, 0, 0, scale);
        return true;
    }

    /** Count and render the same available actions so hidden controls leave no gaps. */
    private record Actions(String attack, String use, String cycle, String scroll) {
        static Actions of(Minecraft mc, String attack, String use, String cycle, String scroll) {
            return new Actions(mc.options.keyAttack.isUnbound() ? "" : attack,
                    mc.options.keyUse.isUnbound() ? "" : use, cycleBound(mc) ? cycle : "", scroll);
        }

        int height() {
            return CONTROL_ROW * ((attack.isEmpty() ? 0 : 1) + (use.isEmpty() ? 0 : 1)
                    + (cycle.isEmpty() ? 0 : 1) + (scroll.isEmpty() ? 0 : 1));
        }

        int draw(GuiGraphicsExtractor g, Minecraft mc, int y) {
            var font = mc.font;
            if (!attack.isEmpty()) {
                control(g, font, mc.options.keyAttack, attack, y, TEXT);
                y += CONTROL_ROW;
            }
            if (!use.isEmpty()) {
                if (use.equals("no_change")) text(g, font, label(use), LEFT, y, RIGHT - LEFT, QUIET);
                else control(g, font, mc.options.keyUse, use, y, TEXT);
                y += CONTROL_ROW;
            }
            if (!cycle.isEmpty()) {
                cycleControl(g, font, mc, cycle, y);
                y += CONTROL_ROW;
            }
            if (!scroll.isEmpty()) {
                mouse(g, LEFT, y - 1, 1);
                text(g, font, label(scroll), LEFT + 12, y, RIGHT - LEFT - 12, TEXT);
                y += CONTROL_ROW;
            }
            return y;
        }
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

    private static Setting chiselOption(ChiselSettings settings, String axis) {
        String value = settings.value(axis);
        if (Character.isLetter(value.charAt(0))) value = label("chisel_" + value.toLowerCase(Locale.ROOT));
        String name = switch (axis) {
            case "subtract" -> label("chisel_operation");
            case "hollow" -> label("chisel_fill");
            case "mix" -> label("chisel_materials");
            case "width", "height", "depth", "rotation" -> label(axis);
            default -> label("chisel_" + axis);
        };
        return new Setting(name, value);
    }

    private static String flightKeys(Minecraft mc) {
        var up = mc.options.keyJump;
        var down = mc.options.keyShift;
        if (up.isUnbound()) return down.isUnbound() ? "" : label("camera_down", HudShortcut.label(down));
        if (down.isUnbound()) return label("camera_up", HudShortcut.label(up));
        return label("camera_fly", HudShortcut.label(up), HudShortcut.label(down));
    }

    private static void camera(GuiGraphicsExtractor g, Minecraft mc) {
        var font = mc.font;
        boolean active = ArchitectsCamera.active(), flying = ArchitectsCamera.flying();
        var wheel = ArchitectsCamera.wheel();
        var cycle = ArchitectsCamera.cycleKey();
        float scale = Math.min(1f, (g.guiWidth() / 2f - 8) / (RIGHT + 6));
        if (scale < 1f) RadialButton.push(g, 0, 0, scale);
        if (!ArchitectsCamera.ready()) {
            int y = section(g, font, 6, label("camera"), "", 12);
            text(g, font, label("camera_locked"), LEFT, y, RIGHT - LEFT, WARNING);
        } else {
            int id = ArchitectsCamera.selected();
            var hud = new CameraHudState(active, flying, id, ArchitectsCamera.hasFreeSlot(),
                    ArchitectsCamera.hasViews(), ArchitectsCamera.canSwitchLens());
            String status = hud.status().isEmpty() ? "" : label(hud.status());
            boolean showWheel = wheel != null && !wheel.isUnbound() && !hud.wheel().isEmpty();
            boolean showCycle = hud.cycle() && cycle != null && !cycle.isUnbound();
            boolean shot = active && !flying && !mc.options.keyScreenshot.isUnbound();
            var action = flying ? mc.options.keyUse : mc.options.keyAttack;
            boolean showAction = !hud.action().isEmpty() && !action.isUnbound();
            String move = flying ? flightKeys(mc) : "";
            int rows = (showAction ? 1 : 0) + (shot ? 1 : 0) + (showCycle ? 1 : 0)
                    + (showWheel ? 1 : 0) + (move.isEmpty() ? 0 : 1) + (flying ? 1 : 0);
            int y = section(g, font, 6, label("camera"), status, CONTROL_ROW * rows);
            if (showAction) {
                control(g, font, action, hud.action(), y, TEXT);
                y += CONTROL_ROW;
            }
            if (!move.isEmpty()) {
                text(g, font, move, LEFT, y, RIGHT - LEFT, TEXT);
                y += CONTROL_ROW;
            }
            if (flying) {
                text(g, font, label("camera_speed"), LEFT, y, RIGHT - LEFT, QUIET);
                y += CONTROL_ROW;
            }
            if (shot) {
                control(g, font, mc.options.keyScreenshot, "camera_shot", y, TEXT);
                y += CONTROL_ROW;
            }
            if (showCycle) {
                control(g, font, cycle, "camera_cycle", y, TEXT);
                y += CONTROL_ROW;
            }
            if (showWheel) {
                control(g, font, wheel, hud.wheel(), y, TEXT);
                y += CONTROL_ROW;
            }
            var pose = ArchitectsCamera.currentPose();
            String lens = mode(ArchitectsCamera.grayscaleVisible() ? "camera_grayscale" : "camera_clear");
            String name = id > 0 ? label("camera_number", id) : label(hud.freeSlot() ? "camera_new" : "camera_no_slots");
            y = section(g, font, y + 5, name, lens, pose == null ? 0 : 12);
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
        boolean path = settings.mode() == ChiselSettings.Mode.BRANCH || settings.mode() == ChiselSettings.Mode.TRAIL;
        var hud = MalletHudState.chisel(pinned, path, p.message().isBlank());
        String click = settings.mode() == ChiselSettings.Mode.FORM ? (pinned ? "move_center" : "set_center")
                : path && !pinned ? "pick_start" : "add_point";
        boolean canPin = !p.candidate().isEmpty() && points < ChiselSettings.MAX_POINTS
                && (!pinned || !p.candidate().getFirst().equals(p.vertices().getLast()));
        var actions = Actions.of(mc, canPin ? click : "", hud.useHint(), hud.cycle() ? "cycle" : "", hud.scroll());
        var options = pinned ? new Settings<>(settings.axes(), WorkshopTarget.chiselAxis(),
                axis -> chiselOption(settings, axis)) : Settings.NONE;
        var warning = warningLines(font, p.message());
        int height = actions.height() + DIVIDER + 12 + options.height() + warning.size() * 12;
        var impact = MalletImpact.of(p.mode(), p.footprint().size(), p.placements().size(),
                p.removed().size(), p.blocked().size(), p.message());
        boolean showResources = impact.visible(p.creative());
        int bottom = 6 + 18 + height;
        if (showResources) bottom += 21 + resourceHeight(impact, 0, p.creative(), p.costs(), p.stock());
        boolean scaled = scalePanel(g, bottom);
        int y = section(g, font, 6, mode(p.mode()), status(label(hud.stage()), hud.cancel()), height);
        y = divider(g, actions.draw(g, mc, y));
        text(g, font, label(points == 1 ? "one_point" : "points", points), LEFT, y, RIGHT - LEFT, TEXT);
        y = options.draw(g, font, y + 12, null);
        y = warning(g, font, warning, y);
        if (showResources) resources(g, font, y, changes(impact), impact, 0, p.creative(), p.costs(), p.stock(),
                warning.isEmpty() ? "no_cost" : "no_change");
        if (scaled) RadialButton.pop(g);
    }

    private static String changes(MalletImpact impact) {
        String changes = impact.place() > 0 ? label("place_count", impact.place()) : "";
        if (impact.remove() > 0)
            changes += (changes.isEmpty() ? "" : "  /  ") + label("remove_count", impact.remove());
        return changes;
    }

    private static void brush(GuiGraphicsExtractor g, Minecraft mc) {
        var preview = BrushClient.selection();
        var start = BrushClient.boxStart();
        boolean box = WorkshopTarget.boxSelection();
        boolean selected = preview != null && start == null;
        boolean switchSelection = WorkshopTarget.canSwitchSelection();
        if (!selected && start == null && !switchSelection && WorkshopTarget.lines().isEmpty()) return;
        var font = mc.font;
        var hud = MalletHudState.brush(selected ? preview : null);
        String wheel = preview == null ? WorkshopTarget.brushMode() : preview.settings().wheelMode();
        var warning = warningLines(font, selected ? preview.message() : "");
        boolean canTarget = BrushClient.showTargetHint();
        String attack = box ? (selected ? "toggle_box" : MalletHudState.cornerAction(false, start == null ? 0 : 1))
                : selected ? "toggle_surface" : "select_surface";
        String use = selected ? hud.useHint() : !canTarget || start != null ? "" : box ? "pick_start" : hud.useHint();
        String cycle = switchSelection ? WorkshopTarget.selectionLabel() : hud.cycle() ? "cycle" : "";
        var actions = Actions.of(mc, canTarget ? attack : "", use, cycle, hud.scroll());
        boolean edit = BrushClient.showEditHint();
        int controls = actions.height() + (edit ? CONTROL_ROW : 0);
        int height = controls + DIVIDER + (selected ? 24 + warning.size() * 12 : 18);
        int count = WorkshopTarget.selectedCount();
        int changed = selected ? preview.blocks().size() : 0;
        var impact = selected ? new MalletImpact(0, 0, 0, Math.max(0, count - changed), preview.blocked().size()) : null;
        int bottom = 6 + 18 + height;
        if (selected) bottom += 21 + resourceHeight(impact, 0, preview.creative(), preview.costs(), preview.stock());
        boolean scaled = scalePanel(g, bottom);
        int y = section(g, font, 6, mode(wheel),
                status(label(start != null ? "first_set" : hud.stage()), start != null || hud.cancel()), height);
        y = actions.draw(g, mc, y);
        if (edit) {
            control(g, font, BrushClient.editKey(), "edit_mix", y, TEXT);
            y += CONTROL_ROW;
        }
        y = divider(g, y);
        if (!selected) {
            var held = mc.player.getMainHandItem();
            g.item(held, LEFT, y - 1);
            String prompt = start != null ? WorkshopTarget.boxDimensions(start) : held.getHoverName().getString();
            text(g, font, prompt, LEFT + 19, y + 3, RIGHT - LEFT - 19, TEXT);
            if (scaled) RadialButton.pop(g);
            return;
        }

        var settings = preview.settings();
        var palette = wheel.equals("texture") ? settings.paletteStrip() : List.of(settings.mix().getFirst());
        if (swatches == null || !swatches.matches(preview)) swatches = new SwatchFace(preview);
        int labelX = swatches.drawHudStrip(g, palette, LEFT, y + 10) + 4;
        if (wheel.equals("texture")) {
            String key = settings.pattern().equals("vertical") ? BrushPattern.GRADIENT.labelKey() : settings.pattern();
            String pattern = Component.translatable("brush.block_and_brush." + key).getString();
            text(g, font, pattern, labelX, y + 1, RIGHT - labelX, TEXT);
        }
        text(g, font, count > 0 ? label("selected", count) : preview.label(),
                labelX, y + (wheel.equals("texture") ? 12 : 6), RIGHT - labelX, TEXT);
        y += 24;
        y = warning(g, font, warning, y);
        resources(g, font, y, label("change_count", changed), impact, 0, preview.creative(), preview.costs(),
                preview.stock(), changed == 0 ? "no_change" : "no_cost");
        if (scaled) RadialButton.pop(g);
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
                String amount = cost < 0 ? Component.translatable("brush.block_and_brush.refund", -cost).getString()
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

    private record Setting(String name, String value) {}

    /** Keep rows in gesture order. Only the highlight moves when the player cycles. */
    private record Settings<T>(List<T> keys, T active, Function<T, Setting> describe) {
        static final Settings<String> NONE = new Settings<>(List.of(), null, key -> null);
        private static final int ROW = 15;

        int height() {
            return keys.size() * ROW;
        }

        int draw(GuiGraphicsExtractor g, Font font, int y, Setting modifier) {
            for (var key : keys) {
                boolean selected = key.equals(active);
                var setting = selected && modifier != null ? modifier : describe.apply(key);
                if (selected) {
                    g.fill(LEFT, y, RIGHT, y + ROW, 0x38f0cd83);
                    g.fill(LEFT, y + ROW - 1, RIGHT, y + ROW, WheelPalette.HONEY);
                }
                int x = Math.max(LEFT + 48, RIGHT - 4 - font.width(setting.value()));
                text(g, font, setting.name(), LEFT + 4, y + 3, x - LEFT - 8, selected ? TEXT : QUIET);
                text(g, font, setting.value(), x, y + 3, RIGHT - 4 - x, selected ? TEXT : QUIET);
                y += ROW;
            }
            return y;
        }
    }

    private static void pointer(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < 3; i++) g.fill(x + i, y + 1 + i, x + i + 1, y + 6 - i, WheelPalette.HONEY);
    }

    private static Settings<MalletControls.MoveSetting> moveSettings(MalletPreview p, MalletControls.MoveCycle move) {
        return new Settings<>(move.options(), move.active(), key -> switch (key) {
            case ROTATION -> new Setting(label("rotation"), p.turns() * 90 + "°");
            case FLIP -> new Setting(label("flip"), p.flip() == 0 ? label("flip_none") : p.flip() == 1 ? "X" : p.flip() == 2 ? "Z" : label("flip_vertical"));
            case X, Y, Z -> {
                var axis = key.direction.getAxis();
                yield new Setting(label("move") + " " + axis.name(), signed(axis.choose(p.moveX(), p.moveY(), p.moveZ())));
            }
        });
    }

    private static Settings<ExtrudeSetting> extrusionSettings(MalletPreview p, MalletControls.ExtrudeCycle cycle) {
        return new Settings<>(cycle.options(), cycle.active(), key -> switch (key) {
            case DISTANCE -> new Setting(label("distance"), signed(p.height()));
            case STOP -> new Setting(label("stop"), label("stop_" + cycle.stop().name().toLowerCase(Locale.ROOT)));
            case DIRECTION -> new Setting(label("fill_direction"),
                    label("fill_" + WorkshopTarget.extrusionFace().name().toLowerCase(Locale.ROOT)));
            case ROWS -> new Setting(label("fill_rows"), p.fillRows() == 0 ? label("fill_all")
                    : label("fill_strip", p.fillRows(), p.fillStripAxis().name()));
        });
    }

    private static Settings<?> malletSettings(MalletPreview p, boolean depth) {
        var roof = p.roof();
        if (roof != null)
            return new Settings<>(MalletControls.RoofAxis.options(roof.style()), WorkshopTarget.roofAxis(),
                    axis -> new Setting(label(axis.action), switch (axis) {
                        case STYLE -> roofStyle(roof);
                        case RISE -> Integer.toString(roof.rise());
                        case OVERHANG -> Integer.toString(roof.overhang());
                        case ROTATION -> roof.rotation() * 90 + "°";
                        case ELEVATION -> signed(roof.elevation());
                    }));
        return new Settings<>(MalletControls.Axis.options(p.mode()), WorkshopTarget.axis(), axis -> switch (axis) {
            case WIDTH -> new Setting(label("width"), Integer.toString(p.width()));
            case HEIGHT -> new Setting(label(depth ? "depth" : "height"), Integer.toString(depth ? p.length() : p.height()));
            case MOVE -> {
                var direction = WorkshopTarget.arrowDirection(p);
                var along = switch (WorkshopTarget.activeAxis(p.shape())) {
                    case "right" -> direction.getClockWise().getAxis();
                    case "up" -> Direction.Axis.Y;
                    default -> direction.getAxis();
                };
                yield new Setting(label("move"), along.name() + " " + signed(along.choose(p.moveX(), p.moveY(), p.moveZ())));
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

    private static boolean cycleBound(Minecraft mc) {
        return !mc.options.keyPickItem.isUnbound() || !WorkshopTarget.axisKey().isUnbound();
    }

    private static void cycleControl(GuiGraphicsExtractor g, Font font, Minecraft mc, String key, int y) {
        var pick = mc.options.keyPickItem;
        var axis = WorkshopTarget.axisKey();
        String alternate = pick.isUnbound() || axis.isUnbound() ? "" : HudShortcut.label(axis);
        control(g, font, pick.isUnbound() ? axis : pick, key, y, TEXT, alternate);
    }

    private static int mouseButton(KeyMapping binding) {
        return switch (binding.saveString()) {
            case "key.mouse.left" -> 0;
            case "key.mouse.middle" -> 1;
            case "key.mouse.right" -> 2;
            default -> -1;
        };
    }

    // Resolve the actual binding so swapped mouse buttons and keyboard remaps stay accurate.
    private static void control(GuiGraphicsExtractor g, Font font, KeyMapping binding, String key,
                                int y, int color, Object... suffix) {
        int button = mouseButton(binding);
        Object[] args = new Object[suffix.length + 1];
        args[0] = button < 0 ? HudShortcut.label(binding) : "";
        System.arraycopy(suffix, 0, args, 1, suffix.length);
        int x = LEFT;
        if (button >= 0) {
            mouse(g, x, y - 1, button);
            x += 12;
        }
        text(g, font, label(key, args).stripLeading(), x, y, RIGHT - x, color);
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
        String value = HudShortcut.key(key) + "  " + name;
        if (active) pointer(g, x, y);
        text(g, font, value, x + 7, y, RIGHT - HALF - 7, active ? TEXT : QUIET);
    }

    private static void text(GuiGraphicsExtractor g, Font font, String value, int x, int y, int width, int color) {
        if (font.width(value) > width) {
            if (width < 8) return;
            value = font.plainSubstrByWidth(value, width - 7) + "…";
        }
        //? if >=26.1 {
        g.text(font, value, x, y, color, false);
        //?} else {
        /*g.drawString(font, value, x, y, color, false);
        *///?}
    }

    private MalletHud() {}
}
