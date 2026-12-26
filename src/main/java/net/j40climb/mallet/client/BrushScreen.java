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
import net.minecraft.network.chat.Component;

/** A non-pausing sidebar. Closing it leaves the selection locked. */
final class BrushScreen extends Screen {
    private static final int EDGE = BrushLayout.EDGE, WIDTH = BrushLayout.WIDTH - EDGE * 2, RIGHT = EDGE + WIDTH;
    private static final int PANEL = 0xff202020, LINE = 0xff474747, FACE = 0xff393939, HOVER = 0xff525252;
    private static final int ACCENT = 0xff8de3cc;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffbcbcbc, RED = 0xffff9898;

    private record Hit(int x, int y, int width, int height, Runnable click) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private SwatchFace swatches;
    private BrushColors browser;
    private static final int ATLAS_ROWS = 8;
    private int atlasOffset, lockOffset;
    private boolean stockOnly;
    private String hovered;
    private BrushSettings trial;
    private boolean sendTrial;
    private final Set<KeyMapping> heldMovement = new HashSet<>();
    private final List<Hit> hits = new ArrayList<>();
    private BrushPreview preview;
    private BrushDraft draft;
    private BrushPalette palette;
    private boolean pickingAnchor;
    private final BrushHistory history = new BrushHistory();
    private String tab, tip;
    private int mouseX, mouseY, page, pickerPage, editing;
    private boolean comparing, dragging, materialsOpen, showShapes;
    private boolean loadingColors;
    private CustomData mixData;
    private final BrushPaletteList savedList = new BrushPaletteList();
    private int dragOffset = -1;
    private int awaiting;
    private List<String> choices = List.of();
    private List<String> costs = List.of();
    private Pigments.Group group;

    private final BrushRows rows;

    BrushScreen(BrushPreview preview, BrushRows rows) {
        super(Component.translatable("brush.block_and_brush.title"));
        this.rows = rows;
        refresh(preview);
        tab = "home";
    }

    void refresh(BrushPreview next) {
        hover(null);
        boolean newSession = preview == null || next.open() && awaiting == 0;
        if (palette != null && (!preview.stock().equals(next.stock()) || preview.creative() != next.creative()
                || !swatches.matches(next))) {
            // Preserve the selected color group when only material counts change.
            if (preview.creative() != next.creative()
                    || stockOnly && !inStock(preview).equals(inStock(next))) browser = null;
        }
        preview = next;
        if (swatches == null || !swatches.matches(next)) {
            swatches = new SwatchFace(next, transparentBlocks());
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
        if (newSession || replace) {
            String source = Pigments.sampleItem(preview.source(), preview.creative());
            String start = newSession && WorkshopStates.materials().contains(source) ? source : draft.mix.getFirst();
            if (newSession) {
                palette = rows.reopen(draft, start, !preview.creative());
                history.begin(draft, palette);
                if (rows.comparing()) lockOffset = rows.selected();
            } else {
                palette = new BrushPalette(draft, start);
                palette.inventory = !preview.creative();
                rows.remember(draft, palette);
            }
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

    private void restore(BrushHistory.Snapshot snapshot) {
        rows.remember(new BrushDraft(snapshot.settings()), snapshot.palette());
        showSnapshot(snapshot);
    }

    private void showSnapshot(BrushHistory.Snapshot snapshot) {
        draft = new BrushDraft(snapshot.settings());
        palette = snapshot.palette();
        open("home");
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
        palette.sync(draft);
        if (!rows.comparing() || !action.equals("restore_preview")) rows.remember(draft, palette);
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
    }

    private void back() {
        if (savedList.confirming) {
            savedList.confirming = false;
        } else if (materialsOpen) {
            materialsOpen = false;
            page = pickerPage;
        } else if (pickingAnchor) open("palette_edit");

        else if (!tab.equals("home")) open("home");
        else minimize();
    }

    private static String label(String key, Object... args) {
        return Component.translatable("brush.block_and_brush." + key, args).getString();
    }

    private String name(String id) {
        return swatches.item(id).getHoverName().getString();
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

    private boolean swatch(GuiGraphicsExtractor g, String id, int x, int y, int width, boolean chosen, Runnable action) {
        boolean hover = region(x, y, width, 22, action);
        g.fill(x, y, x + width, y + 22, chosen ? ACCENT : hover ? TEXT : FACE);
        int size = Math.min(20, width - 2);
        int left = x + (width - size) / 2, top = y + (22 - size) / 2;
        swatches.draw(g, id, left, top, size);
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
        String title = label(current.labelKey());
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

    private void baseBlock(GuiGraphicsExtractor g) {
        var choices = emptyInventory() ? null : colors();
        boolean enabled = choices != null && !choices.empty();
        String base = colorBase();
        if (button(g, EDGE, 69, 120, 24, "", false, enabled ? this::browse : null))
            tip = name(base) + "\n" + label(enabled ? "palette_color" : "no_choices");
        swatches.draw(g, base, EDGE + 3, 73, 16);
        text(g, label("base_block"), EDGE + 22, 72, QUIET);
        text(g, fit(name(base), 96), EDGE + 22, 83, TEXT);
        shadeButton(g, 130, BrushIcon.DARKER, "darker", enabled ? choices.darker() : null);
        shadeButton(g, 152, BrushIcon.LIGHTER, "lighter", enabled ? choices.lighter() : null);
    }

    private void shadeButton(GuiGraphicsExtractor g, int x, BrushIcon icon, String title, String id) {
        if (icon(g, x, 69, 20, 24, icon, id == null ? null : () -> startWith(id)))
            tip = label(title) + (id == null ? "" : " · " + name(id));
    }

    private void paletteHeader(GuiGraphicsExtractor g) {
        text(g, label("palette"), EDGE, 105, TEXT);
        stepControls(g, 70, 106, 101, Integer.toString(palette.steps));
        boolean back = rows.comparing() || history.hasPrevious();
        if (icon(g, RIGHT - BrushIcon.BUTTON, 101, BrushIcon.BACK, awaiting == 0 && back ? () -> {
            if (rows.comparing()) showSnapshot(rows.compare(rows.selected()));
            else restore(history.previous());
        } : null)) tip = label(rows.comparing() ? "return_draft" : "previous_hint");
    }

    private void workingRow(GuiGraphicsExtractor g) {
        g.fill(EDGE, 121, RIGHT, 145, ACCENT);
        g.fill(EDGE + 2, 122, RIGHT - 1, 144, 0xff304b46);
        paletteStrip(g, palette.colors, 133, Strip.ACTIVE);
        editButton(g, 125, -1);
        boolean locked = rows.contains(draft.settings(), palette);
        if (icon(g, RIGHT - BrushIcon.BUTTON, 125, locked ? BrushIcon.LOCKED : BrushIcon.UNLOCKED,
                locked || awaiting > 0 ? null : () -> {
                    rows.lock(draft, palette);
                    lockOffset = Math.max(0, rows.size() - lockCapacity());
                })) tip = label(locked ? "already_locked" : "lock_hint");
    }

    private void editButton(GuiGraphicsExtractor g, int top, int index) {
        if (icon(g, BrushLayout.EDIT_LEFT, top, BrushIcon.PENCIL, awaiting > 0 ? null : () -> {
            if (index >= 0 && rows.selected() != index) showSnapshot(rows.compare(index));
            open("palette_edit");
        })) tip = label("edit_palette");
    }

    private void shuffleColors() {
        var next = palette.copy();
        var treatment = new BrushDraft(draft.settings());
        var stock = available();
        if (BrushPattern.of(draft) != BrushPattern.SOLID && !next.prepareMatches(stock, preview.creative(), swatches)) return;
        if (!next.shuffle(treatment, stock, preview.creative(), swatches)) return;
        history.remember(draft, palette);
        palette = next;
        draft = treatment;
        update();
    }

    private void shuffleButtons(GuiGraphicsExtractor g, BrushPattern pattern) {
        boolean solid = pattern == BrushPattern.SOLID;
        boolean canRoll = !emptyInventory() && (solid ? !palette.locked.containsKey(0) : BrushLayout.canShuffleColors(palette));
        if (shuffleButton(g, EDGE, solid ? WIDTH : 81, "palette",
                awaiting == 0 && canRoll ? this::shuffleColors : null))
            tip = label(canRoll ? "shuffle_palette" : emptyInventory() ? "palette_empty" : "no_free_shades");
        if (!solid && shuffleButton(g, EDGE + 85, 81, "noise",
                awaiting == 0 ? () -> change(() -> draft.seed++) : null)) tip = label("shuffle_noise");
    }

    private boolean shuffleButton(GuiGraphicsExtractor g, int x, int width, String key, Runnable click) {
        boolean hover = button(g, x, 149, width, 18, "", false, click);
        String title = label(key);
        int left = x + (width - font.width(title) - 14) / 2;
        int color = click == null ? 0xff999999 : hover ? ACCENT : TEXT;
        BrushIcon.SHUFFLE.draw(g, left + 4, 158, color);
        text(g, title, left + 14, 154, color);
        return hover;
    }

    private int lockCapacity() {
        return Math.max(1, (panelHeight() - BrushLayout.FOOTER - BrushLayout.LOCKS_TOP) / BrushLayout.ROW_STEP);
    }

    private int lockedRows(GuiGraphicsExtractor g) {
        if (rows.size() == 0) return 190;
        int capacity = lockCapacity();
        lockOffset = Math.clamp(lockOffset, 0, Math.max(0, rows.size() - capacity));
        g.fill(EDGE, 190, RIGHT, 191, LINE);
        text(g, label("locked_looks", rows.size()), EDGE, 198, TEXT);
        if (rows.size() > capacity) {
            icon(g, RIGHT - 36, 194, BrushIcon.LEFT, lockOffset == 0 ? null : () -> lockOffset--);
            icon(g, RIGHT - 16, 194, BrushIcon.RIGHT, lockOffset + capacity >= rows.size() ? null : () -> lockOffset++);
        }
        int visible = Math.min(capacity, rows.size() - lockOffset);
        for (int i = 0; i < visible; i++) lockedRow(g, lockOffset + i, BrushLayout.LOCKS_TOP + i * BrushLayout.ROW_STEP);
        return BrushLayout.LOCKS_TOP + visible * BrushLayout.ROW_STEP;
    }

    private void lockedRow(GuiGraphicsExtractor g, int index, int top) {
        var saved = rows.get(index);
        var pattern = BrushPattern.of(new BrushDraft(saved.settings()));
        boolean selected = index == rows.selected();
        boolean over = region(EDGE, top, BrushLayout.EDIT_LEFT - EDGE, 20, awaiting > 0 ? null : () -> showSnapshot(rows.compare(index)));
        g.fill(EDGE, top, RIGHT, top + 20, selected ? ACCENT : over ? HOVER : FACE);
        if (selected) g.fill(EDGE + 2, top + 1, RIGHT - 1, top + 19, 0xff304b46);
        swatches.drawStrip(g, saved.palette().colors, BrushLayout.STRIP_LEFT, top + 10, BrushLayout.LOCKED_STRIP_WIDTH, null);
        pattern.draw(g, BrushLayout.PATTERN_LEFT, top + 2);
        editButton(g, top + 2, index);
        if (over) tip = label(pattern.labelKey()) + " · " + label(selected ? "return_draft" : "try_palette");
        if (icon(g, RIGHT - 16, top + 2, BrushIcon.CLOSE, awaiting > 0 ? null : () -> rows.remove(index)))
            tip = label("remove_lock");
    }

    private enum Strip { ACTIVE, DISPLAY }

    private void paletteStrip(GuiGraphicsExtractor g, List<String> colors, int centerY, Strip use) {
        swatches.drawStrip(g, colors, BrushLayout.STRIP_LEFT, centerY, (i, id, x, y, size, available) -> {
            if (!available) {
                if (button(g, x, y, size, size, "?", false, null)) tip = label("missing_mix", id);
                return;
            }
            boolean pinned = use == Strip.ACTIVE && palette.locked.containsKey(i);
            if (pinned) {
                g.fill(x + size - 7, y, x + size, y + 7, PANEL);
                g.fill(x + size - 6, y + 1, x + size - 1, y + 4, ACCENT);
                g.fill(x + size - 4, y + 4, x + size - 3, y + 6, ACCENT);
            }
            boolean editable = use == Strip.ACTIVE;
            if (region(x, y, size, size, editable ? () -> picker(i, false) : null)) {
                tip = name(id);
                if (!preview.creative()) tip += " · " + label("stock", preview.stock().getOrDefault(Pigments.swatch(id), 0));
                if (editable) tip += "\n" + label("mix_help");
                if (pinned) tip += "\n" + label("pinned");
            }
        });
    }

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

    List<String> workingColors() { return palette.colors; }
    int lockedCount() { return rows.size(); }
    List<String> lockedColors(int index) { return rows.get(index).palette().colors; }
    int selectedLock() { return rows.selected(); }
    boolean pinned(int index) { return palette.locked.containsKey(index); }
    int paletteSize() { return palette.steps; }
    PaletteBuilder.Style paletteStyle() { return palette.style; }
    PaletteBuilder.Curve paletteCurve() { return palette.curve; }
    PaletteBuilder.Scheme scheme() { return palette.scheme; }

    private void home(GuiGraphicsExtractor g) {
        BrushPattern current = BrushPattern.of(draft);
        patternStrip(g, current);
        baseBlock(g);
        paletteHeader(g);
        workingRow(g);
        shuffleButtons(g, current);
        if (checkbox(g, EDGE, 170, WIDTH, 16, label("transparent_blocks"), transparentBlocks(),
                awaiting == 0 ? this::toggleTransparent : null)) tip = label("transparent_hint");
        costs(g, lockedRows(g));
    }

    boolean transparentBlocks() { return BrushClient.preferences().transparent(); }

    private void toggleTransparent() {
        BrushClient.preferences().toggleTransparent();
        swatches = new SwatchFace(preview, transparentBlocks());
        browser = null;
        if (rows.comparing() || rows.contains(draft.settings(), palette) || emptyInventory()) return;
        var next = palette.copy();
        if (!next.prepareFilter(draft, available(), preview.creative(), swatches)) return;
        history.remember(draft, palette);
        palette = next;
        if (BrushPattern.of(draft) == BrushPattern.SOLID)
            palette.solid(draft, palette.anchor(true), palette.seed);
        else palette.generate(draft, available(), preview.creative(), swatches);
        update();
    }

    String colorBase() { return palette.base(draft); }
    String colorBlock(int index) { return colors().block(index); }

    private BrushColors colors() {
        String base = colorBase();
        if (browser == null || stockOnly != palette.inventory || !browser.canCenter(base)) {
            stockOnly = palette.inventory;
            browser = new BrushColors(base, available(), preview.creative(), swatches);
            atlasOffset = 0;
        }
        browser.center(base, palette.pick().forFace(base));
        return browser;
    }

    private void startWith(String id) {
        startWith(id, -1);
    }

    private void startWith(String id, int group) {
        var color = group < 0 ? BrushColor.MAIN : colors().colorFor(id, group);
        if (!id.equals(colorBase()) || palette.pick().forFace(id) != color && !swatches.components(id).isEmpty())
            generate(() -> palette.startWith(id, color));
        if (tab.equals("color")) revealGroup();
    }

    String atlasBlock(int index) {
        var block = colors().atlas(index);
        return block == null ? null : block.id();
    }

    int atlasRows() { return colors().rows(); }
    int atlasOffset() { return atlasOffset; }
    int colorGroup(String id) { return colors().group(id); }
    int activeColorGroup() { return colors().highlighted(); }
    List<String> colorMembers(int index) { return colors().members(index); }
    int colorGroup(String id, BrushColor role) { return colors().group(id, role); }
    Pigments.Tone colorTone(int index) { return colors().tone(index); }
    Pigments.Tone atlasTone(int index) { return colors().atlas(index).tone(); }
    boolean nearbyColor(int index) { return colors().nearby(index); }

    boolean accentColor(int index) { return colors().accent(index); }

    int colorSize() {
        var colors = colors();
        return colors.accentCount() == 0 ? 18 : Math.min(18, 148 / (colors.mainRows() + colors.accentRows()));
    }

    private int accentTop() { return 254 - colors().accentRows() * colorSize(); }

    int colorX(int slot) {
        if (slot >= BrushColors.CAPACITY) return EDGE + 58 + (slot - BrushColors.CAPACITY) * 18;
        var colors = colors();
        int columns = colors.accent(slot) ? Math.min(colors.accentCount(), BrushColors.SIDE) : BrushColors.SIDE;
        return EDGE + (WIDTH - columns * colorSize()) / 2 + colors.column(slot) * colorSize();
    }

    int colorY(int slot) {
        if (slot >= BrushColors.CAPACITY) return 261;
        var colors = colors();
        int top = colors.accent(slot) ? accentTop() : 91 + (accentTop() - 91
                - (colors.accentCount() == 0 ? 0 : 15) - colors.mainRows() * colorSize()) / 2;
        return top + colors.row(slot) * colorSize();
    }

    private void browse() {
        open("color");
        revealGroup();
    }

    private void revealGroup() {
        int selected = colors().highlighted();
        if (selected < 0) return;
        int row = selected / BrushAtlas.COLUMNS;
        atlasOffset = Math.clamp(atlasOffset, Math.max(0, row - ATLAS_ROWS + 1), row);
    }

    private void colorTile(GuiGraphicsExtractor g, String id, int x, int y, boolean base, Runnable action) {
        colorTile(g, id, x, y, 18, base, action);
    }

    private void colorTile(GuiGraphicsExtractor g, String id, int x, int y, int size, boolean base, Runnable action) {
        if (id == null) return;
        boolean hover = region(x, y, size, size, action);
        g.fill(x, y, x + size, y + size, base ? ACCENT : hover ? TEXT : FACE);
        int inset = base ? 2 : 1;
        swatches.draw(g, id, x + inset, y + inset, size - inset * 2);
        if (hover) tip = base ? label("color_base", name(id)) : name(id);
    }

    private void colorPage(GuiGraphicsExtractor g) {
        heading(g, name(colorBase()));
        if (emptyInventory()) return;
        var colors = colors();
        int selected = colors.highlighted();
        int height = Math.min(12, 48 / Math.max(1, Math.min(colors.rows(), ATLAS_ROWS)));
        int last = Math.min(colors.rows(), atlasOffset + ATLAS_ROWS);
        for (int i = atlasOffset * BrushAtlas.COLUMNS; i < last * BrushAtlas.COLUMNS; i++) {
            var block = colors.atlas(i);
            if (block == null) continue;
            int x = EDGE + 3 + i % BrushAtlas.COLUMNS * 10;
            int y = 43 + (i / BrushAtlas.COLUMNS - atlasOffset) * height;
            boolean over = region(x, y, 10, height, () -> startWith(block.id(), colors.group(block.id())));
            if (over) tip = name(block.id());
            if (over || i == selected) g.fill(x, y, x + 10, y + height, over ? TEXT : ACCENT);
            int inset = i == selected ? 2 : over ? 1 : 0;
            if (i == selected) g.fill(x + 1, y + 1, x + 9, y + height - 1, PANEL);
            g.fill(x + inset, y + inset, x + 10 - inset, y + height - inset, 0xff000000 | block.tone().rgb());
        }
        if (colors.rows() > ATLAS_ROWS) {
            int top = 43 + 48 * atlasOffset / colors.rows();
            int bottom = 43 + 48 * last / colors.rows();
            g.fill(RIGHT - 1, 43, RIGHT + 1, 91, LINE);
            g.fill(RIGHT - 1, top, RIGHT + 1, bottom, QUIET);
        }
        if (colors.accentCount() > 0) text(g, label("accent"), EDGE + 3, accentTop() - 11, QUIET);
        int size = colorSize();
        for (int i = 0; i < BrushColors.CAPACITY; i++) {
            String id = colors.block(i);
            if (id == null) continue;
            int x = colorX(i), y = colorY(i);
            colorTile(g, id, x, y, size, i == BrushColors.CENTER, () -> startWith(id, selected));
            if (colors.accent(i))
                g.fill(x + 1, y + size - 3, x + size - 1, y + size - 1, 0xff000000 | colors.tone(i).rgb());
        }
        if (!colors.nearby(BrushColors.CAPACITY)) return;
        g.fill(EDGE, 256, RIGHT, 257, LINE);
        text(g, label("nearby"), EDGE + 3, 266, QUIET);
        for (int i = 0; i < BrushColors.NEARBY; i++) {
            String id = colors.block(BrushColors.CAPACITY + i);
            if (id == null) continue;
            int x = colorX(BrushColors.CAPACITY + i), y = colorY(BrushColors.CAPACITY + i);
            boolean over = region(x, y, 18, 18, () -> startWith(id, colors.group(id)));
            g.fill(x + 1, y + 1, x + 17, y + 17, over ? TEXT : LINE);
            swatches.draw(g, id, x + 2, y + 2, 14);
            if (over) tip = label("nearby_color", name(id));
        }
    }

    private void anchor(GuiGraphicsExtractor g, int y, int index, String id) {
        Runnable pick = () -> picker(index, true);
        if (button(g, EDGE, y, WIDTH, 22, "", false, pick) && id != null) tip = name(id);
        if (id != null) swatch(g, id, EDGE, y, 22, false, pick);
        else BrushIcon.PLUS.draw(g, EDGE + 11, y + 11, TEXT);
        String title = label(index == 0 ? "palette_start" : "palette_end");
        text(g, title, EDGE + 26, y + 7, QUIET);
        int offset = 31 + font.width(title);
        text(g, fit(id == null ? label("palette_optional") : name(id), WIDTH - offset - 13), EDGE + offset, y + 7, TEXT);
        BrushIcon.RIGHT.draw(g, RIGHT - 9, y + 11, QUIET);
    }

    private void stepControls(GuiGraphicsExtractor g, int left, int right, int y, String title) {
        boolean enabled = !emptyInventory();
        if (icon(g, left, y, BrushIcon.MINUS, enabled && palette.canResize(-1) ? () -> resize(-1) : null))
            tip = label(palette.steps > 2 && !palette.canResize(-1)
                    ? "unpin_last" : "fewer_steps");
        if (icon(g, right, y, BrushIcon.PLUS, enabled && palette.canResize(1) ? () -> resize(1) : null))
            tip = label("more_steps");
        center(g, title, (left + right + BrushIcon.BUTTON) / 2, y + 4, TEXT);
    }

    private void resize(int delta) {
        if (emptyInventory() || !palette.canResize(delta)) return;
        if (tab.equals("palette_edit")) editRamp(() -> palette.resize(delta));
        else generate(() -> palette.resize(delta));
    }

    // Start from the visible strip, even when it was suggested for Blend or Ground.
    private String endpoint(boolean first) {
        return first ? palette.colors.getFirst() : palette.colors.size() > 1 ? palette.colors.getLast() : null;
    }

    private void editRamp(Runnable edit) {
        generate(() -> {
            palette.editEndpoints(endpoint(true), endpoint(false));
            palette.scheme = PaletteBuilder.Scheme.GRADIENT;
            edit.run();
        });
    }

    private void paletteEdit(GuiGraphicsExtractor g) {
        heading(g, label("palette"));
        g.fill(EDGE, 47, RIGHT, 65, FACE);
        paletteStrip(g, palette.colors, 56, Strip.DISPLAY);
        stepControls(g, EDGE, RIGHT - BrushIcon.BUTTON, 74, label("palette_steps") + "  " + palette.steps);
        anchor(g, 98, 0, endpoint(true));
        anchor(g, 126, 1, endpoint(false));
        g.fill(EDGE, 157, RIGHT, 158, LINE);
        paletteLevel(g, 167, "range", palette.range, n -> palette.range = n);
        paletteLevel(g, 191, "color_variation", palette.shift, n -> palette.shift = n);
        int half = (WIDTH - 4) / 2;
        String style = "style_" + palette.style.name().toLowerCase(Locale.ROOT);
        String curve = "curve_" + palette.curve.name().toLowerCase(Locale.ROOT);
        if (button(g, EDGE, 213, half, 17, label(style), false, emptyInventory() ? null : () -> generate(() -> {
            var styles = PaletteBuilder.Style.values();
            palette.style = styles[(palette.style.ordinal() + 1) % styles.length];
        }))) tip = label(style + "_hint");
        if (button(g, RIGHT - half, 213, half, 17, label(curve), false, emptyInventory() ? null :
                () -> editRamp(() -> palette.curve = palette.curve == PaletteBuilder.Curve.SMOOTH
                        ? PaletteBuilder.Curve.FAST : PaletteBuilder.Curve.SMOOTH))) tip = label(curve + "_hint");
    }

    private void paletteLevel(GuiGraphicsExtractor g, int y, String key, int value, java.util.function.IntConsumer set) {
        icon(g, EDGE, y, BrushIcon.MINUS, emptyInventory() || value == 0 ? null :
                () -> editRamp(() -> set.accept(value - 1)));
        icon(g, RIGHT - BrushIcon.BUTTON, y, BrushIcon.PLUS, emptyInventory() || value == 2 ? null :
                () -> editRamp(() -> set.accept(value + 1)));
        String level = label((key.equals("range") ? "range_" : "color_variation_") + value);
        text(g, fit(label(key), WIDTH - 52 - font.width(level)), EDGE + 24, y + 4, QUIET);
        text(g, level, RIGHT - 24 - font.width(level), y + 4, TEXT);
    }

    private void heading(GuiGraphicsExtractor g, String title) {
        if (icon(g, EDGE, 25, BrushIcon.BACK, this::back)) tip = label("back");
        center(g, fit(title, WIDTH - 40), EDGE + WIDTH / 2, 29, TEXT);
    }

    private void picker(int index, boolean anchor) {
        open("picker");
        pickingAnchor = anchor;
        editing = index;
        group = Pigments.Group.SIMILAR;
        choices();
    }

    private String sample() {
        if (pickingAnchor) return editing == 0 || endpoint(false) == null ? endpoint(true) : endpoint(false);
        return palette.colors.get(editing < palette.colors.size() ? editing : 0);
    }

    private boolean offersShapes() {
        return group == Pigments.Group.ALL;
    }

    private Set<String> available() {
        return palette.inventory ? inStock(preview) : Set.of();
    }

    private static Set<String> inStock(BrushPreview preview) {
        var available = new HashSet<String>();
        preview.stock().forEach((id, count) -> { if (count > 0) available.add(id); });
        return available;
    }

    int choiceIndex(String id) {
        return tab.equals("picker") && group == Pigments.Group.ALL ? choices.indexOf(id) : -1;
    }

    private void choices() {
        var available = available();
        if (palette.inventory && available.isEmpty()) choices = List.of();
        else {
            choices = Pigments.suggestions(sample(), available, BrushSettings.Shape.ALL, preview.creative(), group, swatches);
            if (offersShapes()) choices = BrushLayout.visibleBlocks(choices, showShapes);
        }
    }

    private void replace(BrushDraft target, String id) {
        // Hover must never pin a block or change the anchors of the live palette.
        var colors = target == draft ? palette : palette.copy();
        colors.replace(target, editing, id);
    }

    private void choose(String id) {
        if (pickingAnchor) {
            editRamp(() -> palette.anchor(editing == 0, id));
            open("palette_edit");
            return;
        }
        change(() -> replace(draft, id));
        open("home");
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
        if (!swatches.current()) {
            hits.clear();
            hover(null);
            swatches = new SwatchFace(preview, transparentBlocks());
            browser = null;
            if ("picker".equals(tab)) choices();
        }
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
        boolean removable = pickingAnchor ? editing == 1 && endpoint(false) != null
                : editing < draft.mix.size() && draft.mix.size() > 1;
        button(g, EDGE + 118, 48, 48, 16, label("remove"), false,
                !removable ? null : pickingAnchor ? () -> choose(null) : () -> {
                    change(() -> palette.remove(draft, editing));
                    open("home");
                });
        if (!pickingAnchor && editing < palette.colors.size()) {
            int y = panelHeight() - BrushLayout.PAGER - BrushLayout.PICKER_CONTROLS;
            boolean pinned = palette.locked.containsKey(editing);
            if (button(g, EDGE, y, 82, 16, label(pinned ? "palette_unpin" : "palette_pin"), pinned, () -> {
                history.remember(draft, palette);
                palette.toggle(editing);
                rows.remember(draft, palette);
                open("home");
            })) tip = label("pin_hint");
            if (icon(g, EDGE + 84, y, 40, 16, BrushIcon.LEFT, editing > 0 ? () -> move(-1) : null))
                tip = label("move_left");
            if (icon(g, EDGE + 126, y, 40, 16, BrushIcon.RIGHT, editing + 1 < palette.colors.size() ? () -> move(1) : null))
                tip = label("move_right");
        }

        groupTab(g, EDGE, 46, Pigments.Group.SIMILAR);
        groupTab(g, EDGE + 48, 44, Pigments.Group.SHADES);
        groupTab(g, EDGE + 94, 38, Pigments.Group.VALUE);
        groupTab(g, EDGE + 134, 32, Pigments.Group.ALL);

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

            boolean selected = pickingAnchor ? id.equals(endpoint(editing == 0))
                    : editing < palette.colors.size() && palette.colors.get(editing).equals(id);
            if (swatch(g, id, x, y, 22, selected, () -> choose(id))) underPointer = id;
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
            swatches.draw(g, id, EDGE, y, 16);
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
        String missing = saved == null ? null : WorkshopStates.unavailable(saved);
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
        paletteStrip(g, savedList.get(index).paletteStrip(), y + 13, Strip.DISPLAY);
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
        boolean reset = history.canReset();
        if (button(g, EDGE, y + 32, WIDTH, 17, label("reset"), false,
                !pending && reset ? () -> restore(history.reset(draft, palette)) : null))
            tip = label("reset_hint");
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
        String title = !materialsOpen && tab.equals("picker") ? name(sample()) : preview.label();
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
            case "palette_edit" -> { paletteEdit(g); costs(g, 235); }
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
        if (switchingMode() || !swatches.current()) return true;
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
        } else if (tab.equals("color")) {
            if (sidebar && !emptyInventory())
                atlasOffset = Math.clamp(atlasOffset - delta, 0, Math.max(0, atlasRows() - ATLAS_ROWS));
        } else if (tab.equals("palette_edit")) {
            if (sidebar) resize(delta);
        } else if (sidebar && tab.equals("home") && y / scale() >= BrushLayout.LOCKS_TOP) {
            lockOffset = Math.clamp(lockOffset - delta, 0, Math.max(0, rows.size() - lockCapacity()));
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
