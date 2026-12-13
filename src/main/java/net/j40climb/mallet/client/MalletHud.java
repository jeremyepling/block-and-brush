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
import net.minecraft.core.Direction;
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
            supplies = p.costs().keySet().stream().sorted(Comparator
                    .<String>comparingInt(id -> Math.max(0, p.costs().get(id) - p.stock().getOrDefault(id, 0))).reversed()
                    .thenComparingInt(id -> -p.costs().get(id)).thenComparing(id -> id))
                    .limit(3).map(id -> Supply.of(p, id)).toList();
        }
        var font = mc.font;
        boolean breaking = p.mode().equals("break");
        boolean line = p.shape().equals("line");
        boolean circle = p.shape().equals("circle");
        boolean extrude = p.shape().equals("extrude");
        boolean placingRoof = p.mode().equals("roof");
        Roof roof = p.roof();
        boolean cone = roof != null && roof.style() == Roof.Style.CONE;
        boolean selected = extrude && !p.selected().isEmpty();
        int points = p.vertices().size();
        boolean drawing = line && points > 0;
        boolean showScroll = selected || circle && adjusting;
        if (line) toggle = drawing ? "add_point" : "start_line";
        if (extrude) toggle = selected ? "add_selection" : "select";
        if (circle) toggle = adjusting ? "move_center" : "set_center";
        if (breaking) toggle = adjusting ? "reposition_corner" : points == 0 ? "first_corner" : "second_corner";
        if (placingRoof) {
            if (adjusting) toggle = "reposition_corner";
            else if (cone) toggle = points == 0 ? "set_center" : "roof_edge";
            else toggle = points == 0 ? "roof_first_corner" : "roof_second_corner";
        }
        boolean adjustable = roof == null && !placingRoof && MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && (adjustable || roof != null);
        boolean moving = adjusting && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = roof == null && (moving || p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0);
        int more = p.costs().size() - supplies.size();
        boolean ready = p.message().isBlank();
        boolean unchanged = edit && p.message().equals("Nothing to change");
        boolean showAction = adjusting || !unchanged && !(ready && (circle || placingRoof || breaking && points > 0));
        int skipped = ready ? p.blocked().size() : 0;
        boolean showRoofControls = roof != null && adjusting;
        boolean coneHint = placingRoof && cone && adjusting;
        boolean roofCount = roof != null && ready && !p.footprint().isEmpty();
        Direction extrudeDirection = extrude ? p.arrows().values().stream().findFirst().orElse(null) : null;
        int body = (showAction ? 12 : 0) + (showScroll ? 12 : 0) + (skipped > 0 ? 12 : 0)
                + (adjustable && adjusting ? (moving && edit ? 50 : 38) : 0)
                + (showRoofControls ? 54 : roof != null ? 12 : 0) + (extrudeDirection != null ? 12 : 0)
                + (coneHint ? 12 : 0) + (roofCount ? 12 : 0)
                + (offset ? 12 : 0)
                + (p.creative() ? 12 : supplies.size() * 18 + (more > 0 ? 12 : 0));
        int accent = !p.blocked().isEmpty() ? MalletGhost.BLOCKED
                : extrude && p.height() >= 0 ? WorkshopOutline.PREVIEW
                : breaking || !placingRoof && p.footprint().isEmpty() || extrude && p.height() < 0
                        ? MalletGhost.CUT : WorkshopOutline.PREVIEW;
        g.fill(6, 6, RIGHT + 6, 38 + body, 0xdc18191b);
        g.fill(6, 6, 8, 38 + body, accent);
        int y = 11;
        control(g, font, attack, toggle, y, adjusting ? WheelPalette.HONEY : QUIET);
        y += 12;
        if (showScroll) {
            text(g, font, label(circle ? "circle_radius" : "extrude_distance"), LEFT, y, RIGHT - LEFT, WheelPalette.HONEY);
            y += 12;
        }
        if (showRoofControls) {
            var active = WorkshopTarget.roofAxis();
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey(), label(active.action));
            roofOptions(g, font, p, active, y + 13);
            y += 54;
        }
        if (coneHint) {
            text(g, font, label("roof_cone_hint"), LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (adjustable && adjusting) {
            String active = WorkshopTarget.activeAxis(p.shape());
            String size = depth ? label("depth") : label("height");
            String action = switch (active) {
                case "height" -> size;
                case "forward" -> label("move");
                case "right" -> label("sideways");
                case "up" -> label("vertical");
                default -> label(active);
            };
            control(g, font, mc.options.keyPickItem, "cycle", y, TEXT, WorkshopTarget.axisKey(), action);
            var options = MalletControls.Axis.options(p.mode());
            int width = (RIGHT - LEFT) / options.size();
            for (int i = 0; i < options.size(); i++) {
                var axis = options.get(i);
                String name = switch (axis) {
                    case WIDTH -> label("width");
                    case HEIGHT -> size;
                    case MOVE -> label("move");
                };
                option(g, font, LEFT + width * i, y + 13, width, name, axis == WorkshopTarget.axis());
            }
            if (moving) {
                choice(g, font, LEFT, y + 27, "", label("forward"), active.equals("forward"));
                if (edit) {
                    choice(g, font, LEFT, y + 39, "Ctrl", label("sideways"), active.equals("right"));
                    choice(g, font, HALF, y + 39, "Alt", label("vertical"), active.equals("up"));
                }
            } else {
                choice(g, font, LEFT, y + 27, "Ctrl", label("preset"), active.equals("preset"));
                if (p.shape().equals("roof"))
                    choice(g, font, HALF, y + 27, "Alt", label("rise") + " " + p.rise(), active.equals("rise"));
            }
            y += moving && edit ? 50 : 38;
        }
        if (showAction) {
            if (!ready) text(g, font, unchanged ? label("adjust") : p.message(), LEFT, y, RIGHT - LEFT, unchanged ? TEXT : WARNING);
            else if (breaking) {
                int count = p.removed().size();
                control(g, font, use, count == 1 ? "remove_one" : "remove_many", y, TEXT, count);
            } else if (line && !drawing) text(g, font, label("line_hint"), LEFT, y, RIGHT - LEFT, TEXT);
            else if (extrude && (!selected || p.height() == 0)) text(g, font, label("extrude_hint"), LEFT, y, RIGHT - LEFT, TEXT);
            else control(g, font, use, line ? p.closing() ? "close_line" : "build_line" : "use", y, TEXT);
            y += 12;
        }
        g.fill(LEFT, y, RIGHT, y + 1, 0x776e736d);
        y += 4;
        String title = mode(p.mode()) + (edit ? " · " + mode(p.shape()) : "");
        if (roof != null) title += "  ·  " + roofStyle(roof);
        if (line) title += "  ·  " + label(points == 1 ? "one_point" : "points", points);
        if (selected || breaking) title += "  ·  " + label("selected", breaking ? p.removed().size() : p.selected().size());
        if (adjustable) title += "  " + p.width() + "×" + (depth ? p.length() : p.height())
                + (p.rise() > 0 ? "  " + label("rise") + " " + p.rise() : "");
        String detail = roof != null ? roofDimensions(p)
                : breaking ? p.width() + "×" + p.height() + "×" + p.length()
                : circle ? label("radius") + " " + p.width()
                : extrude ? label("distance") + " " + signed(p.height())
                : line || placingRoof ? ""
                : label(WorkshopTarget.arrowDirection(p).getSerializedName());
        g.fill(LEFT - 3, y - 2, RIGHT + 3, y + 10, 0xff353535);
        int titleX = LEFT;
        if (roof != null) {
            roofIcon(g, roof.style(), LEFT, y + 1, WheelPalette.HONEY);
            titleX += 15;
        }
        text(g, font, title, titleX, y, RIGHT - titleX - font.width(detail) - 4, WheelPalette.HONEY);
        text(g, font, detail, RIGHT - font.width(detail), y, RIGHT - LEFT, accent);
        y += 12;
        if (roof != null && !showRoofControls) {
            String amounts = label("rise") + " " + roof.rise() + "  ·  "
                    + label("overhang") + " " + roof.overhang() + "  ·  "
                    + label("elevation") + " " + signed(roof.elevation());
            text(g, font, amounts, LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (roofCount) {
            int blocks = p.footprint().size();
            text(g, font, label(blocks == 1 ? "one_block" : "blocks", blocks), LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
        }
        if (extrudeDirection != null) {
            text(g, font, label("direction", label(extrudeDirection.getSerializedName())), LEFT, y, RIGHT - LEFT, accent);
            y += 12;
        }
        if (offset) {
            String xyz = "X " + p.moveX() + "  Y " + p.moveY() + "  Z " + p.moveZ();
            text(g, font, label("offset", xyz), LEFT, y, RIGHT - LEFT, TEXT);
            y += 12;
        }
        if (p.creative()) {
            text(g, font, Component.translatable("brush.builders_workshop.creative").getString(),
                    LEFT, y, RIGHT - LEFT, QUIET);
            y += 12;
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
        if (skipped > 0)
            text(g, font, label(skipped == 1 ? "skip_one" : "skip_many", skipped), LEFT, y, RIGHT - LEFT, WARNING);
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
            option(g, font, x, row, halfWidth, label(axis.action) + " " + roofValue(p, axis), axis == active);
        }
    }

    private static String roofValue(MalletPreview p, MalletControls.RoofAxis axis) {
        var roof = p.roof();
        return switch (axis) {
            case STYLE -> roofStyle(roof);
            case RISE -> Integer.toString(roof.rise());
            case OVERHANG -> Integer.toString(roof.overhang());
            case ROTATION -> label(p.facing().getSerializedName());
            case ELEVATION -> signed(roof.elevation());
        };
    }

    private static String roofDimensions(MalletPreview p) {
        String detail = p.width() > 0 && p.length() > 0 ? p.width() + "×" + p.length() : "";
        if (MalletControls.RoofAxis.rotates(p.roof().style()))
            return (detail.isEmpty() ? "" : detail + "  ·  ") + label(p.facing().getSerializedName());
        return detail;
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
