package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushMemory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.minecraft.client.KeyMapping;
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
    private static final int EDGE = BrushLayout.EDGE, WIDTH = BrushLayout.WIDTH - EDGE * 2, RIGHT = EDGE + WIDTH;
    private static final int PANEL = 0xff202020, LINE = 0xff474747, FACE = 0xff393939, HOVER = 0xff525252;
    private static final int ACCENT = 0xff8de3cc;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffbcbcbc, RED = 0xffff9898;
    private static final String[] SHAPES = { "stairs", "walls", "slabs" };

    private record Hit(int x, int y, int width, int height, Runnable click) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private SwatchFace swatches;
    private BrushColors browser;
    private BrushColors.Hsl cursor;
    private boolean stockOnly;
    private String hovered;
    private BrushSettings trial;
    private boolean sendTrial;
    private final Map<String, ItemStack> items = new HashMap<>();
    private final Set<KeyMapping> heldMovement = new HashSet<>();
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
        if (palette != null && (!preview.stock().equals(next.stock()) || preview.creative() != next.creative())) {
            palette.choices = null;
            browser = null;
        }
        preview = next;
        if (swatches == null || !swatches.matches(next)) {
            swatches = new SwatchFace(next);
            browser = null;
        }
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
            palette = new BrushPalette(draft, start);
            palette.inventory = !preview.creative();
            if (newSession) history.begin(draft, palette);
        } else {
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
        else if (pickingAnchor || tab.equals("picker") && editing == palette.colors.size()) open("palette_advanced");
        else if (tab.equals("overrides")) open("depth");
        else if (tab.equals("depth") && !draft.mode.equals("depth")) open("pattern_advanced");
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

    private void drawBlock(GuiGraphicsExtractor g, String id, int x, int y, int size, boolean number) {
        if (grayscale) {
            double light = swatches.tone(id).l();
            g.fill(x, y, x + size, y + size, BrushLayout.gray(light));
            if (number) center(g, Long.toString(Math.round(light * 100)), x + size / 2, y + size / 2 - 4,
                    light > .58 ? 0xff101010 : TEXT);
        } else if (Pigments.shape(id) == BrushSettings.Shape.FULL) swatches.draw(g, id, x, y, size);
        else g.item(item(id), x + size / 2 - 8, y + size / 2 - 8);
    }

    private boolean swatch(GuiGraphicsExtractor g, String id, int x, int y, int width, boolean chosen, Runnable action) {
        boolean hover = region(x, y, width, 22, action);
        g.fill(x, y, x + width, y + 22, chosen ? ACCENT : hover ? TEXT : FACE);
        int size = Math.min(20, width - 2);
        int left = x + (width - size) / 2, top = y + (22 - size) / 2;
        drawBlock(g, id, left, top, size, true);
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

    private void patternStrip(GuiGraphicsExtractor g, BrushPattern current) {
        text(g, label("pattern"), EDGE, 28, TEXT);
        String title = label(current == null ? "depth_only" : current.labelKey());
        text(g, title, RIGHT - font.width(title), 28, ACCENT);
        for (BrushPattern goal : BrushPattern.STRIP) {
            int left = EDGE + goal.ordinal() * 21, top = BrushLayout.PATTERN_TOP;
            boolean active = current == goal;
            boolean hover = region(left, top, 19, 20, active || awaiting > 0 ? null : () -> {
                change(() -> palette.pattern(draft, goal));
            });
            g.fill(left, top, left + 19, top + 20, active ? ACCENT : hover ? TEXT : FACE);
            goal.draw(g, left + 1, top + 2);
            if (hover) tip = label(goal.labelKey());
        }
    }

    private void paletteHeader(GuiGraphicsExtractor g, BrushPattern current) {
        int y = 69, lock = RIGHT - 2 * BrushIcon.BUTTON - 4;
        text(g, label("palette"), EDGE, y + 4, TEXT);
        boolean locked = preview.paletteLocked();
        String actionKey = locked ? "unlock" : "lock";
        boolean hover = button(g, lock, y, BrushIcon.BUTTON, BrushIcon.BUTTON, "", locked,
                awaiting == 0 ? () -> command(actionKey) : null);
        var glyph = locked ? BrushIcon.LOCKED : BrushIcon.UNLOCKED;
        glyph.draw(g, lock + 8, y + 8, locked || hover ? ACCENT : TEXT);
        if (hover) tip = label(actionKey) + "\n" + label(actionKey + "_hint");
        boolean canShuffle = palette.choices.rows().size() > 1;
        if (icon(g, RIGHT - BrushIcon.BUTTON, y, BrushIcon.SHUFFLE, canShuffle
                ? () -> palette.rows(current, available(), preview.creative(), swatches, true) : null))
            tip = label(canShuffle ? "shuffle_palettes" : emptyInventory() ? "palette_empty" : "no_free_shades");
    }

    private void paletteRow(GuiGraphicsExtractor g, int row, List<String> colors) {
        int y = BrushLayout.SUGGESTIONS_TOP + row * BrushLayout.ROW_STEP;
        boolean selected = row == palette.selected;
        boolean edit = region(RIGHT - BrushIcon.BUTTON, y + 1, BrushIcon.BUTTON, BrushIcon.BUTTON, () -> {
            if (!selected) change(() -> palette.select(draft, row));
            open("palette_advanced");
        });
        boolean hover = region(EDGE, y, WIDTH, 18, selected ? null : () -> change(() -> palette.select(draft, row)));
        g.fill(EDGE, y, RIGHT, y + 18, selected ? ACCENT : hover ? HOVER : FACE);
        if (selected) g.fill(EDGE + 2, y + 1, RIGHT - 1, y + 17, 0xff304b46);
        if (hover && !selected) tip = label("try_palette");
        int stride = BrushLayout.swatchStride(colors.size());
        for (int i = 0; i < colors.size(); i++) {
            int x = EDGE + 4 + i * stride, index = i;
            String id = colors.get(i);
            boolean pinned = palette.locked.containsKey(i);
            drawBlock(g, id, x, y + 1, 16, selected);
            if (selected && pinned) {
                g.fill(x + 9, y + 1, x + 16, y + 8, PANEL);
                g.fill(x + 10, y + 2, x + 15, y + 5, ACCENT);
                g.fill(x + 12, y + 5, x + 13, y + 7, ACCENT);
            }
            if (region(x, y + 1, 16, 16, selected ? () -> picker(index, -1) : null)) {
                tip = name(id);
                if (!preview.creative()) tip += " · " + label("stock", preview.stock().getOrDefault(Pigments.swatch(id), 0));
                tip += "\n" + label(selected ? "mix_help" : "try_palette");
                if (selected && pinned) tip += "\n" + label("pinned");
            }
        }
        if (selected || hover) BrushIcon.PENCIL.draw(g, RIGHT - 8, y + 9, edit ? ACCENT : TEXT);
        if (edit) tip = label("edit");
    }

    private void patternAdvanced(GuiGraphicsExtractor g) {
        heading(g, label("pattern_advanced", label(style())));
        if (BrushLayout.canShuffle(draft) && icon(g, RIGHT - BrushIcon.BUTTON, 25, BrushIcon.SHUFFLE,
                () -> change(() -> draft.seed++))) tip = label("shuffle_layout");
        int y = BrushLayout.ADVANCED_SETTINGS;
        for (String field : BrushControls.advanced(draft.mode, draft.pattern)) {
            counter(g, y, field);
            y += BrushLayout.SETTING_STEP;
        }
        if (BrushControls.hasReach(draft.mode, draft.pattern)) counter(g, y, "reach");
        if (gradient) {
            if (draft.mix.size() > 1 && checkbox(g, EDGE, y, WIDTH, 16, label("reverse"),
                    draft.ordered ? !draft.reversed : draft.reversed,
                    () -> change(() -> draft.reversed = !draft.reversed))) tip = label("reverse_hint");
            direction(g, EDGE, "vertical");
            direction(g, EDGE + 84, "horizontal");
        }
        if (button(g, EDGE, 141, WIDTH, 18, "", false, () -> open("depth"))) tip = label("depth_hint");
        text(g, label("depth"), EDGE + 5, 146, TEXT);
        String value = draft.depth + "%";
        text(g, value, RIGHT - 19 - font.width(value), 146, QUIET);
        BrushIcon.RIGHT.draw(g, RIGHT - 9, 150, QUIET);
        shapeSettings(g);
        costs(g, 213);
    }

    private void direction(GuiGraphicsExtractor g, int x, String direction) {
        boolean current = draft.pattern.equals(direction);
        button(g, x, 107, 82, 17, label(direction), current, () -> {
            if (!current) change(() -> draft.pattern = direction);
        });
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

    private boolean emptyInventory() {
        return palette.inventory && preview.stock().isEmpty();
    }

    private void generate(Runnable edit) {
        history.remember(draft, palette);
        edit.run();
        palette.choices = null;
        if (emptyInventory()) return;
        palette.generate(draft, available(), preview.creative(), swatches);
        update();
    }

    List<String> suggestedColors(int row) { return palette.choices.rows().get(row).colors(); }
    int selectedRow() { return palette.selected; }
    PaletteBuilder.Scheme scheme() { return palette.scheme; }

    private void home(GuiGraphicsExtractor g) {
        BrushPattern current = BrushPattern.of(draft);
        if (palette.choices == null)
            palette.rows(current, available(), preview.creative(), swatches, false);
        patternStrip(g, current);
        paletteHeader(g, current);
        for (int i = 0; i < palette.choices.rows().size(); i++) paletteRow(g, i, suggestedColors(i));
        shades(g);
        button(g, EDGE, 254, WIDTH, 18, label("advanced"), false, () -> open("pattern_advanced"));
        costs(g, 272);
    }

    String colorBase() { return palette.anchor(true); }
    String colorBlock(int index) { return colors().block(index); }

    private BrushColors colors() {
        String base = colorBase();
        if (browser == null || stockOnly != palette.inventory
                || Pigments.shape(browser.block(BrushColors.CENTER)) != Pigments.shape(base)) {
            stockOnly = palette.inventory;
            browser = new BrushColors(base, available(), preview.creative(), swatches);
        } else browser.center(base);
        return browser;
    }

    private void startWith(String id) {
        if (!id.equals(colorBase())) generate(() -> palette.anchor(true, id));
    }

    private void browse() {
        var color = BrushColors.Hsl.from(swatches.tone(colorBase()).rgb());
        // A gray base should still open onto a usable spectrum.
        cursor = new BrushColors.Hsl(color.hue(), Math.max(.6, color.saturation()), color.lightness());
        open("color");
    }

    private void colorTile(GuiGraphicsExtractor g, String id, int x, int y, boolean base, Runnable action) {
        if (id == null) return;
        boolean hover = region(x, y, 18, 18, action);
        g.fill(x, y, x + 18, y + 18, base ? ACCENT : hover ? TEXT : FACE);
        int inset = base ? 2 : 1;
        drawBlock(g, id, x + inset, y + inset, 18 - inset * 2, false);
        if (hover) tip = base ? label("color_base", name(id)) : name(id);
    }

    private void shades(GuiGraphicsExtractor g) {
        var colors = emptyInventory() ? null : colors();
        boolean enabled = colors != null && !colors.empty();
        for (int i = 0; i < BrushColors.SHADES; i++) {
            boolean base = i == BrushColors.SHADES / 2;
            String id = base ? colorBase() : enabled ? colors.shade(i) : null;
            colorTile(g, id, EDGE + i * 18, 232, base,
                    !enabled ? null : base ? this::browse : () -> startWith(id));
        }
        int left = EDGE + 130;
        boolean hover = button(g, left, 232, RIGHT - left, 18, "", false, enabled ? this::browse : null);
        if (hover) tip = label(enabled ? "palette_color" : "no_choices");
        for (int x = 0; x < 22; x++) {
            int color = new BrushColors.Hsl(x / 22., .8, .56).rgb();
            g.fill(left + 2 + x, 235, left + 3 + x, 247, enabled ? 0xff000000 | color : LINE);
        }
        BrushIcon.RIGHT.draw(g, RIGHT - 6, 241, enabled ? TEXT : QUIET);
    }

    private void pickColor(BrushColors.Hsl point) {
        cursor = point;
        startWith(colors().nearest(point));
    }

    private void colorPage(GuiGraphicsExtractor g) {
        heading(g, name(colorBase()));
        var colors = colors();
        int left = EDGE + 2, width = BrushColors.SIDE * 18;
        for (int x = 0; x < width; x++) {
            double hue = x / (double) width;
            int mid = 0xff000000 | new BrushColors.Hsl(hue, cursor.saturation(), .5).rgb();
            g.fillGradient(left + x, 44, left + x + 1, 70, 0xffffffff, mid);
            g.fillGradient(left + x, 70, left + x + 1, 96, mid, 0xff000000);
            int saturation = new BrushColors.Hsl(cursor.hue(), x / (width - 1.), .5).rgb();
            g.fill(left + x, 99, left + x + 1, 110, 0xff000000 | saturation);
        }
        if (region(left, 44, width, 52, () -> pickColor(new BrushColors.Hsl(
                (mouseX - left) / (double) width, cursor.saturation(), 1 - (mouseY - 44) / 51.))))
            tip = label("color_hue_lightness");
        if (region(left, 99, width, 11, () -> pickColor(new BrushColors.Hsl(
                cursor.hue(), (mouseX - left) / (width - 1.), cursor.lightness()))))
            tip = label("color_saturation");
        int x = left + (int) (cursor.hue() * width);
        int y = 44 + (int) Math.round((1 - cursor.lightness()) * 51);
        g.fill(x - 3, y - 3, x + 4, y + 4, PANEL);
        g.fill(x - 2, y - 2, x + 3, y + 3, TEXT);
        g.fill(x - 1, y - 1, x + 2, y + 2, 0xff000000 | cursor.rgb());
        int slider = left + (int) Math.round(cursor.saturation() * (width - 1));
        g.fill(slider - 2, 98, slider + 3, 111, PANEL);
        g.fill(slider - 1, 99, slider + 2, 110, TEXT);
        for (int i = 0; i < BrushColors.SIDE * BrushColors.SIDE; i++) {
            String id = colors.block(i);
            colorTile(g, id, left + i % BrushColors.SIDE * 18, 116 + i / BrushColors.SIDE * 18,
                    i == BrushColors.CENTER, () -> {
                        cursor = BrushColors.Hsl.from(swatches.tone(id).rgb());
                        startWith(id);
                    });
        }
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
        if (palette.colors.size() < BrushSettings.MAX_MIX && icon(g, RIGHT - BrushIcon.BUTTON, 25,
                BrushIcon.PLUS, () -> picker(palette.colors.size(), -1))) tip = label("add_shade");
        for (var scheme : PaletteBuilder.Scheme.values()) {
            String key = "scheme_" + scheme.name().toLowerCase(Locale.ROOT);
            if (button(g, EDGE + 56 * scheme.ordinal(), 42, 54, 17, label(key), palette.scheme == scheme,
                    emptyInventory() ? null : () -> {
                        if (scheme != palette.scheme) generate(() -> palette.scheme = scheme);
                    })) tip = label(key + "_hint");
        }
        anchor(g, 63, 0, palette.anchor(true));
        if (palette.scheme == PaletteBuilder.Scheme.GRADIENT) anchor(g, 88, 1, palette.anchor(false));
        if (icon(g, EDGE, 114, BrushIcon.MINUS,
                emptyInventory() || !palette.canResize(-1) ? null : () -> resize(-1))
                && palette.steps > 2 && !palette.canResize(-1)) tip = label("unpin_last");
        icon(g, RIGHT - BrushIcon.BUTTON, 114, BrushIcon.PLUS,
                emptyInventory() || !palette.canResize(1) ? null : () -> resize(1));
        center(g, label("palette_steps") + "  " + palette.steps, EDGE + WIDTH / 2, 118, TEXT);
        if (palette.scheme == PaletteBuilder.Scheme.GRADIENT) gradientControls(g);
        action(g, EDGE, 213, WIDTH, label("clear_pins"), palette.locked.isEmpty() ? null : () -> {
            history.remember(draft, palette);
            palette.locked.clear();
            palette.choices = null;
        });
        if (checkbox(g, EDGE, 233, WIDTH, 17, label("gray"), grayscale,
                () -> grayscale = !grayscale)) tip = label("gray_hint");
        if (checkbox(g, EDGE, 253, WIDTH, 17, label("inventory"), palette.inventory,
                () -> generate(() -> palette.inventory = !palette.inventory))) tip = label("palette_inventory_hint");
    }

    private void gradientControls(GuiGraphicsExtractor g) {
        for (var style : PaletteBuilder.Style.values()) {
            String title = label("palette_" + style.name().toLowerCase(Locale.ROOT));
            button(g, EDGE + style.ordinal() * 56, 136, 54, 16, title, palette.style == style,
                    emptyInventory() ? null : () -> generate(() -> palette.style = style));
        }
        paletteLevel(g, 154, "range", palette.range, n -> palette.range = n);
        paletteLevel(g, 174, "color_variation", palette.shift, n -> palette.shift = n);
        paletteLevel(g, 194, "palette_texture", palette.texture, n -> palette.texture = n);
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
            palette.choices = null;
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
            case "color" -> colorPage(g);
            case "mixes" -> savedPalettes(g);
            case "palette_advanced" -> { paletteAdvanced(g); costs(g, 268); }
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
        } else if (tab.equals("palette_advanced")) {
            if (sidebar) resize(delta);
        } else if (tab.equals("depth")) {
            change(() -> draft.adjust("depth", delta));
        } else if (sidebar && tab.equals("pattern_advanced")) {
            double row = (y / scale() - BrushLayout.ADVANCED_SETTINGS) / BrushLayout.SETTING_STEP;
            var axes = BrushControls.advanced(draft.mode, draft.pattern);
            if (row >= 0 && row < axes.size()) change(() -> draft.adjust(axes.get((int) row), delta));
            else if (row >= 1 && row < 2 && BrushControls.hasReach(draft.mode, draft.pattern))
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
        return movement(binding -> binding.matches(event), true) || super.keyPressed(event);
        //?} else {
        /*return movement(binding -> binding.matches(key, scan), true) || super.keyPressed(key, scan, modifiers);
        *///?}
    }

    @Override
    //? if >=26.1 {
    public boolean keyReleased(KeyEvent event) {
        if (BrushClient.compareKey().matches(event)) return compare(false);
        return movement(binding -> binding.matches(event), false) || super.keyReleased(event);
    }
    //?} else {
    /*public boolean keyReleased(int key, int scan, int modifiers) {
        if (BrushClient.compareKey().matches(key, scan)) return compare(false);
        return movement(binding -> binding.matches(key, scan), false) || super.keyReleased(key, scan, modifiers);
    }
    *///?}

    // Forward only movement to vanilla. Never dispatch clicks or other bindings sharing a key.
    private boolean movement(Predicate<KeyMapping> matches, boolean down) {
        var keys = minecraft.options;
        boolean handled = false;
        for (var binding : List.of(keys.keyUp, keys.keyDown, keys.keyLeft, keys.keyRight,
                keys.keyJump, keys.keyShift, keys.keySprint)) {
            if (!matches.test(binding)) continue;
            // Repeated key events must not flip toggle sneak or sprint.
            if (down ? heldMovement.add(binding) : heldMovement.remove(binding)) binding.setDown(down);
            handled = true;
        }
        return handled;
    }

    private boolean compare(boolean held) {
        if (held) hover(null);
        BrushClient.compare(comparing = held);
        return true;
    }

    private void minimize() {
        onClose();
    }

    @Override public void removed() {
        for (var binding : heldMovement) binding.setDown(false);
        heldMovement.clear();
        hover(null);
        BrushClient.compare(false);
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }
}
