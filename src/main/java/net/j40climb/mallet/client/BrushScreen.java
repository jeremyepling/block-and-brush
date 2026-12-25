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
    private List<BrushPalette.Suggestion> suggestions;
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
    private boolean loadingColors;
    private CustomData mixData;
    private final BrushPaletteList savedList = new BrushPaletteList();
    private int dragOffset = -1;
    private int awaiting;
    private List<String> choices = List.of();
    private List<String> costs = List.of();
    private Pigments.Group group;

    BrushScreen(BrushPreview preview) {
        super(Component.translatable("brush.block_and_brush.title"));
        refresh(preview);
        tab = BrushLayout.initialPage(draft.mode);
    }

    void refresh(BrushPreview next) {
        hover(null);
        boolean newSession = preview == null || next.open() && awaiting == 0;
        if (preview == null || !preview.stock().equals(next.stock()) || preview.creative() != next.creative())
            suggestions = null;
        preview = next;
        if (swatches == null || !swatches.matches(next)) swatches = new SwatchFace(next);
        if (next.creative() && materialsOpen) back();
        costs = HudSupplies.orderedItems(next.creative(), next.costs(), next.stock()).toList();
        hits.clear();
        // Updates and replies are ordered. A -> B -> A must wait for the last A.
        if (awaiting > 0 && --awaiting > 0 && !next.open()) return;
        awaiting = 0;
        boolean replace = loadingColors && !newSession
                && !next.settings().paletteStrip().equals(palette.colors);
        if (replace) history.remember(draft, palette);
        draft = new BrushDraft(next.settings());
        gradient = next.settings().gradient();
        if (newSession || replace) {
            String source = Pigments.swatch(preview.source());
            String start = newSession && WorkshopStates.materials().contains(source) ? source : draft.mix.getFirst();
            suggestions = null;
            palette = new BrushPalette(draft, start);
            palette.inventory = !preview.creative();
            if (newSession) history.begin(draft, palette);
        } else {
            if (!palette.colors.equals(next.settings().paletteStrip())) suggestions = null;
            palette.sync(draft);
        }
        if (loadingColors) open("home");
        loadingColors = false;
        if ("picker".equals(tab)) {
            if (!pickingAnchor && editing > draft.mix.size()) open("home");
            else choices();
        }
    }

    private void restore(BrushHistory.Snapshot snapshot, boolean reset) {
        boolean samePattern = draft.mode.equals(snapshot.settings().mode())
                && draft.pattern.equals(snapshot.settings().pattern());
        draft = new BrushDraft(snapshot.settings());
        palette = snapshot.palette();
        suggestions = null;
        if (reset) open(BrushLayout.initialPage(draft.mode));
        else if (tab.equals("depth") || tab.equals("pattern_advanced") && samePattern) open(tab);
        else open("home");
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
        loadingColors = action.equals("load_colors");
        savedList.confirming = false;
        if (action.equals("keep")) savedList.open();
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
        if (name.equals("mixes")) savedList.open();
        if (!name.equals("home")) suggestions = null;
        savedList.confirming = false;
        dragOffset = -1;
        tab = name;
        page = 0;
        shape = -1;
    }

    private void back() {
        if (savedList.confirming) {
            savedList.confirming = false;
        } else if (materialsOpen) {
            materialsOpen = false;
            page = pickerPage;
        } else if (tab.equals("picker") && shape >= 0) open("overrides");
        else if (pickingAnchor) open("palette_advanced");
        else if (tab.equals("overrides")) open("depth");
        else if (!tab.equals("home")) open("home");
        else minimize();
    }

    private static String label(String key, Object... args) {
        return Component.translatable("brush.block_and_brush." + key, args).getString();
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
            if (key.equals("reach")) tip = label(draft.pattern + "_reach_hint");
            else if (key.equals("weight") || key.equals("size")) tip = label(key + "_hint");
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
            if (tab.equals("home")) tip += "\n" + label("mix_help");
        }
        return hover && action != null;
    }

    private boolean icon(GuiGraphicsExtractor g, int x, int y, BrushIcon glyph, Runnable click) {
        return icon(g, x, y, BrushIcon.BUTTON, BrushIcon.BUTTON, glyph, click);
    }

    private boolean icon(GuiGraphicsExtractor g, int x, int y, int width, int height, BrushIcon glyph, Runnable click) {
        boolean hover = button(g, x, y, width, height, "", false, click);
        glyph.draw(g, x + width / 2, y + height / 2, click == null ? 0xff888888 : hover ? ACCENT : TEXT);
        return hover;
    }

    private void swatchStrip(GuiGraphicsExtractor g, BrushPalette.Suggestion shuffle) {
        int y = BrushLayout.SWATCH_TOP;
        int lock = RIGHT - 2 * BrushIcon.BUTTON - 4;
        boolean locked = preview.paletteLocked();
        String actionKey = locked ? "unlock" : "lock";
        boolean hover = button(g, lock, y - 19, BrushIcon.BUTTON, BrushIcon.BUTTON, "", locked,
                awaiting == 0 ? () -> command(actionKey) : null);
        var glyph = locked ? BrushIcon.LOCKED : BrushIcon.UNLOCKED;
        glyph.draw(g, lock + 8, y - 11, locked || hover ? ACCENT : TEXT);
        if (hover) tip = label(actionKey) + "\n" + label(actionKey + "_hint");
        text(g, label("palette"), EDGE, y - 15, TEXT);
        action(g, EDGE + 74, y - 20, 51, label("edit"), () -> open("palette_advanced"));
        if (icon(g, RIGHT - BrushIcon.BUTTON, y - 19, BrushIcon.SHUFFLE,
                shuffle == null ? null : () -> useSuggestion(shuffle))) {
            tip = label("shuffle_colors");
            if (shuffle == null) tip += "\n" + label(emptyInventory() ? "palette_empty" : "no_free_shades");
        }
        int count = palette.colors.size();
        boolean add = count < BrushSettings.MAX_MIX;
        int stride = BrushLayout.paintStride(count + (add ? 1 : 0));
        int width = Math.min(28, stride - 1);
        for (int i = 0; i < count; i++) {
            int index = i, left = EDGE + i * stride;
            boolean pinned = palette.locked.containsKey(i);
            if (swatch(g, palette.colors.get(i), left, y, width, pinned, () -> picker(index, -1)) && pinned)
                tip += "\n" + label("pinned");
            if (pinned) {
                g.fill(left + width - 9, y, left + width, y + 9, PANEL);
                g.fill(left + width - 7, y + 2, left + width - 2, y + 5, ACCENT);
                g.fill(left + width - 5, y + 5, left + width - 4, y + 8, ACCENT);
            }
        }
        if (add && icon(g, EDGE + count * stride, y, width, 22,
                BrushIcon.PLUS, () -> picker(count, -1))) tip = label("add_shade");
    }

    private void pattern(GuiGraphicsExtractor g) {
        int top = BrushLayout.PATTERN_TOP;
        boolean shuffle = BrushLayout.canShuffle(draft);
        text(g, label("pattern"), EDGE, top + 6, TEXT);
        int left = EDGE + 49;
        int width = RIGHT - left - (shuffle ? BrushIcon.BUTTON + 6 : 0);
        if (button(g, left, top, width, 20, "", false, () -> open("style")))
            tip = label("pattern") + "\n" + label(switch (style()) {
                case "flat" -> "flat_hint";
                case "depth_only" -> "shape_hint";
                case "vertical", "horizontal" -> "gradient_hint";
                case "random" -> "random_hint";
                default -> "style_help";
            });
        text(g, fit(label(style()), width - 20), left + 5, top + 6, TEXT);
        BrushIcon.RIGHT.draw(g, left + width - 9, top + 10, QUIET);
        if (shuffle && icon(g, RIGHT - BrushIcon.BUTTON, top + 2, BrushIcon.SHUFFLE,
                () -> change(() -> draft.seed++))) tip = label("shuffle_layout");

        int y = BrushLayout.PATTERN_SETTINGS;
        if (BrushControls.hasReach(draft.mode, draft.pattern)) counter(g, y, "reach");
        if (gradient && draft.mix.size() > 1) {
            if (checkbox(g, EDGE, y, WIDTH, 16, label("reverse"), draft.ordered ? !draft.reversed : draft.reversed,
                    () -> change(() -> draft.reversed = !draft.reversed))) tip = label("reverse_hint");
        }
        if (!BrushControls.advanced(draft.mode, draft.pattern).isEmpty()) {
            button(g, EDGE, y + BrushLayout.SETTING_STEP, WIDTH, 17, label("advanced"), false,
                    () -> open("pattern_advanced"));
        }
    }

    private void patternAdvanced(GuiGraphicsExtractor g) {
        heading(g, label("pattern_advanced", label(style())));
        int y = BrushLayout.ADVANCED_SETTINGS;
        for (String field : BrushControls.advanced(draft.mode, draft.pattern)) {
            counter(g, y, field);
            y += BrushLayout.SETTING_STEP;
        }
        costs(g, y);
    }

    private void shapeSettings(GuiGraphicsExtractor g) {
        int y = 177;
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
    }

    private static final int[] HUES = {
            0x262631, 0x838383, 0xf5f3e6, 0x855235, 0xc03e38, 0xe48737, 0xf2d04d,
            0x90bf44, 0x387645, 0x2bb6ae, 0x67bfea, 0x3f57ac, 0x9651c2, 0xe4809e
    };
    private boolean emptyInventory() {
        return palette.inventory && preview.stock().isEmpty();
    }

    private void generate(Runnable edit) {
        suggestions = null;
        history.remember(draft, palette);
        edit.run();
        if (emptyInventory()) return;
        palette.generate(draft, available(), preview.creative(), swatches);
        update();
    }

    List<String> suggestedColors(int row) {
        return suggestions.get(row).colors();
    }

    private void useSuggestion(BrushPalette.Suggestion option) {
        suggestions = null;
        change(() -> palette.choose(draft, option));
    }

    private void home(GuiGraphicsExtractor g) {
        // Rebuild only when the palette, inventory or generation settings change.
        if (suggestions == null) suggestions = palette.suggestions(available(), preview.creative(), swatches);
        swatchStrip(g, suggestions.isEmpty() ? null : suggestions.getFirst());
        for (int i = 0; i < HUES.length; i++) {
            int rgb = HUES[i], left = EDGE + i * 12;
            if (region(left, 70, 11, 14, emptyInventory() ? null :
                    () -> generate(() -> palette.color(rgb, available(), preview.creative())))) {
                g.fill(left, 70, left + 11, 84, TEXT);
                tip = label(emptyInventory() ? "palette_empty" : "palette_color");
            }
            g.fill(left + 1, 71, left + 10, 83, 0xff000000 | rgb);
        }
        for (var scheme : PaletteBuilder.Scheme.values()) {
            String key = "scheme_" + scheme.name().toLowerCase(Locale.ROOT);
            if (button(g, EDGE + 56 * scheme.ordinal(), 88, 54, 17, label(key), palette.scheme == scheme,
                    emptyInventory() ? null : () -> {
                        if (scheme != palette.scheme) generate(() -> palette.scheme = scheme);
                    })) tip = label(key + "_hint");
        }
        for (int i = 0; i < suggestions.size(); i++) {
            var option = suggestions.get(i);
            int top = BrushLayout.SUGGESTIONS_TOP + i * 20;
            if (button(g, EDGE, top, WIDTH, 18, "", false, () -> useSuggestion(option)))
                tip = label("try_palette");
            int stride = Math.min(22, (WIDTH - 4) / option.colors().size());
            for (int j = 0; j < option.colors().size(); j++) {
                String id = option.colors().get(j);
                int x = EDGE + 2 + j * stride;
                if (grayscale) {
                    g.fill(x, top + 1, x + 16, top + 17, BrushLayout.gray(swatches.tone(id).l()));
                } else if (Pigments.shape(id) == BrushSettings.Shape.FULL) {
                    swatches.draw(g, id, x, top + 1, 16);
                } else g.item(item(id), x, top + 1);
                if (region(x, top + 1, 16, 16, null)) tip = name(id) + "\n" + label("try_palette");
            }
        }
        if (suggestions.isEmpty()) center(g, fit(label(emptyInventory() ? "palette_empty" : "no_options"),
                WIDTH), EDGE + WIDTH / 2, 133, QUIET);
        g.fill(EDGE, 169, RIGHT, 170, LINE);
        pattern(g);
        int y = BrushLayout.DEPTH_TOP;
        if (button(g, EDGE, y, WIDTH, 18, "", false, () -> open("depth"))) tip = label("depth_hint");
        text(g, label("depth"), EDGE + 5, y + 5, TEXT);
        String value = draft.depth + "%";
        text(g, value, RIGHT - 19 - font.width(value), y + 5, QUIET);
        BrushIcon.RIGHT.draw(g, RIGHT - 9, y + 9, QUIET);
        costs(g, y + 18);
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
        anchor(g, 42, 0, palette.anchor(true));
        if (palette.scheme == PaletteBuilder.Scheme.GRADIENT) anchor(g, 67, 1, palette.anchor(false));
        if (icon(g, EDGE, 95, BrushIcon.MINUS,
                emptyInventory() || !palette.canResize(-1) ? null : () -> resize(-1))
                && palette.steps > 2 && !palette.canResize(-1)) tip = label("unpin_last");
        icon(g, RIGHT - BrushIcon.BUTTON, 95, BrushIcon.PLUS,
                emptyInventory() || !palette.canResize(1) ? null : () -> resize(1));
        center(g, label("palette_steps") + "  " + palette.steps, EDGE + WIDTH / 2, 99, TEXT);
        if (palette.scheme == PaletteBuilder.Scheme.GRADIENT) gradientControls(g);
        action(g, EDGE, 199, WIDTH, label("clear_pins"), palette.locked.isEmpty() ? null : () -> {
            history.remember(draft, palette);
            palette.locked.clear();
        });
        g.fill(EDGE, 223, RIGHT, 224, LINE);
        if (checkbox(g, EDGE, 230, WIDTH, 17, label("gray"), grayscale,
                () -> grayscale = !grayscale)) tip = label("gray_hint");
        if (checkbox(g, EDGE, 251, WIDTH, 17, label("inventory"), palette.inventory,
                () -> generate(() -> palette.inventory = !palette.inventory))) tip = label("palette_inventory_hint");
    }

    private void gradientControls(GuiGraphicsExtractor g) {
        for (var style : PaletteBuilder.Style.values()) {
            String title = label("palette_" + style.name().toLowerCase(Locale.ROOT));
            button(g, EDGE + style.ordinal() * 56, 116, 54, 16, title, palette.style == style,
                    emptyInventory() ? null : () -> generate(() -> palette.style = style));
        }
        paletteLevel(g, 138, "range", palette.range, n -> palette.range = n);
        paletteLevel(g, 158, "color_variation", palette.shift, n -> palette.shift = n);
        paletteLevel(g, 178, "palette_texture", palette.texture, n -> palette.texture = n);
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
        return switch (draft.mode) {
            case "paint", "single" -> "flat";
            case "depth" -> "depth_only";
            default -> draft.pattern;
        };
    }

    private void heading(GuiGraphicsExtractor g, String title) {
        if (icon(g, EDGE, 25, BrushIcon.BACK, this::back)) tip = label("back");
        center(g, fit(title, WIDTH - 40), EDGE + WIDTH / 2, 29, TEXT);
    }

    private void styles(GuiGraphicsExtractor g) {
        heading(g, label("pattern"));
        shapeSettings(g);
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
                open(BrushLayout.initialPage(draft.mode));
                update();
            });
        }
    }

    private void depth(GuiGraphicsExtractor g) {
        heading(g, label("depth"));
        center(g, label("depth_hint"), EDGE + WIDTH / 2, 63, QUIET);
        counter(g, 80, "depth");
        for (int i = 0; i < SHAPES.length; i++) {
            int bit = 1 << i, x = EDGE + 56 * i;
            boolean enabled = (draft.mask & bit) != 0;
            if (checkbox(g, x, 103, 54, 19, label(SHAPES[i]), enabled,
                    () -> change(() -> draft.mask ^= bit))) tip = label("toggle_depth");
            String id = draft.overrides[i];
            String value = !enabled ? label("off") : id.isEmpty() ? label("auto") : name(id);
            center(g, fit(value, 53), x + 27, 127, QUIET);
            if (region(x, 124, 54, 14, null)) tip = value;
        }
        button(g, EDGE, 163, WIDTH, 15, label("advanced"), false, () -> open("overrides"));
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
        if (pickingAnchor) return editing == 0 || palette.anchor(false) == null ? palette.anchor(true) : palette.anchor(false);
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
            open("palette_advanced");
            return;
        }
        change(() -> replace(draft, id));
        open(shape < 0 ? "home" : "overrides");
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
        if (icon(g, EDGE, 25, BrushIcon.BACK, this::back)) tip = label("back");
        checkbox(g, EDGE + 40, 48, 74, 16, label("inventory"), palette.inventory, () -> {
            palette.inventory = !palette.inventory;
            page = 0;
            choices();
        });
        boolean removable = pickingAnchor ? editing == 1 && palette.anchor(false) != null
                : editing < draft.mix.size() && draft.mix.size() > 1;
        button(g, EDGE + 118, 48, 48, 16, label(shape < 0 ? "remove" : "auto"), false,
                shape >= 0 ? () -> choose("") : !removable ? null : pickingAnchor ? () -> choose(null) : () -> {
                    change(() -> palette.remove(draft, editing));
                    open("home");
                });
        if (!pickingAnchor && shape < 0 && editing < palette.colors.size()) {
            int y = panelHeight() - BrushLayout.PAGER - BrushLayout.PICKER_CONTROLS;
            boolean pinned = palette.locked.containsKey(editing);
            if (button(g, EDGE, y, 82, 16, label(pinned ? "palette_unpin" : "palette_pin"), pinned, () -> {
                history.remember(draft, palette);
                palette.toggle(editing);
                open("home");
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
            boolean selected = pickingAnchor ? id.equals(palette.anchor(editing == 0))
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

    private void savedPalettes(GuiGraphicsExtractor g) {
        heading(g, label("mixes"));
        // The held stack already syncs on save and delete. Decode only when its data changes.
        var brush = minecraft.player.getMainHandItem();
        var data = brush.get(DataComponents.CUSTOM_DATA);
        if (data != mixData) {
            mixData = data;
            savedList.update(BrushMemory.mixes(brush));
        }
        boolean ready = awaiting == 0;
        var saved = savedList.visibleSelection();
        if (savedList.size() == 0) {
            center(g, label("empty_mix"), EDGE + WIDTH / 2, 127, TEXT);
            center(g, label("save_first"), EDGE + WIDTH / 2, 144, QUIET);
        }
        for (int i = savedList.first(); i < savedList.end(); i++) {
            savedRow(g, i, savedList.get(i) == saved, ready);
        }
        if (savedList.size() > BrushPaletteList.ROWS) {
            int top = savedList.thumbTop(), height = savedList.thumbHeight();
            g.fill(RIGHT - 6, BrushPaletteList.TOP, RIGHT, BrushPaletteList.TOP + BrushPaletteList.HEIGHT, LINE);
            g.fill(RIGHT - 6, top, RIGHT, top + height, QUIET);
            region(RIGHT - 8, BrushPaletteList.TOP, 8, BrushPaletteList.HEIGHT, ready ? () -> {
                dragOffset = mouseY >= top && mouseY < top + height ? mouseY - top : height / 2;
                savedList.drag(mouseY - dragOffset);
            } : null);
        }

        g.fill(EDGE, 218, RIGHT, 219, LINE);
        String missing = saved == null ? null : WorkshopStates.unavailable(saved, true);
        if (action(g, EDGE, 224, 81, label("load"), ready && saved != null && missing == null
                ? () -> command("load_colors", saved) : null))
            tip = missing != null ? label("missing_mix", missing) : label("load_colors_hint");
        boolean same = savedList.containsColors(preview.settings().paletteStrip());
        boolean full = savedList.size() >= BrushMemory.MAX_MIXES;
        if (action(g, EDGE + 85, 224, 81, label("keep"), ready && !same && !full ? () -> command("keep") : null))
            tip = label(same ? "saved" : full ? "mixes_full_hint" : "save_hint");
        if (savedList.confirming && saved != null) {
            center(g, label("delete_question"), EDGE + WIDTH / 2, 247, TEXT);
            action(g, EDGE, 259, 81, label("no_delete"), () -> savedList.confirming = false);
            action(g, EDGE + 85, 259, 81, label("delete"), ready ? () -> command("delete_mix", saved) : null);
        } else if (action(g, EDGE, 259, WIDTH, label("delete_mix"), ready && saved != null
                ? () -> savedList.confirming = true : null)) tip = label("delete_hint");
    }

    private void savedRow(GuiGraphicsExtractor g, int index, boolean selected, boolean ready) {
        int y = BrushPaletteList.TOP + (index - savedList.first()) * BrushPaletteList.STRIDE;
        button(g, EDGE, y, WIDTH - 10, 26, "", selected, ready ? () -> savedList.select(index) : null);
        var colors = savedList.get(index).paletteStrip();
        int stride = Math.min(22, (WIDTH - 16) / colors.size());
        for (int i = 0; i < colors.size(); i++) {
            String id = colors.get(i);
            int x = EDGE + 5 + i * stride;
            if (WorkshopStates.validSwatch(id)) swatch(g, id, x, y + 2, stride - 1, false, null);
            else if (button(g, x, y + 2, stride - 1, 22, "?", false, null)) tip = label("missing_mix", id);
        }
    }

    private void footer(GuiGraphicsExtractor g) {
        int y = panelHeight() - BrushLayout.FOOTER;
        boolean pending = awaiting > 0;
        int missing = BrushDraft.missing(preview);
        boolean ready = !pending && preview.message().isBlank() && missing == 0 && !preview.blocks().isEmpty();
        String message = pending ? label("pending")
                : !preview.message().isBlank() ? preview.message() :
                missing != 0 ? label("missing", missing)
                : tab.equals("home") && emptyInventory() ? label("palette_empty")
                : tab.equals("home") && new HashSet<>(palette.colors).size() < palette.colors.size()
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
        if (button(g, EDGE, y + 32, 62, 17, label("previous"), false,
                canRestore ? () -> restore(history.previous(), false) : null)) tip = label("previous_hint");
        if (button(g, EDGE + 66, y + 32, 100, 17, label("reset"), false,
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
        boolean main = !materialsOpen && tab.equals("home");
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
        if (region(EDGE, 4, titleWidth, 16, null)) tip = title;
        if (icon(g, RIGHT - BrushIcon.BUTTON, 4, BrushIcon.CLOSE, this::minimize)) tip = label("close");
        g.fill(EDGE, 21, RIGHT, 22, LINE);
        if (materialsOpen) costs(g, 0);
        else switch (tab) {
            case "home" -> home(g);
            case "mixes" -> savedPalettes(g);
            case "palette_advanced" -> { paletteAdvanced(g); costs(g, 268); }
            case "style" -> styles(g);
            case "pattern_advanced" -> patternAdvanced(g);
            case "depth" -> { depth(g); costs(g, 178); }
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
        return loadingColors || awaiting > 0 && !preview.settings().wheelMode().equals(BrushSettings.wheelMode(draft.mode));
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
        // The pointer may have moved since the last frame, especially on a scrollbar click.
        mouseX = (int) (x / scale());
        mouseY = (int) (y / scale());
        for (Hit hit : hits) {
            if (hit.over(mouseX, mouseY)) {
                hover(null);
                hit.click.run();
                hits.clear();
                return true;
            }
        }
        dragging = mouseX >= RIGHT + EDGE;
        return dragging;
    }

    @Override
    //? if >=26.1 {
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double y = event.y();
    //?} else {
    /*public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    *///?}
        if (dragOffset >= 0) {
            savedList.drag(y / scale() - dragOffset);
            hits.clear();
            return true;
        }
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
        dragOffset = -1;
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || comparing) return false;
        if (switchingMode()) return true;
        if (tab.equals("mixes") && !materialsOpen) {
            if (awaiting == 0 && x / scale() < RIGHT + EDGE) {
                savedList.scroll(vertical);
                hits.clear();
            }
            return true;
        }
        hover(null);
        // A click can arrive before the next frame rebuilds the rows after scrolling.
        hits.clear();
        int delta = vertical > 0 ? 1 : -1;
        boolean sidebar = x / scale() < RIGHT + EDGE;
        if (materialsOpen || tab.equals("picker")) {
            if (sidebar) page -= delta;
        } else if (tab.equals("palette_advanced") || tab.equals("home") && y / scale() < BrushLayout.PATTERN_TOP) {
            if (sidebar) resize(delta);
        } else if (tab.equals("depth")) {
            change(() -> draft.adjust("depth", delta));
        } else if (sidebar && tab.equals("pattern_advanced")) {
            var axes = BrushControls.advanced(draft.mode, draft.pattern);
            double row = (y / scale() - BrushLayout.ADVANCED_SETTINGS) / BrushLayout.SETTING_STEP;
            if (row >= 0 && row < axes.size()) change(() -> draft.adjust(axes.get((int) row), delta));
        } else if (sidebar && tab.equals("home") && BrushControls.hasReach(draft.mode, draft.pattern)
                && y / scale() >= BrushLayout.PATTERN_SETTINGS
                && y / scale() < BrushLayout.PATTERN_SETTINGS + BrushLayout.SETTING_STEP) {
            change(() -> draft.adjust("reach", delta));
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
