package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushMemory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
//? if >=26.1 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** A non-pausing sidebar. Closing it leaves the selection locked. */
final class BrushScreen extends Screen {
    private static final int EDGE = 6, WIDTH = BrushLayout.WIDTH - EDGE * 2, RIGHT = EDGE + WIDTH;
    private static final int PANEL = 0xff202020, LINE = 0xff474747, FACE = 0xff393939, HOVER = 0xff525252;
    private static final int ACCENT = 0xff8de3cc;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffbcbcbc, RED = 0xffff9898;
    private static final List<String> TABS = List.of("paint", "palette", "depth");
    private static final List<String> STYLES = List.of("flat","patches","random","blend","vertical",
            "horizontal","ground","shadow","runoff","depth_only");
    private static final String[] SHAPES = { "stairs", "walls", "slabs" };

    private record Hit(int x, int y, int width, int height, Runnable click) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private SwatchFace swatches;
    private String hovered;
    private BrushSettings trial;
    private boolean sendTrial;
    private final Map<String, ItemStack> items = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private BrushPreview preview;
    private BrushDraft draft;
    private BrushPalette palette;
    private boolean pickingAnchor, gradient;
    private final BrushHistory history = new BrushHistory();
    private String tab, tip;
    private int mouseX, mouseY, page, pickerPage, editing, shape = -1;
    private boolean comparing, dragging, materialsOpen, grayscale, showShapes;
    private String replacement, mixesOrigin;
    private boolean confirmDelete, includePaintSettings;
    private CustomData mixData;
    private List<BrushSettings> mixes = List.of();
    private int mixIndex;
    private int awaiting;
    private List<String> choices = List.of();
    private List<String> costs = List.of();
    private Pigments.Group group;

    BrushScreen(BrushPreview preview) {
        super(Component.translatable("brush.builders_workshop.title"));
        refresh(preview);
        tab = BrushLayout.initialTab(draft.mode);
    }

    void refresh(BrushPreview next) {
        hover(null);
        boolean newSession = preview == null || next.open() && awaiting == 0;
        preview = next;
        if (swatches == null || !swatches.matches(next)) swatches = new SwatchFace(next);
        if (next.creative() && materialsOpen) back();
        costs = HudSupplies.orderedItems(next.creative(), next.costs(), next.stock()).toList();
        hits.clear();
        // Updates and replies are ordered. A -> B -> A must wait for the last A.
        if (awaiting > 0 && --awaiting > 0 && !next.open()) return;
        awaiting = 0;
        boolean replace = replacement != null && !newSession
                && (!replacement.equals("load_colors") || !next.settings().paletteStrip().equals(palette.colors));
        if (replace) history.remember(draft, palette);
        draft = new BrushDraft(next.settings());
        gradient = next.settings().gradient();
        if (newSession || replace) {
            String source = Pigments.swatch(preview.source());
            String start = newSession && WorkshopStates.materials().contains(source) ? source : draft.mix.getFirst();
            palette = new BrushPalette(draft, start);
            palette.inventory = !preview.creative();
            if (newSession) history.begin(draft, palette);
        } else palette.sync(draft);
        if ("load".equals(replacement)) open(BrushLayout.initialTab(draft.mode));
        if ("load_colors".equals(replacement)) open(mixesOrigin);
        replacement = null;
        if ("picker".equals(tab)) {
            if (!pickingAnchor && editing > draft.mix.size()) open("palette");
            else choices();
        }
    }

    private void restore(BrushHistory.Snapshot snapshot, boolean reset) {
        draft = new BrushDraft(snapshot.settings());
        palette = snapshot.palette();
        open(reset ? BrushLayout.initialTab(draft.mode) : currentTab());
        update("restore_preview");
    }

    private void change(Runnable edit) {
        history.remember(draft, palette);
        edit.run();
        update();
    }

    private void update() {
        update("sidebar");
    }

    private void update(String action) {
        hover(null);
        awaiting++;
        var settings = draft.settings();
        gradient = settings.gradient();
        palette.sync(draft);
        BrushNetwork.send(action, preview.id(), settings, BrushClient.editorRequest(minecraft));
    }

    private void command(String action) {
        command(action, null);
    }

    private void command(String action, BrushSettings selected) {
        replacement = switch (action) {
            case "load", "load_colors" -> action;
            default -> null;
        };
        confirmDelete = false;
        if (action.equals("keep")) selectPalette(0);
        boolean refresh = !action.equals("apply");
        if (refresh) awaiting++;
        BrushNetwork.send(action, preview.id(), selected,
                BrushClient.editorRequest(minecraft));
        if (!refresh) onClose();
    }

    private void open(String name) {
        hover(null);
        pickingAnchor = false;
        materialsOpen = false;
        if (name.equals("mixes")) {
            mixesOrigin = currentTab();
            selectPalette(0);
        }
        confirmDelete = false;
        tab = name;
        page = 0;
        shape = -1;
    }

    private String currentTab() {
        return switch (tab) {
            case "picker" -> shape < 0 ? "palette" : "depth";
            case "palette_advanced" -> "palette";
            case "style" -> "paint";
            case "mixes" -> mixesOrigin;
            case "overrides" -> "depth";
            default -> tab;
        };
    }

    private void back() {
        if (confirmDelete) {
            confirmDelete = false;
        } else if (materialsOpen) {
            materialsOpen = false;
            page = pickerPage;
        } else if (tab.equals("picker") && shape >= 0) open("overrides");
        else if (pickingAnchor && editing == 1) open("palette_advanced");
        else if (!TABS.contains(tab)) open(currentTab());
        else minimize();
    }

    private static String label(String key, Object... args) {
        return Component.translatable("brush.builders_workshop." + key, args).getString();
    }

    private ItemStack item(String id) {
        id = Pigments.swatch(id);
        //? if >=26.1 {
        return items.computeIfAbsent(id, key -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(key))));
        //?} else {
        /*return items.computeIfAbsent(id, key -> new ItemStack(BuiltInRegistries.ITEM.get(Identifier.parse(key))));
        *///?}
    }

    private String name(String id) {
        return item(id).getHoverName().getString();
    }

    private String fit(String value, int available) {
        return font.width(value) <= available ? value : font.plainSubstrByWidth(value, available - 7) + "…";
    }

    private void text(GuiGraphicsExtractor g, String value, int x, int y, int color) {
        //? if >=26.1 {
        g.text(font, value, x, y, color, false);
        //?} else {
        /*g.drawString(font, value, x, y, color, false);
        *///?}
    }

    private void center(GuiGraphicsExtractor g, String value, int x, int y, int color) {
        text(g, value, x - font.width(value) / 2, y, color);
    }

    private boolean region(int x, int y, int w, int h, Runnable action) {
        var hit = new Hit(x, y, w, h, action);
        if (action != null) hits.add(hit);
        return hit.over(mouseX, mouseY);
    }

    private boolean button(GuiGraphicsExtractor g, int x, int y, int w, int h, String text,
                           boolean active, Runnable action) {
        boolean hover = region(x, y, w, h, action);
        int face = action == null ? 0xff303030 : hover ? HOVER : active ? LINE : FACE;
        g.fill(x, y, x + w, y + h, face);
        if (active) g.fill(x, y, x + 2, y + h, ACCENT);
        if (!text.isEmpty()) {
            center(g, fit(text, w - 4), x + w / 2, y + (h - 8) / 2, action == null ? 0xff999999 : active ? ACCENT : TEXT);
            if (hover && font.width(text) > w - 4) tip = text;
        }
        return hover;
    }

    private void tab(GuiGraphicsExtractor g, int x, int y, int w, int h, String title, boolean selected,
                     Runnable action, String hint) {
        boolean hover = region(x, y, w, h, action);
        if (hover) g.fill(x, y, x + w, y + h - 2, FACE);
        center(g, fit(title, w - 2), x + w / 2, y + (h - 10) / 2, selected ? ACCENT : hover ? TEXT : QUIET);
        g.fill(x, y + h - 2, x + w, y + h, selected ? ACCENT : LINE);
        if (hover && hint != null) tip = hint;
    }

    private boolean checkbox(GuiGraphicsExtractor g, int x, int y, int w, int h, String title,
                             boolean checked, Runnable toggle) {
        boolean hover = region(x, y, w, h, toggle);
        if (hover && toggle != null) g.fill(x, y, x + w, y + h, FACE);
        int left = x + 2, top = y + (h - 11) / 2;
        int color = toggle == null ? 0xff999999 : hover ? TEXT : QUIET;
        g.fill(left, top, left + 11, top + 11, checked ? ACCENT : color);
        if (checked) {
            for (int i = 0; i < 3; i++) g.fill(left + 2 + i, top + 5 + i, left + 3 + i, top + 7 + i, PANEL);
            for (int i = 1; i <= 4; i++) g.fill(left + 4 + i, top + 7 - i, left + 5 + i, top + 9 - i, PANEL);
        } else g.fill(left + 1, top + 1, left + 10, top + 10, PANEL);
        text(g, fit(title, w - 17), x + 16, y + (h - 8) / 2, checked && toggle != null ? TEXT : color);
        return hover;
    }

    private boolean action(GuiGraphicsExtractor g, int x, int y, int w, String title, Runnable click) {
        return button(g, x, y, w, 17, title, false, click);
    }

    private void counter(GuiGraphicsExtractor g, int y, String field) {
        var scale = BrushSettings.Scale.of(field);
        int value = draft.value(field);
        String key = switch (field) {
            case "depth" -> "amount";
            case "variation" -> "color_variation";
            default -> field;
        };
        icon(g, EDGE, y, BrushIcon.MINUS, value == scale.min ? null : () -> change(() -> draft.adjust(field, -1)));
        icon(g, RIGHT - BrushIcon.BUTTON, y, BrushIcon.PLUS, value == scale.max ? null : () -> change(() -> draft.adjust(field, 1)));
        String number = switch (key) {
            case "range", "color_variation" -> label(key + "_" + value);
            case "weight" -> draft.weight < 0 ? label("legacy") : value + "%";
            default -> value + (scale == BrushSettings.Scale.PERCENT ? "%" : "");
        };
        text(g, fit(label(key), WIDTH - 52 - font.width(number)), EDGE + 24, y + 2, QUIET);
        text(g, number, RIGHT - 24 - font.width(number), y + 2, TEXT);
        g.fill(EDGE + 24, y + 13, RIGHT - 24, y + 15, LINE);
        g.fill(EDGE + 24, y + 13, EDGE + 24 + (WIDTH - 48) * value / scale.max, y + 15, TEXT);
        if (region(EDGE + 19, y, WIDTH - 38, 16, null)) {
            if (key.equals("weight")) tip = label(key + "_hint");
            else if (scale == BrushSettings.Scale.PERCENT) tip = label("scroll");
        }
    }

    private boolean swatch(GuiGraphicsExtractor g, String id, int x, int y, int width, boolean chosen, Runnable action) {
        boolean hover = region(x, y, width, 22, action);
        g.fill(x, y, x + width, y + 22, chosen ? ACCENT : hover ? TEXT : FACE);
        int size = Math.min(20, width - 2);
        int left = x + (width - size) / 2, top = y + (22 - size) / 2;
        // Raw face sprites lose leaf tint and hide the difference between planks and fences.
        if (grayscale) {
            double lightness = swatches.tone(id).l();
            g.fill(left, top, left + size, top + size, BrushLayout.gray(lightness));
            center(g, Long.toString(Math.round(lightness * 100)), x + width / 2, y + 7,
                    lightness > .58 ? 0xff101010 : 0xffffffff);
        } else if (Pigments.shape(id) == BrushSettings.Shape.FULL)
            swatches.draw(g, id, left, top, size);
        else g.item(item(id), x + (width - 16) / 2, y + 3);
        if (hover) {
            tip = name(id) + (preview.creative() ? "" : " · " + label("stock", preview.stock().getOrDefault(Pigments.swatch(id), 0)));
            if (TABS.contains(tab)) tip += "\n" + label("mix_help");
        }
        return hover && action != null;
    }

    private void section(GuiGraphicsExtractor g, int top, String title, Runnable open, String shuffle,
                         Runnable action, String unavailable) {
        int x = RIGHT - BrushIcon.BUTTON;
        int end = x - 5;
        if (title.equals("palette")) {
            int left = x - BrushIcon.BUTTON - 4;
            boolean locked = preview.paletteLocked();
            String actionKey = locked ? "unlock" : "lock";
            boolean hover = button(g, left, top + 1, BrushIcon.BUTTON, BrushIcon.BUTTON, "", locked,
                    awaiting == 0 ? () -> command(actionKey) : null);
            var glyph = locked ? BrushIcon.LOCKED : BrushIcon.UNLOCKED;
            glyph.draw(g, left + 8, top + 9, locked || hover ? ACCENT : TEXT);
            if (hover) tip = label(actionKey) + "\n" + label(actionKey + "_hint");
            end = left - 5;
        }
        String name = fit(label(title).toUpperCase(Locale.ROOT), end - EDGE - 6);
        boolean overTitle = region(EDGE, top, end - EDGE, 18, open);
        text(g, name, EDGE, top + 5, overTitle ? ACCENT : TEXT);
        g.fill(EDGE + font.width(name) + 6, top + 9, end, top + 10, LINE);
        boolean hover = icon(g, x, top + 1, BrushIcon.SHUFFLE, action);
        if (hover) tip = label(shuffle) + (unavailable == null ? "" : "\n" + label(unavailable));
    }

    private boolean icon(GuiGraphicsExtractor g, int x, int y, BrushIcon glyph, Runnable click) {
        return icon(g, x, y, BrushIcon.BUTTON, BrushIcon.BUTTON, glyph, click);
    }

    private boolean icon(GuiGraphicsExtractor g, int x, int y, int width, int height, BrushIcon glyph, Runnable click) {
        boolean hover = button(g, x, y, width, height, "", false, click);
        glyph.draw(g, x + width / 2, y + height / 2, click == null ? 0xff888888 : hover ? ACCENT : TEXT);
        return hover;
    }

    private void strip(GuiGraphicsExtractor g) {
        String reason = emptyInventory() ? "palette_empty" : !BrushLayout.canShuffleColors(palette) ? "no_free_shades" : null;
        section(g, 23, "palette", () -> open("palette"), "shuffle_colors",
                reason == null ? () -> generate(() -> palette.seed++) : null, reason);
        int count = palette.colors.size();
        boolean add = count < BrushSettings.MAX_MIX;
        int stride = BrushLayout.paintStride(count + (add ? 1 : 0));
        int width = Math.min(28, stride - 1);
        for (int i = 0; i < count; i++) {
            int index = i, left = EDGE + i * stride;
            boolean pinned = palette.locked.containsKey(i);
            if (swatch(g, palette.colors.get(i), left, 43, width, pinned, () -> picker(index, -1)) && pinned)
                tip += "\n" + label("pinned");
            if (pinned) {
                g.fill(left + width - 9, 43, left + width, 52, PANEL);
                g.fill(left + width - 7, 45, left + width - 2, 48, ACCENT);
                g.fill(left + width - 5, 48, left + width - 4, 51, ACCENT);
            }
        }
        if (add && icon(g, EDGE + count * stride, 43, width, 22,
                BrushIcon.PLUS, () -> picker(count, -1))) tip = label("add_shade");

        Runnable choosePattern = () -> open("style");
        section(g, 70, "pattern", choosePattern, "shuffle_layout",
                BrushLayout.canShuffle(draft) ? () -> change(() -> draft.seed++) : null, null);
        if (button(g, EDGE, 90, WIDTH, 18, "", false, choosePattern))
            tip = label("pattern") + "\n" + label(switch (style()) {
                case "flat" -> "flat_hint";
                case "depth_only" -> "shape_hint";
                case "vertical", "horizontal" -> "gradient_hint";
                case "random" -> "random_hint";
                default -> "style_help";
            });
        text(g, fit(label(style()), WIDTH - 20), EDGE + 5, 95, TEXT);
        BrushIcon.RIGHT.draw(g, RIGHT - 9, 99, QUIET);
    }

    private int paint(GuiGraphicsExtractor g) {
        int y = BrushLayout.CONTENT_TOP;
        if (draft.mode.equals("depth")) {
            counter(g, y, "depth");
            button(g, EDGE, y + 20, WIDTH, 18, label("choose_shape"), false, () -> open("depth"));
            return y + 38;
        }
        for (String field : BrushSettings.axes(draft.mode, draft.pattern)) {
            counter(g, y, field);
            y += 18;
        }
        if (gradient && draft.mix.size() > 1) {
            if (checkbox(g, EDGE, y, WIDTH, 16, label("reverse"), draft.ordered ? !draft.reversed : draft.reversed,
                    () -> change(() -> draft.reversed = !draft.reversed))) tip = label("reverse_hint");
            y += 18;
        }
        if (style().equals("patches")) {
            counter(g, y, "weight");
            y += 18;
        }
        if (preview.shapes().size() > 1) {
            String filter = label("shape_filter") + " " + label("shape_" + draft.shape.name().toLowerCase(Locale.ROOT)) + " >";
            if (button(g, EDGE, y, WIDTH, 15, filter, false,
                    () -> change(() -> draft.cycleShape(preview.shapes())))) tip = label("shape_filter_hint");
            y += 17;
        }
        if (draft.preserveShape || preview.shapes().stream().anyMatch(shape -> shape != BrushSettings.Shape.FULL)
                || draft.mix.stream().anyMatch(id -> Pigments.shape(id) != BrushSettings.Shape.FULL)) {
            if (checkbox(g, EDGE, y, WIDTH, 16, label("preserve_shape"), draft.preserveShape,
                    () -> change(() -> draft.preserveShape = !draft.preserveShape))) tip = label("preserve_shape_hint");
            y += 17;
        }
        return y;
    }

    private static final int[] HUES = {
            0x262631, 0x838383, 0xf5f3e6, 0x855235, 0xc03e38, 0xe48737, 0xf2d04d,
            0x90bf44, 0x387645, 0x2bb6ae, 0x67bfea, 0x3f57ac, 0x9651c2, 0xe4809e
    };
    private static final List<String> LIGHT = List.of("darker", "same", "lighter");
    private static final List<String> VARIATION = List.of("less", "medium", "more");

    private boolean emptyInventory() {
        return palette.inventory && preview.stock().isEmpty();
    }

    private void generate(Runnable edit) {
        history.remember(draft, palette);
        edit.run();
        if (emptyInventory()) return;
        palette.generate(draft, available(), preview.creative(), swatches);
        update();
    }

    private void palette(GuiGraphicsExtractor g) {
        anchor(g, BrushLayout.CONTENT_TOP, 0, palette.start);
        for (int i = 0; i < HUES.length; i++) {
            int rgb = HUES[i], left = EDGE + i * 12;
            if (region(left, 166, 11, 14, emptyInventory() ? null :
                    () -> generate(() -> palette.color(rgb, available(), preview.creative())))) {
                g.fill(left, 166, left + 11, 180, TEXT);
                tip = label(emptyInventory() ? "palette_empty" : "palette_color");
            }
            g.fill(left + 1, 167, left + 10, 179, 0xff000000 | rgb);
        }

        text(g, fit(label("palette_variation"), 45), EDGE, 209, QUIET);
        for (int i = 0; i < 3; i++) {
            int level = i;
            button(g, EDGE + i * 56, 185, 54, 16, label(LIGHT.get(i)), palette.light == i - 1,
                    emptyInventory() ? null : () -> generate(() -> palette.light = level - 1));
            button(g, EDGE + 46 + i * 40, 205, 39, 16, label(VARIATION.get(i)), palette.variation == i,
                    emptyInventory() ? null : () -> generate(() -> palette.variation = level));
        }
        if (checkbox(g, EDGE, 226, 78, 17, label("inventory"), palette.inventory,
                () -> generate(() -> palette.inventory = !palette.inventory))) tip = label("palette_inventory_hint");
        action(g, EDGE + 80, 226, 86, label("advanced"), () -> open("palette_advanced"));
    }

    private void anchor(GuiGraphicsExtractor g, int y, int index, String id) {
        Runnable pick = () -> picker(index, -1, true);
        if (button(g, EDGE, y, WIDTH, 22, "", false, pick) && id != null) tip = name(id);
        if (id != null) swatch(g, id, EDGE, y, 22, false, pick);
        else BrushIcon.PLUS.draw(g, EDGE + 11, y + 11, TEXT);
        String title = label(index == 0 ? "palette_start" : "palette_end");
        text(g, title, EDGE + 26, y + 7, QUIET);
        int offset = 31 + font.width(title);
        text(g, fit(id == null ? label("palette_optional") : name(id), WIDTH - offset - 13), EDGE + offset, y + 7, TEXT);
        BrushIcon.RIGHT.draw(g, RIGHT - 9, y + 11, QUIET);
    }

    private void resize(int delta) {
        if (!emptyInventory() && palette.canResize(delta)) generate(() -> palette.resize(delta));
    }

    private void paletteAdvanced(GuiGraphicsExtractor g) {
        heading(g, label("palette"));
        anchor(g, 67, 1, palette.end);
        if (icon(g, EDGE, 95, BrushIcon.MINUS,
                emptyInventory() || !palette.canResize(-1) ? null : () -> resize(-1))
                && palette.steps > 2 && !palette.canResize(-1)) tip = label("unpin_last");
        icon(g, RIGHT - BrushIcon.BUTTON, 95, BrushIcon.PLUS,
                emptyInventory() || !palette.canResize(1) ? null : () -> resize(1));
        center(g, label("palette_steps") + "  " + palette.steps, EDGE + WIDTH / 2, 99, TEXT);
        for (var style : PaletteBuilder.Style.values()) {
            String title = label("palette_" + style.name().toLowerCase(Locale.ROOT));
            button(g, EDGE + style.ordinal() * 56, 116, 54, 16, title, palette.style == style,
                    emptyInventory() ? null : () -> generate(() -> palette.style = style));
        }
        paletteLevel(g, 138, "range", palette.range, n -> palette.range = n);
        paletteLevel(g, 158, "color_variation", palette.shift, n -> palette.shift = n);
        paletteLevel(g, 178, "palette_texture", palette.texture, n -> palette.texture = n);
        action(g, EDGE, 199, WIDTH, label("clear_pins"), palette.locked.isEmpty() ? null : () -> {
            history.remember(draft, palette);
            palette.locked.clear();
        });
        g.fill(EDGE, 223, RIGHT, 224, LINE);
        if (checkbox(g, EDGE, 230, WIDTH, 17, label("gray"), grayscale,
                () -> grayscale = !grayscale)) tip = label("gray_hint");
    }

    private void paletteLevel(GuiGraphicsExtractor g, int y, String key, int value, java.util.function.IntConsumer set) {
        icon(g, EDGE, y, BrushIcon.MINUS, emptyInventory() || value == 0 ? null :
                () -> generate(() -> set.accept(value - 1)));
        icon(g, RIGHT - BrushIcon.BUTTON, y, BrushIcon.PLUS, emptyInventory() || value == 2 ? null :
                () -> generate(() -> set.accept(value + 1)));
        String level = label((key.equals("range") ? "range_" : "color_variation_") + value);
        text(g, fit(label(key), WIDTH - 52 - font.width(level)), EDGE + 24, y + 4, QUIET);
        text(g, level, RIGHT - 24 - font.width(level), y + 4, TEXT);
    }

    private String style() {
        return style(draft.mode, draft.pattern);
    }

    private static String style(String mode, String pattern) {
        return switch (mode) {
            case "paint", "single" -> "flat";
            case "depth" -> "depth_only";
            default -> pattern;
        };
    }

    private void heading(GuiGraphicsExtractor g, String title) {
        if (icon(g, EDGE, 46, BrushIcon.BACK, this::back)) tip = label("back");
        center(g, fit(title, WIDTH - 40), EDGE + WIDTH / 2, 50, TEXT);
    }

    private void styles(GuiGraphicsExtractor g) {
        heading(g, label("pattern"));
        for (int i = 0; i < STYLES.size(); i++) {
            String style = STYLES.get(i);
            button(g, EDGE + i % 2 * 84, 64 + i / 2 * 21, 82, 17, label(style), style().equals(style), awaiting > 0 ? null : () -> {
                history.remember(draft, palette);
                if (!draft.ordered) draft.colors(palette.colors);
                draft.mode = switch (style) {
                    case "flat" -> "paint";
                    case "vertical", "horizontal" -> "gradient";
                    case "shadow", "runoff", "ground" -> "weather";
                    case "depth_only" -> "depth";
                    default -> "texture";
                };
                draft.pattern = style.equals("flat") || style.equals("depth_only") ? "patches" : style;
                if (draft.mode.equals("depth") && draft.depth == 0) draft.depth = BrushSettings.DEFAULT_DEPTH;
                open(draft.mode.equals("depth") ? "depth" : "paint");
                update();
            });
        }
    }

    private void depth(GuiGraphicsExtractor g) {
        center(g, label("depth_hint"), EDGE + WIDTH / 2, 144, QUIET);
        counter(g, 161, "depth");
        for (int i = 0; i < SHAPES.length; i++) {
            int bit = 1 << i, x = EDGE + 56 * i;
            boolean enabled = (draft.mask & bit) != 0;
            if (checkbox(g, x, 184, 54, 19, label(SHAPES[i]), enabled,
                    () -> change(() -> draft.mask ^= bit))) tip = label("toggle_depth");
            String id = draft.overrides[i];
            String value = !enabled ? label("off") : id.isEmpty() ? label("auto") : name(id);
            center(g, fit(value, 53), x + 27, 208, QUIET);
            if (region(x, 205, 54, 14, null)) tip = value;
        }
        button(g, EDGE, 244, WIDTH, 15, label("advanced"), false, () -> open("overrides"));
    }

    private void overrides(GuiGraphicsExtractor g) {
        heading(g, label("overrides"));
        for (int i = 0; i < SHAPES.length; i++) {
            int index = i, y = 68 + 20 * i;
            String id = draft.overrides[i];
            text(g, label(SHAPES[i]), EDGE + 4, y + 5, QUIET);
            button(g, EDGE + 57, y, 109, 18, id.isEmpty() ? label("auto") : name(id),
                    false, () -> picker(-1, index));
        }
        checkbox(g, EDGE, 133, WIDTH, 17, label("similar"), draft.similar,
                () -> change(() -> draft.similar = !draft.similar));
    }

    private void picker(int index, int override) {
        picker(index, override, false);
    }

    private void picker(int index, int override, boolean anchor) {
        open("picker");
        pickingAnchor = anchor;
        editing = index;
        shape = override;
        group = shape < 0 ? Pigments.Group.SIMILAR : Pigments.Group.ALL;
        choices();
    }

    private String sample() {
        if (pickingAnchor) return editing == 0 || palette.end == null ? palette.start : palette.end;
        return palette.colors.get(editing < palette.colors.size() ? editing : 0);
    }

    private boolean offersShapes() {
        return shape < 0 && group == Pigments.Group.ALL && draft.shape == BrushSettings.Shape.ALL;
    }

    private Set<String> available() {
        var available = new HashSet<String>();
        if (palette.inventory) preview.stock().forEach((id, count) -> { if (count > 0) available.add(id); });
        return available;
    }

    int choiceIndex(String id) {
        return tab.equals("picker") && group == Pigments.Group.ALL ? choices.indexOf(id) : -1;
    }

    private void choices() {
        var available = available();
        if (palette.inventory && available.isEmpty()) choices = List.of();
        else if (shape < 0) {
            choices = Pigments.suggestions(sample(), available, draft.shape, preview.creative(), group, swatches);
            if (offersShapes()) choices = BrushLayout.visibleBlocks(choices, showShapes);
        } else choices = WorkshopStates.shapes(1 << shape).stream().filter(id -> !palette.inventory || available.contains(id))
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()).toList();
    }

    private void replace(BrushDraft target, String id) {
        if (shape < 0) {
            // Hover must never pin a block or change the anchors of the live palette.
            var colors = target == draft ? palette : palette.copy();
            colors.replace(target, editing, id);
        } else {
            target.overrides[shape] = id;
            if (!id.isEmpty()) target.mask |= 1 << shape;
        }
    }

    private void choose(String id) {
        if (pickingAnchor) {
            generate(() -> palette.anchor(editing == 0, id));
            open(editing == 0 ? "palette" : "palette_advanced");
            return;
        }
        change(() -> replace(draft, id));
        open(shape < 0 ? "palette" : "overrides");
    }

    private void move(int delta) {
        change(() -> palette.move(draft, editing, editing + delta));
        editing += delta;
        choices();
    }

    private void hover(String id) {
        if (Objects.equals(hovered, id)) return;
        hovered = id;
        if (trial != null) BrushClient.restoreSwatch();
        trial = null;
        sendTrial = false;
        if (id == null) return;
        var candidate = new BrushDraft(draft.settings());
        replace(candidate, id);
        var settings = candidate.settings();
        if (settings.equals(preview.settings())) return;
        trial = settings;
        sendTrial = true;
    }

    @Override public void tick() {
        // Coalesce pointer movement within a tick. A stationary cursor sends just one request.
        if (sendTrial) {
            sendTrial = false;
            BrushNetwork.send("swatch", preview.id(), trial);
        }
    }

    boolean accepts(BrushPreview result) {
        return "picker".equals(tab) && !materialsOpen && !comparing && awaiting == 0
                && preview.id() == result.id() && result.settings().equals(trial);
    }

    private int paginate(GuiGraphicsExtractor g, int count, int capacity) {
        int last = Math.max(0, (count - 1) / capacity);
        page = Math.clamp(page, 0, last);
        if (last == 0) return 0;
        int y = panelHeight() - BrushLayout.PAGER;
        icon(g, EDGE, y, 37, 16, BrushIcon.LEFT, page == 0 ? null : () -> page--);
        icon(g, RIGHT - 37, y, 37, 16, BrushIcon.RIGHT, page == last ? null : () -> page++);
        center(g, (page + 1) + " / " + (last + 1), EDGE + WIDTH / 2, y + 4, QUIET);
        return page * capacity;
    }

    private void groupTab(GuiGraphicsExtractor g, int x, int w, Pigments.Group option) {
        String key = "picker_" + option.name().toLowerCase(Locale.ROOT);
        tab(g, x, 67, w, 17, label(key), group == option, () -> {
            group = option;
            page = 0;
            choices();
        }, label(key + "_hint"));
    }

    private void picker(GuiGraphicsExtractor g) {
        if (icon(g, EDGE, 48, BrushIcon.BACK, this::back)) tip = label("back");
        checkbox(g, EDGE + 40, 48, 74, 16, label("inventory"), palette.inventory, () -> {
            palette.inventory = !palette.inventory;
            page = 0;
            choices();
        });
        boolean removable = pickingAnchor ? editing == 1 && palette.end != null
                : editing < draft.mix.size() && draft.mix.size() > 1;
        button(g, EDGE + 118, 48, 48, 16, label(shape < 0 ? "remove" : "auto"), false,
                shape >= 0 ? () -> choose("") : !removable ? null : pickingAnchor ? () -> choose(null) : () -> {
                    change(() -> palette.remove(draft, editing));
                    open("palette");
                });
        if (!pickingAnchor && shape < 0 && editing < palette.colors.size()) {
            int y = panelHeight() - BrushLayout.PAGER - BrushLayout.PICKER_CONTROLS;
            boolean pinned = palette.locked.containsKey(editing);
            if (button(g, EDGE, y, 82, 16, label(pinned ? "palette_unpin" : "palette_pin"), pinned, () -> {
                history.remember(draft, palette);
                palette.toggle(editing);
                open("palette");
            })) tip = label("pin_hint");
            if (icon(g, EDGE + 84, y, 40, 16, BrushIcon.LEFT, editing > 0 ? () -> move(-1) : null))
                tip = label("move_left");
            if (icon(g, EDGE + 126, y, 40, 16, BrushIcon.RIGHT, editing + 1 < palette.colors.size() ? () -> move(1) : null))
                tip = label("move_right");
        }
        if (shape < 0) {
            groupTab(g, EDGE, 46, Pigments.Group.SIMILAR);
            groupTab(g, EDGE + 48, 44, Pigments.Group.SHADES);
            groupTab(g, EDGE + 94, 38, Pigments.Group.VALUE);
            groupTab(g, EDGE + 134, 32, Pigments.Group.ALL);
        } else center(g, label(SHAPES[shape]), EDGE + WIDTH / 2, 72, QUIET);
        int top = BrushLayout.PICKER_TOP;
        if (offersShapes()) {
            text(g, label("results", choices.size()), EDGE, 91, QUIET);
            if (checkbox(g, RIGHT - 84, 87, 84, 17, label("show_shapes"), showShapes, () -> {
                showShapes = !showShapes;
                page = 0;
                choices();
            })) tip = label("show_shapes_hint");
            top = BrushLayout.ALL_TOP;
        }
        int capacity = BrushLayout.pickerRows(panelHeight(), top) * 7;
        int start = paginate(g, choices.size(), capacity);
        if (choices.isEmpty()) center(g, label(palette.inventory ? "empty" : "no_choices"), EDGE + WIDTH / 2, top + 7, QUIET);
        String underPointer = null;
        for (int i = 0; i < capacity && start + i < choices.size(); i++) {
            String id = choices.get(start + i);
            int x = EDGE + (i % 7) * 24, y = top + i / 7 * 23;
            boolean inMix = shape < 0 ? draft.mix.contains(id) : draft.overrides[shape].equals(id);
            boolean disabled = !pickingAnchor && shape < 0 && inMix && editing == draft.mix.size();
            boolean selected = pickingAnchor ? id.equals(editing == 0 ? palette.start : palette.end)
                    : shape < 0 ? editing < palette.colors.size() && palette.colors.get(editing).equals(id) : inMix;
            if (swatch(g, id, x, y, 22, selected, disabled ? null : () -> choose(id))) underPointer = id;
        }
        hover(awaiting == 0 && !pickingAnchor ? underPointer : null);
    }

    private void costs(GuiGraphicsExtractor g, int contentEnd) {
        int capacity = BrushLayout.costRows(panelHeight(), contentEnd, materialsOpen);
        if (materialsOpen) heading(g, label("materials"));
        if (capacity == 0 || costs.isEmpty()) return;
        int start = materialsOpen ? paginate(g, costs.size(), capacity) : 0;
        int rows = Math.min(costs.size() - start, capacity);
        int top = materialsOpen ? 68 : panelHeight() - BrushLayout.FOOTER - 14 - rows * 18;
        if (!materialsOpen) g.fill(EDGE, top - 5, RIGHT, top - 4, LINE);
        text(g, label("material"), EDGE, top, QUIET);
        String spend = label("spend");
        text(g, spend, RIGHT - font.width(spend), top, QUIET);
        for (int i = 0; i < rows; i++) {
            String id = costs.get(start + i);
            int y = top + 12 + i * 18;
            int amount = preview.costs().get(id);
            int missing = BrushDraft.missing(preview, id);
            String number = amount < 0 ? label("refund", -amount) : amount + "/" + preview.stock().getOrDefault(id, 0);
            int numberWidth = font.width(number);
            String full = name(id);
            g.item(item(id), EDGE, y);
            text(g, fit(full, WIDTH - 23 - numberWidth), EDGE + 20, y + 4, TEXT);
            text(g, number, RIGHT - numberWidth, y + 4, missing > 0 ? RED : TEXT);
            if (region(EDGE, y, WIDTH, 18, null))
                tip = full + (missing > 0 ? " · " + label("missing", missing) : "");
        }
    }

    // Including paint settings is a choice for this load only.
    private void selectPalette(int index) {
        mixIndex = index;
        confirmDelete = false;
        includePaintSettings = false;
    }

    private void savedPalettes(GuiGraphicsExtractor g) {
        heading(g, label("mixes"));
        // The held stack already syncs on save and delete. Decode only when its data changes.
        var brush = minecraft.player.getMainHandItem();
        var data = brush.get(DataComponents.CUSTOM_DATA);
        if (data != mixData) {
            mixData = data;
            var updated = BrushMemory.mixes(brush);
            if (!updated.equals(mixes)) {
                mixes = updated;
                selectPalette(Math.clamp(mixIndex, 0, Math.max(0, mixes.size() - 1)));
            }
        }
        boolean ready = awaiting == 0;
        var saved = mixes.isEmpty() ? null : mixes.get(mixIndex);
        if (saved != null) {
            if (mixes.size() > 1) {
                icon(g, EDGE, 70, BrushIcon.LEFT, ready && mixIndex > 0 ? () -> selectPalette(mixIndex - 1) : null);
                icon(g, RIGHT - BrushIcon.BUTTON, 70, BrushIcon.RIGHT,
                        ready && mixIndex + 1 < mixes.size() ? () -> selectPalette(mixIndex + 1) : null);
                center(g, (mixIndex + 1) + " / " + mixes.size(), EDGE + WIDTH / 2, 74, QUIET);
            }
            var colors = saved.paletteStrip();
            String pattern = label(style(saved.mode(), saved.pattern()));
            String first = colors.getFirst();
            String title = WorkshopStates.validSwatch(first) ? name(first) : label("missing_block");
            text(g, fit(title, WIDTH - font.width(pattern) - 8), EDGE, 90, TEXT);
            text(g, pattern, RIGHT - font.width(pattern), 90, QUIET);
            int stride = BrushLayout.paintStride(colors.size());
            int width = Math.min(28, stride - 1);
            for (int i = 0; i < colors.size(); i++) {
                String id = colors.get(i);
                int x = EDGE + i * stride;
                if (WorkshopStates.validSwatch(id)) swatch(g, id, x, 103, width, false, null);
                else {
                    if (button(g, x, 103, width, 22, "?", false, null)) tip = label("missing_mix", id);
                }
            }

            String missing = WorkshopStates.unavailable(saved,false);
            if (checkbox(g, EDGE, 132, WIDTH, 17, label("include_settings"), includePaintSettings,
                    ready && missing == null ? () -> includePaintSettings = !includePaintSettings : null))
                tip = missing == null ? label("include_settings_hint") : label("missing_mix", missing);
            String unavailable = includePaintSettings ? missing : WorkshopStates.unavailable(saved,true);
            if (action(g, EDGE, 155, WIDTH, label("load"), ready && unavailable == null
                    ? () -> command(includePaintSettings ? "load" : "load_colors",saved) : null))
                tip = unavailable != null ? label("missing_mix", unavailable)
                        : label(includePaintSettings ? "load_hint" : "load_colors_hint");
        } else {
            center(g, label("empty_mix"), EDGE + WIDTH / 2, 105, TEXT);
            center(g, label("save_first"), EDGE + WIDTH / 2, 122, QUIET);
        }

        g.fill(EDGE, 181, RIGHT, 182, LINE);
        boolean same = mixes.contains(preview.settings());
        boolean full = mixes.size() >= BrushMemory.MAX_MIXES;
        String save = same ? "saved" : full ? "mixes_full" : "keep";
        if (action(g, EDGE, 190, WIDTH, label(save), ready && !same && !full ? () -> command("keep") : null))
            tip = label(full && !same ? "mixes_full_hint" : "save_hint");
        if (saved == null) return;
        if (confirmDelete) {
            center(g, label("delete_question"), EDGE + WIDTH / 2, 217, TEXT);
            action(g, EDGE, 230, 81, label("no_delete"), () -> confirmDelete = false);
            action(g, EDGE + 85, 230, 81, label("delete"), ready ? () -> command("delete_mix",saved) : null);
        } else if (action(g, EDGE, 230, WIDTH, label("delete_mix"), ready ? () -> confirmDelete = true : null))
            tip = label("delete_hint");
    }

    private void footer(GuiGraphicsExtractor g) {
        int y = panelHeight() - BrushLayout.FOOTER;
        boolean pending = awaiting > 0;
        int missing = BrushDraft.missing(preview);
        boolean ready = !pending && preview.message().isBlank() && missing == 0 && !preview.blocks().isEmpty();
        String message = pending ? label("pending")
                : !preview.message().isBlank() ? preview.message() :
                missing != 0 ? label("missing", missing)
                : currentTab().equals("palette") && emptyInventory() ? label("palette_empty")
                : currentTab().equals("palette") && new HashSet<>(palette.colors).size() < palette.colors.size()
                ? label("palette_limited") : "";
        int space = WIDTH;
        if (!preview.creative() && !materialsOpen) {
            String title = label("materials") + "  >";
            int buttonWidth = Math.min(WIDTH / 2, font.width(title) + 8);
            if (action(g, EDGE, y, buttonWidth, title, () -> {
                materialsOpen = true;
                pickerPage = page;
                page = 0;
            })) tip = label("materials_hint");
            space -= buttonWidth + 4;
        }
        String status = fit(message, space);
        text(g, status, RIGHT - font.width(status), y + 4, pending ? QUIET : RED);
        if (!message.isEmpty() && region(RIGHT - space, y, space, 17, null)) tip = message;
        center(g, BrushClient.compareHint().getString(), EDGE + WIDTH / 2, y + 19, QUIET);
        g.fill(EDGE, y + 28, RIGHT, y + 29, LINE);
        boolean canRestore = !pending && history.hasPrevious();
        if (button(g, EDGE, y + 32, 80, 17, label("previous"), false,
                canRestore ? () -> restore(history.previous(), false) : null)) tip = label("previous_hint");
        if (button(g, EDGE + 84, y + 32, 82, 17, label("reset"), false,
                !pending && history.canReset() ? () -> restore(history.reset(draft, palette), true) : null)) tip = label("reset_hint");
        boolean hover = region(EDGE, y + 53, WIDTH, 17, ready ? () -> command("apply") : null);
        g.fill(EDGE, y + 53, RIGHT, y + 70, !ready ? 0xff303030 : hover ? 0xffffffff : ACCENT);
        center(g, fit(label("apply", preview.blocks().size()), WIDTH - 4), EDGE + WIDTH / 2, y + 58, ready ? PANEL : QUIET);
        if (hover) tip = !ready && !message.isEmpty() ? message : label("apply_hint");
    }

    BrushPreview preview() { return preview; }

    // Keep the crosshair visible even at the minimum GUI width.
    float scale() {
        return BrushLayout.scale(width, height);
    }

    int panelHeight() {
        return Math.max(BrushLayout.MIN_HEIGHT, (int) (height / scale()));
    }

    @Override
    //? if >=26.4 {
    /*public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int x = g.mouseX(), y = g.mouseY();
    *///?} else {
    //? if >=26.1 {
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {}
    //?} else {
    /*public void renderBackground(GuiGraphicsExtractor g, int x, int y, float tick) {}
    *///?}
    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float tick) {
    //?}
        mouseX = (int) (x / scale());
        mouseY = (int) (y / scale());
        tip = null;
        hits.clear();
        if (comparing) {
            g.centeredText(font, label("before", HudShortcut.label(BrushClient.compareKey())), width / 2, 10, TEXT);
            return;
        }
        //? if >=26.1 {
        g.pose().pushMatrix().scale(scale(), scale());
        //?} else {
        /*g.pose().pushPose();
        g.pose().scale(scale(), scale(), 1);
        *///?}
        g.fill(0, 0, RIGHT + EDGE, panelHeight(), PANEL);
        g.fill(RIGHT + EDGE - 1, 0, RIGHT + EDGE, panelHeight(), LINE);
        boolean main = !materialsOpen && TABS.contains(tab);
        String palettes = label("mixes");
        int buttonWidth = Math.min(100, font.width(palettes) + 8);
        int titleWidth = WIDTH - 20 - (main ? buttonWidth + 4 : 0);
        if (main && button(g, RIGHT - 20 - buttonWidth, 4, buttonWidth, 16, palettes, false,
                awaiting == 0 ? () -> open("mixes") : null)) tip = label("mixes_hint");
        String title = !materialsOpen && tab.equals("picker") && shape < 0 ? name(sample()) : preview.label();
        String header = font.width(title) > titleWidth && title.endsWith(" blocks")
                ? title.substring(0, title.length() - " blocks".length()) : title;
        if (main && font.width(header) > titleWidth && title.contains(" · "))
            header = title.substring(title.lastIndexOf(" · ") + 3);
        text(g, fit(header, titleWidth), EDGE, 8, TEXT);
        if (region(EDGE, 4, titleWidth, 16, null)) tip = title + "\n" + label("scroll");
        if (icon(g, RIGHT - BrushIcon.BUTTON, 4, BrushIcon.CLOSE, this::minimize)) tip = label("close");
        if (main) strip(g);
        int tabsY = main ? BrushLayout.TABS_TOP : 23;
        g.fill(EDGE, tabsY + 18, RIGHT, tabsY + 20, LINE);
        int tabWidth = (WIDTH - 2) / TABS.size();
        for (int i = 0; i < TABS.size(); i++) {
            String key = TABS.get(i);
            int left = EDGE + (tabWidth + 2) * i;
            tab(g, left, tabsY, tabWidth, 20, label(key), currentTab().equals(key), () -> open(key), null);
        }
        if (materialsOpen) costs(g, 0);
        else switch (tab) {
            case "paint" -> costs(g, paint(g));
            case "palette" -> { palette(g); costs(g, 243); }
            case "mixes" -> savedPalettes(g);
            case "palette_advanced" -> { paletteAdvanced(g); costs(g, 247); }
            case "style" -> styles(g);
            case "depth" -> { depth(g); costs(g, 259); }
            case "overrides" -> { overrides(g); costs(g, 150); }
            case "picker" -> picker(g);
        }
        footer(g);
        if (tip != null) {
            String[] lines = tip.split("\n");
            int tx = RIGHT + EDGE + 6, ty = Math.clamp(mouseY, 4, panelHeight() - 5 - 11 * lines.length);
            int available = (int)(width / scale()) - tx - 10;
            int longest = 0;
            for (int i = 0; i < lines.length; i++) {
                lines[i] = fit(lines[i], available);
                longest = Math.max(longest, font.width(lines[i]));
            }
            g.fill(tx, ty - 3, tx + longest + 8, ty + 11 * lines.length + 1, PANEL);
            for (int i = 0; i < lines.length; i++) text(g, lines[i], tx + 4, ty + 11 * i, TEXT);
        }
        //? if >=26.1 {
        g.pose().popMatrix();
        //?} else {
        /*g.pose().popPose();
        *///?}
    }

    // Replacements and mode changes must finish before the next editor command.
    private boolean switchingMode() {
        return replacement != null || awaiting > 0 && !preview.settings().wheelMode().equals(BrushSettings.wheelMode(draft.mode));
    }

    @Override
    //? if >=26.1 {
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (BrushClient.compareKey().matchesMouse(event)) return compare(true);
        double x = event.x(), y = event.y();
        int button = event.button();
    //?} else {
    /*public boolean mouseClicked(double x, double y, int button) {
        if (BrushClient.compareKey().matchesMouse(button)) return compare(true);
    *///?}
        if (!BrushLayout.acceptsClick(button, comparing)) return false;
        if (switchingMode()) return true;
        for (Hit hit : hits) {
            if (hit.over(x / scale(), y / scale())) {
                hover(null);
                hit.click.run();
                hits.clear();
                return true;
            }
        }
        dragging = x / scale() >= RIGHT + EDGE;
        return dragging;
    }

    @Override
    //? if >=26.1 {
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
    //?} else {
    /*public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    *///?}
        if (!dragging || minecraft.player == null) return false;
        minecraft.player.turn(dx * 3, dy * 3);
        return true;
    }

    @Override
    //? if >=26.1 {
    public boolean mouseReleased(MouseButtonEvent event) {
        if (BrushClient.compareKey().matchesMouse(event)) return compare(false);
    //?} else {
    /*public boolean mouseReleased(double x, double y, int button) {
        if (BrushClient.compareKey().matchesMouse(button)) return compare(false);
    *///?}
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || comparing) return false;
        if (switchingMode() || tab.equals("mixes") && !materialsOpen) return true;
        hover(null);
        int delta = vertical > 0 ? 1 : -1;
        if (x / scale() < RIGHT + EDGE && (tab.equals("picker") || materialsOpen)) page -= delta;
        else if (currentTab().equals("palette") && x / scale() < RIGHT + EDGE) resize(delta);
        else if (tab.equals("paint") && style().equals("patches") && x / scale() < RIGHT + EDGE
                && y / scale() >= BrushLayout.CONTENT_TOP + 36 && y / scale() < BrushLayout.CONTENT_TOP + 52) {
            change(() -> draft.adjust("weight", delta));
        } else {
            change(() -> draft.adjust(currentTab().equals("depth") || draft.mode.equals("depth") ? "depth" : "intensity",delta));
        }
        return true;
    }

    @Override
    //? if >=26.1 {
    public boolean keyPressed(KeyEvent event) {
        if (BrushClient.compareKey().matches(event)) return compare(true);
        int key = event.key();
    //?} else {
    /*public boolean keyPressed(int key, int scan, int modifiers) {
        if (BrushClient.compareKey().matches(key, scan)) return compare(true);
    *///?}
        if (key == InputConstants.KEY_ESCAPE) {
            back();
            return true;
        }
        //? if >=26.1 {
        return super.keyPressed(event);
        //?} else {
        /*return super.keyPressed(key, scan, modifiers);
        *///?}
    }

    @Override
    //? if >=26.1 {
    public boolean keyReleased(KeyEvent event) {
        return BrushClient.compareKey().matches(event) ? compare(false) : super.keyReleased(event);
    }
    //?} else {
    /*public boolean keyReleased(int key, int scan, int modifiers) {
        return BrushClient.compareKey().matches(key, scan) ? compare(false) : super.keyReleased(key, scan, modifiers);
    }
    *///?}

    private boolean compare(boolean held) {
        if (held) hover(null);
        BrushClient.compare(comparing = held);
        return true;
    }

    private void minimize() {
        onClose();
    }

    @Override public void removed() {
        hover(null);
        BrushClient.compare(false);
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }
}
