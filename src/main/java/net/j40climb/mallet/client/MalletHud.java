package net.j40climb.mallet.client;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.edit.Roof;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Aiming never opens a screen. Keep the crosshair, hotbar and vanilla action bar clear. */
final class MalletHud {
    static final Identifier ID = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, "mallet_preview");
    private static final int LEFT = 12, RIGHT = 210, HALF = 112;
    private static final int TEXT = WheelPalette.LABEL, QUIET = 0xffc6c5bc, WARNING = 0xffff9991;
    private static final List<Roof.Style> STYLES = List.of(Roof.Style.values());
    private static MalletPreview last;
    private static List<Supply> supplies = List.of();
    private static final Map<Roof.Style, List<String>> ROOF_ICONS = Map.of(
            Roof.Style.GABLE, List.of("     #", "    ###", "   #####", "  #######", " #########", "###########"),
            Roof.Style.HIP, List.of("   #####", "  ##.####", " ##.####.#", "##.####.###", "###########", ""),
            Roof.Style.CONE, List.of("     #", "    ###", "    ###", "   #####", "  #######", "   #####"),
            Roof.Style.SHED, List.of("         ##", "       ####", "     ######", "   ########", " ##########", "###########"),
            Roof.Style.FLAT, List.of("", "", "", "##       ##", "###########", "###########"));

    private record Supply(ItemStack stack, int cost, int held) {
        static Supply of(MalletPreview p, String id) {
            //? if >=26.1 {
            var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
            //?} else {
            /*var item = BuiltInRegistries.ITEM.get(Identifier.parse(id));
            *///?}
            return new Supply(new ItemStack(item), p.costs().get(id), p.stock().getOrDefault(id, 0));
        }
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
        if (p == null && !adjusting && !brush) return;
        var mc = Minecraft.getInstance();
        //? if <26.3 {
        if (mc.options.hideGui) return;
        //?} else {
        /*if (mc.gui.hud.isHidden()) return;
        *///?}
        var attack = mc.options.keyAttack;
        var use = mc.options.keyUse;
        if (brush) {
            var selected = BrushClient.selection();
            if (selected == null && WorkshopTarget.lines().isEmpty()) return;
            int bottom = selected == null ? 49 : 53;
            g.fill(6, 6, RIGHT + 6, bottom, 0xdc18191b);
            g.fill(6, 6, 8, bottom, WorkshopOutline.PREVIEW);
            control(g, mc.font, attack, selected == null ? "select" : "toggle_surface", 11, TEXT);
            if (selected == null) control(g, mc.font, mc.options.keyPickItem, "sample", 23, QUIET);
            control(g, mc.font, use, BrushClient.ready() ? "use" : "paint", selected == null ? 35 : 23, WheelPalette.HONEY);
            if (selected != null) {
                g.fill(LEFT, 35, RIGHT, 36, 0x776e736d);
                text(g, mc.font, selected.label(), LEFT, 39, RIGHT - LEFT, TEXT);
            }
            return;
        }
        String toggle = adjusting ? "release" : "anchor";
        if (p == null) {
            // Keep release visible while waiting for the adjusted preview.
            g.fill(6, 6, RIGHT + 6, 25, 0xdc18191b);
            control(g, mc.font, attack, toggle, 11, WheelPalette.HONEY);
            return;
        }
        if (last != p) {
            last = p;
            // Show shortages first, then required items, then refunds. IDs break ties consistently.
            supplies = p.creative() ? List.of() : p.costs().keySet().stream().sorted(Comparator
                    .<String>comparingInt(id -> Math.max(0, p.costs().get(id) - p.stock().getOrDefault(id, 0))).reversed()
                    .thenComparingInt(id -> -p.costs().get(id)).thenComparing(id -> id))
                    .limit(3).map(id -> Supply.of(p, id)).toList();
        }
        var font = mc.font;
        boolean breaking = p.mode().equals("break");
        boolean movingBox = p.mode().equals("move");

        boolean line = p.shape().equals("line");
        boolean circle = p.shape().equals("circle");
        boolean extrude = p.shape().equals("extrude");
        boolean placingRoof = p.mode().equals("roof");
        Roof roof = p.roof();
        boolean cone = roof != null && roof.style() == Roof.Style.CONE;
        boolean selected = extrude && !p.selected().isEmpty();
        boolean switchAxis = movingBox && adjusting || selected;
        int points = p.vertices().size();
        boolean drawing = line && points > 0;
        if (line) toggle = drawing ? "add_point" : "start_line";
        if (extrude) toggle = selected ? "add_selection" : "select_group";
        if (circle) toggle = adjusting ? "move_center" : "set_center";
        if (breaking || movingBox || placingRoof)
            toggle = MalletHudState.cornerAction(adjusting, points);
        boolean adjustable = roof == null && !placingRoof && MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && (adjustable || roof != null);
        if (edit && roof != null && !adjusting) toggle = "edit_roof";
        boolean moving = adjusting && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = roof == null && (p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0);
        int more = p.creative() ? 0 : p.costs().size() - supplies.size();
        boolean ready = p.message().isBlank();
        boolean unchanged = (edit || movingBox) && p.message().equals("Nothing to change");
        var impact = MalletImpact.of(p.mode(), p.footprint().size(), p.placements().size(),
                p.removed().size(), p.blocked().size(), p.message());
        boolean warning = !ready && !unchanged && impact.skipped() == 0;
        boolean coneHint = placingRoof && cone && adjusting;
        var hud = MalletHudState.of(p.mode(), adjusting, points, p.selected().size(), p.height(),
                adjustable || roof != null, ready, offset);
        boolean modifiers = hud.cycle() && adjustable && (!moving || edit);
        int controlHeight = 24 + (hud.cycle() || switchAxis ? 12 : 0) + (hud.scroll().isEmpty() ? 0 : 12)
                + (modifiers ? 12 : 0) + (coneHint ? 12 : 0);
        int y = section(g, font, 6, "controls", hud.cancel() ? label("cancel") : "", controlHeight);
        control(g, font, attack, toggle, y, TEXT);
        control(g, font, use, hud.use(), y + 12, hud.enabled() ? TEXT : 0xff999999);
        y += 24;
        if (hud.cycle()) {
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey());
            y += 12;
        } else if (switchAxis) {
            control(g, font, mc.options.keyPickItem, "switch_move_axis", y, TEXT, WorkshopTarget.axisKey());
            y += 12;
        }
        if (!hud.scroll().isEmpty()) {
            var motion = WorkshopTarget.motionAxis();
            String hint = motion == null ? label(hud.scroll()) : motion.name() + "  " +
                    label(motion == net.minecraft.core.Direction.Axis.Y ? "scroll_vertical" : "scroll_push_pull");
            text(g, font, hint, LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (modifiers) {
            String active = WorkshopTarget.activeAxis(p.shape());
            if (moving) {
                choice(g, font, LEFT, y, "Ctrl", label("sideways"), active.equals("right"));
                choice(g, font, HALF, y, "Alt", label("vertical"), active.equals("up"));
            } else {
                choice(g, font, LEFT, y, "Ctrl", label("preset"), active.equals("preset"));
                if (p.shape().equals("roof"))
                    choice(g, font, HALF, y, "Alt", label("rise"), active.equals("rise"));
            }
            y += 12;
        }
        if (coneHint) {
            text(g, font, label("roof_cone_hint"), LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }

        int stateHeight = 12 + (roof != null ? hud.cycle() ? 42 : 12 : hud.cycle() ? 15 : 0)
                + (offset ? 12 : 0) + (warning ? 12 : 0);
        y = section(g, font, y + 4, "state", label(hud.stage()), stateHeight);
        String title = edit && roof != null ? mode("roof") : mode(p.mode());
        if (roof != null) title += "  ·  " + roofStyle(roof);
        if (line) title += "  ·  " + label(points == 1 ? "one_point" : "points", points);
        if (selected || hud.cornerBox()) title += "  ·  " + label("selected", breaking ? p.removed().size() : p.selected().size());
        String detail = roof != null || adjustable ? p.width() + "×" + (depth ? p.length() : p.height())
                : hud.cornerBox() ? p.width() + "×" + p.height() + "×" + p.length()
                : circle ? label("radius") + " " + p.width()
                : extrude ? label("distance") + " " + signed(p.height()) : "";
        if (adjustable && p.rise() > 0) detail += "  " + label("rise") + " " + p.rise();
        int titleX = LEFT;
        if (roof != null) {
            roofIcon(g, roof.style(), LEFT, y + 1, WheelPalette.HONEY);
            titleX += 15;
        }
        text(g, font, title, titleX, y, RIGHT - titleX - font.width(detail) - 4, WheelPalette.HONEY);
        text(g, font, detail, RIGHT - font.width(detail), y, RIGHT - LEFT, TEXT);
        y += 12;
        if (hud.cycle() && roof != null) {
            roofOptions(g, font, p, WorkshopTarget.roofAxis(), y + 2);
            y += 42;
        } else if (hud.cycle()) {
            var options = MalletControls.Axis.options(p.mode());
            int width = (RIGHT - LEFT) / options.size();
            for (int i = 0; i < options.size(); i++) {
                var axis = options.get(i);
                String name = switch (axis) {
                    case WIDTH -> label("width");
                    case HEIGHT -> label(depth ? "depth" : "height");
                    case MOVE -> label("move");
                };
                option(g, font, LEFT + width * i, y + 2, width, name, axis == WorkshopTarget.axis());
            }
            y += 15;
        } else if (roof != null) {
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
        if (warning) {
            text(g, font, p.message(), LEFT, y, RIGHT - LEFT, WARNING);
            y += 12;
        }

        if (((breaking || movingBox) && !hud.cornerBox()) || !impact.visible(p.creative())) return;
        String changes = impact.place() > 0 ? label("place_count", impact.place()) : "";
        if (impact.remove() > 0)
            changes += (changes.isEmpty() ? "" : "  /  ") + label("remove_count", impact.remove());
        int materials = p.creative() ? 0 : supplies.isEmpty() ? 12 : supplies.size() * 18 + (more > 0 ? 12 : 0);
        int replaced = p.moveReplacements().size();
        int resourceHeight = materials + (impact.hasDetails() ? 12 : 0) + (replaced > 0 ? 12 : 0);
        y = section(g, font, y + 4, "resources", changes, resourceHeight);
        if (replaced > 0) {
            text(g,font,label("replace_count",replaced),LEFT,y,RIGHT - LEFT,WARNING);
            y += 12;
        }
        if (impact.hasDetails()) {
            if (impact.skipped() > 0)
                text(g, font, label(impact.skipped() == 1 ? "skip_one" : "skip_many", impact.skipped()),
                        LEFT, y, RIGHT - LEFT, WheelPalette.HONEY);
            if (impact.obstructed() > 0)
                text(g, font, label("blocked_count", impact.obstructed()), LEFT, y, RIGHT - LEFT, WARNING);
            if (impact.retained() > 0)
                text(g, font, label("unchanged_count", impact.retained()), LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (p.creative()) return;
        if (supplies.isEmpty()) {
            String status = unchanged || !ready ? "no_change" : !hud.enabled() ? "pending_cost" : "no_cost";
            text(g, font, label(status), LEFT, y, RIGHT - LEFT, QUIET);
        } else {
            for (var s : supplies) {
                String amount = s.cost < 0 ? Component.translatable("brush.builders_workshop.refund", -s.cost).getString()
                        : label("supply", s.cost, s.held);
                int x = RIGHT - font.width(amount);
                g.item(s.stack, LEFT, y - 1);
                text(g, font, s.stack.getHoverName().getString(), LEFT + 19, y + 3, x - LEFT - 23, TEXT);
                text(g, font, amount, x, y + 3, RIGHT - LEFT, s.cost > s.held ? WARNING : QUIET);
                y += 18;
            }
            if (more > 0) {
                text(g, font, label("more", more), LEFT, y, RIGHT - LEFT, QUIET);
                y += 12;
            }
        }
    }

    private static int section(GuiGraphicsExtractor g, Font font, int top, String key, String status, int height) {
        g.fill(6, top, RIGHT + 6, top + 13, 0xf0353535);
        if (height > 0) g.fill(6, top + 13, RIGHT + 6, top + 18 + height, 0xdc18191b);
        text(g, font, label(key), LEFT, top + 3, RIGHT - LEFT - font.width(status) - 4, TEXT);
        text(g, font, status, RIGHT - font.width(status), top + 3, RIGHT - LEFT, QUIET);
        return top + 17;
    }

    private static String roofStyle(Roof roof) {
        return label("roof_" + roof.style().name().toLowerCase(Locale.ROOT));
    }

    private static void option(GuiGraphicsExtractor g, Font font, int x, int y, int width, String name, boolean active) {
        if (active) g.fill(x, y - 2, x + width - 1, y + 10, WheelPalette.HONEY);
        int pad = Math.max(2, (width - font.width(name)) / 2);
        text(g, font, name, x + pad, y, width - 4, active ? 0xff221b10 : QUIET);
    }

    private static void roofOptions(GuiGraphicsExtractor g, Font font, MalletPreview p,
                                    MalletControls.RoofAxis active, int y) {
        var style = p.roof().style();
        int width = (RIGHT - LEFT) / STYLES.size();
        for (int i = 0; i < STYLES.size(); i++) {
            var candidate = STYLES.get(i);
            int x = LEFT + width * i;
            boolean current = candidate == style;
            option(g, font, x, y, width, label("roof_" + candidate.name().toLowerCase(Locale.ROOT)),
                    current && active == MalletControls.RoofAxis.STYLE);
            if (current) g.fill(x, y + 9, x + width - 1, y + 10, WheelPalette.HONEY);
        }
        int halfWidth = (RIGHT - LEFT) / 2;
        var settings = MalletControls.RoofAxis.options(style);
        for (int i = 1; i < settings.size(); i++) {
            var axis = settings.get(i);
            int x = LEFT + (i - 1) % 2 * halfWidth;
            int row = y + 14 + (i - 1) / 2 * 14;
            option(g, font, x, row, halfWidth, (label(axis.action) + " " + roofValue(p, axis)).stripTrailing(), axis == active);
        }
    }

    private static String roofValue(MalletPreview p, MalletControls.RoofAxis axis) {
        var roof = p.roof();
        return switch (axis) {
            case STYLE -> roofStyle(roof);
            case RISE -> Integer.toString(roof.rise());
            case OVERHANG -> Integer.toString(roof.overhang());
            case ROTATION -> "";
            case ELEVATION -> signed(roof.elevation());
        };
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

    // Resolve the actual binding so swapped mouse buttons and keyboard remaps stay accurate.
    private static void control(GuiGraphicsExtractor g, Font font, KeyMapping binding, String key,
                                int y, int color, Object... suffix) {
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
        text(g, font, key + "  " + name, x, y, RIGHT - HALF, active ? WheelPalette.HONEY : QUIET);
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
