package net.j40climb.mallet.client;

import java.util.Comparator;
import java.util.List;
import net.j40climb.mallet.MalletPreview;
import net.j40climb.mallet.ToolItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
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

    private static String active(Minecraft mc, String shape, boolean moving) {
        //? if >=26.1 {
        return MalletControls.axis(shape, moving, mc.hasShiftDown(), mc.hasControlDown(), mc.hasAltDown());
        //?} else {
        /*return MalletControls.axis(shape, moving, net.minecraft.client.gui.screens.Screen.hasShiftDown(),
                net.minecraft.client.gui.screens.Screen.hasControlDown(), net.minecraft.client.gui.screens.Screen.hasAltDown());
        *///?}
    }

    //? if <26.4 {
    static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
    //?} else {
    /*static void draw(GuiGraphicsExtractor g) {
    *///?}
        var p = WorkshopTarget.preview();
        boolean adjusting = WorkshopTarget.adjusting();
        if (p == null && !adjusting) return;
        var mc = Minecraft.getInstance();
        //? if <26.3 {
        if (mc.options.hideGui) return;
        //?} else {
        /*if (mc.gui.hud.isHidden()) return;
        *///?}
        String toggle = label(adjusting ? "adjusting" : "start_adjust", WorkshopTarget.adjustmentKey());
        if (p == null) {
            // Keep the exit key visible while retargeting or waiting for the next ghost.
            g.fill(6, 6, RIGHT + 6, 25, 0xdc18191b);
            text(g, mc.font, toggle, LEFT, 11, RIGHT - LEFT, WheelPalette.HONEY);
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
        boolean adjustable = MalletControls.adjustable(p.shape()) && p.width() > 0;
        boolean edit = p.mode().equals("edit") && adjustable;
        boolean moving = adjusting && edit && WorkshopTarget.moving();
        boolean depth = p.shape().equals("floor") || p.shape().equals("roof");
        boolean offset = edit && (moving || p.moveX() != 0 || p.moveY() != 0 || p.moveZ() != 0);
        int more = p.costs().size() - supplies.size();
        int body = (adjustable || adjusting ? 12 : 0) + (adjustable && adjusting ? 25 : 0)
                + (offset ? 12 : 0) + (edit && adjusting ? 12 : 0)
                + (p.creative() ? 12 : supplies.size() * 18 + (more > 0 ? 12 : 0));
        int accent = !p.blocked().isEmpty() ? MalletGhost.BLOCKED
                : p.footprint().isEmpty() || p.removed().containsAll(p.footprint()) ? MalletGhost.CUT : WorkshopOutline.PREVIEW;
        g.fill(6, 6, RIGHT + 6, 37 + body, 0xdc18191b);
        g.fill(6, 6, 8, 37 + body, accent);
        String title = mode(p.mode()) + (edit ? " · " + mode(p.shape()) : "");
        if (adjustable && (!adjusting || moving)) title += "  " + p.width() + "×" + (depth ? p.length() : p.height())
                + (p.rise() > 0 ? "  " + label("rise") + " " + p.rise() : "");
        String facing = label(p.facing().getSerializedName());
        text(g, font, title, LEFT, 11, RIGHT - LEFT - font.width(facing) - 4, TEXT);
        text(g, font, facing, RIGHT - font.width(facing), 11, RIGHT - LEFT, accent);
        g.fill(LEFT, 22, RIGHT, 23, 0x776e736d);
        int y = 26;
        if (adjustable || adjusting) {
            text(g, font, toggle, LEFT, y, RIGHT - LEFT, adjusting ? WheelPalette.HONEY : QUIET);
            y += 12;
        }
        if (adjustable && adjusting) {
            String active = active(mc, p.shape(), moving);
            choice(g, font, LEFT, y, label("scroll"), moving ? label("right") : label("width") + " " + p.width(),
                    active.equals(moving ? "right" : "width"));
            choice(g, font, HALF, y, "Shift", moving ? label("up")
                    : depth ? label("depth") + " " + p.length() : label("height") + " " + p.height(),
                    active.equals(moving ? "up" : "height"));
            choice(g, font, LEFT, y + 12, "Ctrl", label(moving ? "forward" : "preset"),
                    active.equals(moving ? "forward" : "preset"));
            if (!moving && p.shape().equals("roof"))
                choice(g, font, HALF, y + 12, "Alt", label("rise") + " " + p.rise(), active.equals("rise"));
            y += 25;
        }
        if (offset) {
            String xyz = "X " + p.moveX() + "  Y " + p.moveY() + "  Z " + p.moveZ();
            text(g, font, label("offset", xyz), LEFT, y, RIGHT - LEFT, TEXT);
            y += 12;
        }
        if (edit && adjusting) {
            String key = mc.options.keyPickItem.getTranslatedKeyMessage().getString();
            text(g, font, key + "  ·  " + label(moving ? "resize" : "move"), LEFT, y, RIGHT - LEFT, QUIET);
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
        boolean ready = p.message().isBlank();
        boolean unchanged = edit && p.message().equals("Nothing to change");
        if (unchanged && !adjusting) return;
        String hint = ready ? label("use", mc.options.keyUse.getTranslatedKeyMessage())
                : unchanged ? label("adjust") : p.message();
        text(g, font, hint, LEFT, y, RIGHT - LEFT, ready || unchanged ? TEXT : WARNING);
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
