package net.j40climb.mallet.client;

import java.util.Comparator;
import java.util.List;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.ToolItem;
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
    private static MalletPreview last;
    private static List<Supply> supplies = List.of();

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
        boolean selected = extrude && !p.selected().isEmpty();
        int points = p.vertices().size();
        boolean drawing = line && points > 0;
        boolean showScroll = selected || circle && adjusting;
        if (line) toggle = drawing ? "add_point" : "start_line";
        if (extrude) toggle = selected ? "add_selection" : "select";
        if (circle) toggle = adjusting ? "move_center" : "set_center";
        if (breaking) toggle = adjusting ? "reposition_corner" : points == 0 ? "first_corner" : "second_corner";
        boolean adjustable = MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && adjustable;
        boolean moving = adjusting && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = moving || p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0;
        int more = p.costs().size() - supplies.size();
        boolean ready = p.message().isBlank();
        boolean unchanged = edit && p.message().equals("Nothing to change");
        boolean showAction = adjusting || !unchanged && !(ready && (circle || breaking && points > 0));
        int skipped = ready ? p.blocked().size() : 0;
        int body = (showAction ? 12 : 0) + (showScroll ? 12 : 0) + (skipped > 0 ? 12 : 0)
                + (adjustable && adjusting ? (moving && !edit ? 25 : 37) : 0)
                + (offset ? 12 : 0)
                + (p.creative() ? 12 : supplies.size() * 18 + (more > 0 ? 12 : 0));
        int accent = !p.blocked().isEmpty() ? MalletGhost.BLOCKED
                : extrude && p.height() >= 0 ? WorkshopOutline.PREVIEW
                : breaking || p.footprint().isEmpty() || extrude && p.height() < 0 ? MalletGhost.CUT : WorkshopOutline.PREVIEW;
        g.fill(6, 6, RIGHT + 6, 38 + body, 0xdc18191b);
        g.fill(6, 6, 8, 38 + body, accent);
        int y = 11;
        control(g, font, attack, toggle, y, adjusting ? WheelPalette.HONEY : QUIET);
        y += 12;
        if (showScroll) {
            text(g, font, label(circle ? "circle_radius" : "extrude_height"), LEFT, y, RIGHT - LEFT, WheelPalette.HONEY);
            y += 12;
        }
        if (adjustable && adjusting) {
            String active = WorkshopTarget.activeAxis(p.shape());
            String size = depth ? label("depth") : label("height");
            String action = moving ? label("move") : WorkshopTarget.secondaryAxis() ? size : label("width");
            String next = switch (WorkshopTarget.nextAxis()) {
                case WIDTH -> label("width");
                case HEIGHT -> size;
                case MOVE -> label("move");
            };
            control(g, font, mc.options.keyPickItem, "cycle", y, QUIET, WorkshopTarget.axisKey(), next);
            choice(g, font, LEFT, y + 12, label("scroll"), action,
                    active.equals("width") || active.equals("height") || active.equals("forward"));
            if (moving) {
                choice(g, font, HALF, y + 12, "", label("forward"), active.equals("forward"));
                if (edit) {
                    choice(g, font, LEFT, y + 24, "Ctrl", label("sideways"), active.equals("right"));
                    choice(g, font, HALF, y + 24, "Alt", label("vertical"), active.equals("up"));
                }
            } else {
                choice(g, font, LEFT, y + 24, "Ctrl", label("preset"), active.equals("preset"));
                if (p.shape().equals("roof"))
                    choice(g, font, HALF, y + 24, "Alt", label("rise") + " " + p.rise(), active.equals("rise"));
            }
            y += moving && !edit ? 25 : 37;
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
        if (line) title += "  ·  " + label(points == 1 ? "one_point" : "points", points);
        if (selected || breaking) title += "  ·  " + label("selected", breaking ? p.removed().size() : p.selected().size());
        if (adjustable) title += "  " + p.width() + "×" + (depth ? p.length() : p.height())
                + (p.rise() > 0 ? "  " + label("rise") + " " + p.rise() : "");
        String detail = breaking ? p.width() + "×" + p.height() + "×" + p.length()
                : circle ? label("radius") + " " + p.width()
                : extrude ? label("height") + " " + (p.height() > 0 ? "+" : "") + p.height()
                : line ? ""
                : label(WorkshopTarget.arrowDirection(p).getSerializedName());
        text(g, font, title, LEFT, y, RIGHT - LEFT - font.width(detail) - 4, TEXT);
        text(g, font, detail, RIGHT - font.width(detail), y, RIGHT - LEFT, accent);
        y += 12;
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
