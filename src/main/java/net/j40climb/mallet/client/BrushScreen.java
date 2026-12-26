package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.function.Predicate;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushMemory;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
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
    private EditBox search;
    private BrushSearch matches;
    private static final int ATLAS_ROWS = 8;
    private int atlasOffset, lockOffset;
    private boolean stockOnly;
    private final Set<KeyMapping> heldMovement = new HashSet<>();
    private final List<Hit> hits = new ArrayList<>();
    private BrushPreview preview;
    private BrushDraft draft;
    private BrushPalette palette;
    private int targetSlot = -1;
    private BrushColor targetRole = BrushColor.MAIN;
    private final BrushHistory history = new BrushHistory();
    private String tab, tip;
    private int mouseX, mouseY, page;
    private boolean dragging, materialsOpen;
    private boolean loadingPreset;
    private CustomData mixData;
    private final BrushPaletteList savedList = new BrushPaletteList();
    private int dragOffset = -1;
    private int awaiting;
    private List<String> costs = List.of();

    private final BrushRows rows;

    BrushScreen(BrushPreview preview, BrushRows rows) {
        super(Component.translatable("brush.block_and_brush.title"));
        this.rows = rows;
        refresh(preview);
        tab = "home";
    }

    void refresh(BrushPreview next) {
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
        // Only the server can confirm a load. Identical treatments may have different pins.
        if (next.loaded() != null && !newSession) history.remember(draft, palette);
        draft = new BrushDraft(next.settings());
        if (next.loaded() != null) {
            palette = rows.load(next.loaded(), !next.creative());
            if (newSession) history.begin(draft, palette);
            open("home");
        } else if (newSession) {
            String source = Pigments.sampleItem(preview.source(), preview.creative());
            String start = WorkshopStates.materials().contains(source) ? source : draft.mix.getFirst();
            palette = rows.reopen(draft, start, !preview.creative());
            history.begin(draft, palette);
            if (rows.comparing()) lockOffset = rows.selected();
        } else {
            palette.sync(draft);
            if (targetSlot >= palette.colors.size()) targetSlot = -1;
        }
        loadingPreset = false;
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
        awaiting++;
        var settings = draft.settings();
        palette.sync(draft);
        if (!rows.comparing() || !action.equals("restore_preview")) rows.remember(draft, palette);
        BrushNetwork.send(action, preview.id(), settings, BrushClient.editorRequest(minecraft));
    }

    private void preset(String action, BrushPreset entry) {
        loadingPreset = action.equals("load");
        savedList.confirming = false;
        if (action.equals("keep")) savedList.open();
        awaiting++;
        BrushNetwork.preset(action, preview.id(), entry, BrushClient.editorRequest(minecraft));
    }

    private void apply() {
        BrushNetwork.send("apply", preview.id(), null, BrushClient.editorRequest(minecraft));
        onClose();
    }

    // Coordinates stay panel-relative across resizes. Preserve focus, caret and the full query.
    @Override protected void repositionElements() {
        hits.clear();
    }

    @Override protected void init() {
        var hint = Component.translatable("brush.block_and_brush.search");
        search = new EditBox(font, EDGE, BrushLayout.SEARCH_TOP, WIDTH, BrushLayout.SEARCH_HEIGHT, hint);
        search.setHint(hint);
        search.setMaxLength(96);
        search.setResponder(value -> {
            hits.clear();
            if (matches != null) matches.filter(value);
        });
    }

    private void open(String name) {
        clearSearch();
        targetSlot = -1;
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
        } else if (!tab.equals("home")) open("home");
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

    private boolean action(GuiGraphicsExtractor g, int x, int y, int w, String title, Runnable click) {
        return button(g, x, y, w, 17, title, false, click);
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
        String base = colorBase();
        if (region(EDGE, 45, 22, 22, () -> target(-1)))
            tip = name(base) + "\n" + label("palette_color");
        swatches.draw(g, base, EDGE, 48, 16);
        text(g, fit(label("automatic_palette"), WIDTH - 22), EDGE + 22, 52, TEXT);
    }

    private void paletteHeader(GuiGraphicsExtractor g) {
        int top = BrushLayout.PALETTE_TOP;
        text(g, fit(label("palette"), 39), EDGE, top + 4, TEXT);
        String base = colorBase();
        if (button(g, 46, top - 2, 20, 20, "", false, awaiting == 0 ? () -> openEditor(-1) : null))
            tip = label("color_base", name(base)) + "\n" + label("palette_color");
        swatches.draw(g, base, 48, top, 16);
        boolean enabled = transparentBlocks();
        int x = 72;
        if (button(g, x, top, BrushIcon.BUTTON, BrushIcon.BUTTON, "", enabled,
                awaiting == 0 ? this::toggleTransparent : null)) {
            tip = label(enabled ? "transparent_on" : "transparent_off") + "\n" + label("transparent_hint");
        }
        BrushIcon.TRANSPARENT.draw(g, x + 8, top + 8, enabled ? ACCENT : TEXT);
    }

    private void workingRow(GuiGraphicsExtractor g) {
        int top = BrushLayout.WORKING_TOP;
        g.fill(EDGE, top, RIGHT, top + 24, FACE);
        paletteStrip(g, palette.colors, top + 12, Strip.ACTIVE, null);
        // Register the whole strip after its individual slots so those take precedence.
        if (region(EDGE, top, WIDTH, 24, awaiting == 0 ? () -> openEditor(-1) : null) && tip == null)
            tip = label("edit_palette");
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

    private void paletteActions(GuiGraphicsExtractor g, BrushPattern pattern) {
        int y = BrushLayout.ACTIONS_TOP;
        int width = 24, stride = width + 4;
        boolean solid = pattern == BrushPattern.SOLID;
        boolean canRoll = !emptyInventory() && (solid ? !palette.locked.containsKey(0) : BrushLayout.canShuffleColors(palette));
        if (icon(g, EDGE, y, solid ? width + stride : width, 18, BrushIcon.SHUFFLE,
                awaiting == 0 && canRoll ? this::shuffleColors : null))
            tip = label(canRoll ? "shuffle_palette" : emptyInventory() ? "palette_empty" : "no_free_shades");
        if (!solid && icon(g, EDGE + stride, y, width, 18, BrushIcon.NOISE,
                awaiting == 0 ? () -> change(() -> draft.seed++) : null)) tip = label("shuffle_noise");
        boolean locked = rows.contains(draft.settings(), palette);
        if (icon(g, EDGE + 2 * stride, y, width, 18, locked ? BrushIcon.LOCKED : BrushIcon.UNLOCKED,
                locked || awaiting > 0 ? null : () -> {
                    rows.lock(draft, palette);
                    lockOffset = Math.max(0, rows.size() - lockCapacity());
                })) tip = label(locked ? "already_locked" : "lock_hint");
        boolean canUndo = rows.comparing() || history.hasPrevious();
        if (icon(g, EDGE + 3 * stride, y, width, 18, BrushIcon.UNDO, awaiting == 0 && canUndo ? () -> {
            if (rows.comparing()) showSnapshot(rows.compare(rows.selected()));
            else restore(history.previous());
        } : null)) tip = label(rows.comparing() ? "return_draft" : "previous_hint");

        boolean enabled = !emptyInventory();
        if (icon(g, RIGHT - width - stride, y, width, 18, BrushIcon.MINUS,
                enabled && palette.canResize(-1) ? () -> resize(-1) : null))
            tip = label(palette.steps > 2 && !palette.canResize(-1)
                    ? "unpin_last" : "fewer_steps");
        if (icon(g, RIGHT - width, y, width, 18, BrushIcon.PLUS,
                enabled && palette.canResize(1) ? () -> resize(1) : null))
            tip = label("more_steps");
    }

    private int lockCapacity() {
        return Math.max(1, (panelHeight() - BrushLayout.FOOTER - BrushLayout.LOCKS_TOP) / BrushLayout.ROW_STEP);
    }

    private int lockedRows(GuiGraphicsExtractor g) {
        int top = BrushLayout.LOCKS_TOP - 24;
        if (rows.size() == 0) return top;
        int capacity = lockCapacity();
        lockOffset = Math.clamp(lockOffset, 0, Math.max(0, rows.size() - capacity));
        g.fill(EDGE, top, RIGHT, top + 1, LINE);
        text(g, label("locked_looks", rows.size()), EDGE, top + 8, TEXT);
        if (rows.size() > capacity) {
            icon(g, RIGHT - 36, top + 4, BrushIcon.LEFT, lockOffset == 0 ? null : () -> lockOffset--);
            icon(g, RIGHT - 16, top + 4, BrushIcon.RIGHT, lockOffset + capacity >= rows.size() ? null : () -> lockOffset++);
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
        if (icon(g, BrushLayout.EDIT_LEFT, top + 2, BrushIcon.PENCIL, awaiting > 0 ? null : () -> {
            if (!selected) showSnapshot(rows.compare(index));
            openEditor(-1);
        })) tip = label("edit_palette");
        if (over) tip = label(pattern.labelKey()) + " · " + label(selected ? "return_draft" : "try_palette");
        if (icon(g, RIGHT - 16, top + 2, BrushIcon.CLOSE, awaiting > 0 ? null : () -> rows.remove(index)))
            tip = label("remove_lock");
    }

    private enum Strip { ACTIVE, EDIT, SAVED }

    private void paletteStrip(GuiGraphicsExtractor g, List<String> colors, int centerY, Strip use,
                              BrushPreset.Controls saved) {
        int left = use == Strip.EDIT ? EDGE : BrushLayout.STRIP_LEFT;
        swatches.drawStrip(g, colors, left, centerY, (i, id, x, y, size, available) -> {
            if (!available) {
                if (button(g, x, y, size, size, "?", false, null)) tip = label("missing_mix", id);
                return;
            }
            boolean pinned = use == Strip.SAVED ? saved != null && saved.pinned(i) : palette.locked.containsKey(i);
            if (pinned) {
                g.fill(x + size - 7, y, x + size, y + 7, PANEL);
                g.fill(x + size - 6, y + 1, x + size - 1, y + 4, ACCENT);
                g.fill(x + size - 4, y + 4, x + size - 3, y + 6, ACCENT);
            }
            boolean editor = use == Strip.EDIT;
            Runnable click = switch (use) {
                case ACTIVE -> awaiting == 0 ? () -> openEditor(i) : null;
                case EDIT -> i == targetSlot ? this::togglePin : () -> target(i);
                case SAVED -> null;
            };
            boolean over = region(x, y, size, size, click);
            if (editor && i == targetSlot || use == Strip.ACTIVE && over) {
                int tint = editor ? ACCENT : TEXT;
                g.fill(x, y - 1, x + size, y, tint);
                g.fill(x, y + size, x + size, y + size + 1, tint);
                g.fill(x - 1, y - 1, x, y + size + 1, tint);
                g.fill(x + size, y - 1, x + size + 1, y + size + 1, tint);
            }
            if (over) {
                tip = name(id);
                if (!preview.creative()) tip += " · " + label("stock", preview.stock().getOrDefault(Pigments.swatch(id), 0));
                if (editor && i == targetSlot) tip += "\n" + label(pinned ? "palette_unpin" : "palette_pin");
                else if (use == Strip.ACTIVE || editor) tip += "\n" + label("target_swatch");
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
    PaletteBuilder.Scheme scheme() { return palette.scheme; }

    private void home(GuiGraphicsExtractor g) {
        BrushPattern current = BrushPattern.of(draft);
        patternStrip(g, current);
        paletteHeader(g);
        workingRow(g);
        paletteActions(g, current);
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
    int editingSwatch() { return targetSlot; }

    private void target(int index) {
        targetSlot = index;
        targetRole = index < 0 ? BrushColor.MAIN : palette.pick().forFace(palette.colors.get(index));
        if (!emptyInventory() && !colors().empty()) revealGroup(true);
    }

    private String colorTarget() {
        return targetSlot < 0 ? colorBase() : palette.colors.get(targetSlot);
    }

    int selectedColorSlot() { return colors().selectedSlot(); }
    String colorBlock(int index) { return colors().block(index); }

    private BrushColors colors() {
        String base = colorTarget();
        if (browser == null || stockOnly != palette.inventory || !browser.canSelect(base)) {
            stockOnly = palette.inventory;
            browser = new BrushColors(base, available(), preview.creative(), swatches);
            matches = null;
            atlasOffset = 0;
        }
        browser.select(base, targetSlot < 0 ? palette.pick().forFace(base) : targetRole);
        return browser;
    }

    private void startWith(String id, int group, boolean jump) {
        clearSearch();
        var color = group < 0 ? BrushColor.MAIN : colors().colorFor(id, group);
        if (targetSlot >= 0) {
            targetRole = color;
            if (palette.changesSlot(targetSlot, id, color))
                change(() -> palette.paintSlot(draft, targetSlot, id, color));
        } else if (!id.equals(colorBase()) || palette.pick().forFace(id) != color && !swatches.components(id).isEmpty()) {
            generate(() -> palette.startWith(id, color));
        }
        revealGroup(jump);
    }

    String atlasBlock(int index) {
        var block = colors().atlas(index);
        return block == null ? null : block.id();
    }

    int atlasX(int slot) { return colors().columns().x(slot); }
    int atlasWidth(int slot) { return colors().columns().width(slot); }
    int atlasRows() { return colors().rows(); }
    int atlasOffset() { return atlasOffset; }
    int colorGroup(String id) { return colors().group(id); }
    int activeColorGroup() { return colors().highlighted(); }
    List<String> colorMembers(int index) { return colors().members(index); }
    int colorGroup(String id, BrushColor role) { return colors().group(id, role); }
    Pigments.Tone colorTone(int index) { return colors().tone(index); }
    Pigments.Tone atlasTone(int index) { return colors().atlas(index).tone(); }

    int colorSize() { return BrushLayout.TILE; }
    int colorX(int slot) {
        return searchText().isBlank() ? colors().current().x(slot) : BrushLayout.colorX(slot, this::searchResult);
    }
    int colorY(int slot) {
        return searchText().isBlank() ? clusterY(activeColorGroup(), slot) : matches.y(slot);
    }

    private int gridBottom() { return BrushLayout.divider(panelHeight()); }

    private BrushColumn column() {
        var column = colors().column();
        column.view.resize(panelHeight());
        return column;
    }

    int clusterScroll() { return column().view.offset(); }
    int clusterMaxScroll() { return column().view.maximum(); }
    String clusterBlock(int group, int slot) { return colors().column().cluster(group).id(slot); }
    int clusterX(int group, int slot) { return colors().column().cluster(group).x(slot); }
    int clusterY(int group, int slot) {
        var column = column();
        return column.y(column.cluster(group), slot);
    }

    private void revealGroup(boolean jump) {
        int selected = colors().highlighted();
        if (selected < 0) return;
        if (jump) column().reveal(selected);
        int row = selected / BrushAtlas.COLUMNS;
        atlasOffset = Math.clamp(atlasOffset, Math.max(0, row - ATLAS_ROWS + 1), row);
    }

    private void colorTile(GuiGraphicsExtractor g, String id, int x, int y, int size, boolean base, Runnable action) {
        int top = Math.max(y, BrushLayout.GRID_TOP);
        int bottom = Math.min(y + size, gridBottom());
        if (bottom <= top) return;
        boolean hover = region(x, top, size, bottom - top, action);
        g.fill(x, y, x + size, y + size, base ? ACCENT : hover ? TEXT : FACE);
        int inset = base ? 2 : 1;
        swatches.draw(g, id, x + inset, y + inset, size - inset * 2);
        if (hover) tip = base && targetSlot < 0 ? label("color_base", name(id)) : name(id);
    }

    String searchText() { return search == null ? "" : search.getValue(); }
    String searchResult(int slot) { return matches == null ? null : matches.result(slot); }

    private void clearSearch() {
        if (search == null) return;
        if (search.isFocused()) setFocused(null);
        if (!searchText().isEmpty()) search.setValue("");
    }

    private void searchField(GuiGraphicsExtractor g) {
        boolean clear = !searchText().isEmpty();
        search.setWidth(WIDTH - (clear ? 18 : 0));
        //? if >=26.4 {
        /*search.extractRenderState(g);
        *///?} else if >=26.1 {
        search.extractRenderState(g, mouseX, mouseY, 0);
        //?} else {
        /*search.render(g, mouseX, mouseY, 0);
        *///?}
        if (clear && icon(g, RIGHT - 16, BrushLayout.SEARCH_TOP, 16, 16, BrushIcon.CLOSE, this::clearSearch))
            tip = label("clear_search");
    }

    private void searchResults(GuiGraphicsExtractor g, BrushColors colors) {
        if (matches == null) {
            matches = new BrushSearch(colors.choices(), this::name);
            matches.filter(searchText());
        }
        matches.view.resize(panelHeight());
        if (matches.rows() == 0) {
            center(g, label("no_results"), EDGE + WIDTH / 2, BrushLayout.GRID_TOP + 6, QUIET);
            return;
        }
        String target = colorTarget();
        for (int i = 0; matches.y(i) < gridBottom(); i++) {
            String id = matches.result(i);
            if (id == null) break;
            colorTile(g, id, colorX(i), colorY(i), colorSize(), id.equals(target),
                    () -> startWith(id, colors.group(id), true));
        }
    }

    private void gridScrollBar(GuiGraphicsExtractor g, BrushLayout.GridScroll view) {
        int scroll = view.offset(), content = view.content(), height = view.height();
        if (content <= height) return;
        int top = BrushLayout.GRID_TOP + height * scroll / content;
        int bottom = BrushLayout.GRID_TOP + height * (scroll + height) / content;
        g.fill(RIGHT - 1, BrushLayout.GRID_TOP, RIGHT + 1, gridBottom(), LINE);
        g.fill(RIGHT - 1, top, RIGHT + 1, bottom, QUIET);
    }

    private void colorPage(GuiGraphicsExtractor g) {
        searchField(g);
        if (emptyInventory() || colors().empty()) {
            center(g, label("no_choices"), EDGE + WIDTH / 2, BrushLayout.ATLAS_TOP, QUIET);
            return;
        }
        var colors = colors();
        var columns = colors.columns();
        int selected = colors.highlighted();
        int height = Math.min(12, 48 / Math.max(1, Math.min(colors.rows(), ATLAS_ROWS)));
        int last = Math.min(colors.rows(), atlasOffset + ATLAS_ROWS);
        for (int i = atlasOffset * BrushAtlas.COLUMNS; i < last * BrushAtlas.COLUMNS; i++) {
            var block = colors.atlas(i);
            if (block == null) continue;
            int x = columns.x(i), width = columns.width(i);
            int y = BrushLayout.ATLAS_TOP + (i / BrushAtlas.COLUMNS - atlasOffset) * height;
            boolean over = region(x, y, width, height, () -> startWith(block.id(), colors.group(block.id()), true));
            if (over) tip = name(block.id());
            if (over || i == selected) g.fill(x, y, x + width, y + height, over ? TEXT : ACCENT);
            int inset = i == selected ? 2 : over ? 1 : 0;
            if (i == selected) g.fill(x + 1, y + 1, x + width - 1, y + height - 1, PANEL);
            g.fill(x + inset, y + inset, x + width - inset, y + height - inset, 0xff000000 | block.tone().rgb());
        }
        if (colors.rows() > ATLAS_ROWS) {
            int top = BrushLayout.ATLAS_TOP + 48 * atlasOffset / colors.rows();
            int bottom = BrushLayout.ATLAS_TOP + 48 * last / colors.rows();
            g.fill(RIGHT + 1, BrushLayout.ATLAS_TOP, RIGHT + 3, BrushLayout.ATLAS_TOP + 48, LINE);
            g.fill(RIGHT + 1, top, RIGHT + 3, bottom, QUIET);
        }
        boolean searching = !searchText().isBlank();
        g.enableScissor(EDGE, BrushLayout.GRID_TOP, RIGHT, gridBottom());
        if (searching) searchResults(g, colors);
        else hueGroups(g, colors, selected);
        g.disableScissor();
        gridScrollBar(g, searching ? matches.view : colors.column().view);
    }

    private void hueGroups(GuiGraphicsExtractor g, BrushColors colors, int selected) {
        var column = column();
        for (var cluster : column.clusters()) {
            if (!column.visible(cluster)) continue;
            int group = cluster.group();
            for (int i = 0; i < BrushColors.CAPACITY; i++) {
                String id = cluster.id(i);
                if (id == null) continue;
                int y = column.y(cluster, i);
                if (y >= gridBottom() || y + colorSize() <= BrushLayout.GRID_TOP) continue;
                colorTile(g, id, cluster.x(i), y, colorSize(), group == selected && i == colors.selectedSlot(),
                        () -> startWith(id, group, false));
            }
        }
    }

    private void resize(int delta) {
        if (emptyInventory() || !palette.canResize(delta)) return;
        generate(() -> palette.resize(delta));
    }

    private void openEditor(int slot) {
        open("palette_edit");
        target(slot);
    }

    private void paletteEdit(GuiGraphicsExtractor g) {
        heading(g, label("edit_block"));
        if (targetSlot < 0) baseBlock(g);
        else paletteStrip(g, palette.colors, 56, Strip.EDIT, null);
        colorPage(g);
    }

    private void heading(GuiGraphicsExtractor g, String title) {
        if (icon(g, EDGE, 25, BrushIcon.BACK, this::back)) tip = label("back");
        center(g, fit(title, WIDTH - 40), EDGE + WIDTH / 2, 29, TEXT);
    }

    private Set<String> available() {
        return palette.inventory ? inStock(preview) : Set.of();
    }

    private static Set<String> inStock(BrushPreview preview) {
        var available = new HashSet<String>();
        preview.stock().forEach((id, count) -> { if (count > 0) available.add(id); });
        return available;
    }

    @Override public void tick() {
        if (!swatches.current()) {
            hits.clear();
            swatches = new SwatchFace(preview, transparentBlocks());
            browser = null;
        }
    }

    private void togglePin() {
        history.remember(draft, palette);
        palette.toggle(targetSlot);
        rows.remember(draft, palette);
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
            savedList.update(BrushMemory.entries(brush));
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
                ? () -> preset("load", saved) : null))
            tip = missing != null ? label("missing_mix", missing) : label("load_hint");
        var current = new BrushPreset(preview.settings(), palette.controls());
        boolean same = savedList.contains(current);
        boolean full = savedList.size() >= BrushMemory.MAX_MIXES;
        if (action(g, EDGE + 85, 224, 81, label("keep"), ready && !same && !full ? () -> preset("keep", current) : null))
            tip = label(same ? "saved" : full ? "mixes_full_hint" : "save_hint");
        if (savedList.confirming && saved != null) {
            center(g, label("delete_question"), EDGE + WIDTH / 2, 247, TEXT);
            action(g, EDGE, 259, 81, label("no_delete"), () -> savedList.confirming = false);
            action(g, EDGE + 85, 259, 81, label("delete"), ready ? () -> preset("delete_mix", saved) : null);
        } else if (action(g, EDGE, 259, WIDTH, label("delete_mix"), ready && saved != null
                ? () -> savedList.confirming = true : null)) tip = label("delete_hint");
    }

    private void savedRow(GuiGraphicsExtractor g, int index, boolean selected, boolean ready) {
        int y = BrushPaletteList.TOP + (index - savedList.first()) * BrushPaletteList.STRIDE;
        var entry = savedList.get(index);
        var settings = entry.settings();
        var pattern = BrushPattern.of(settings.mode(), settings.pattern());
        if (button(g, EDGE, y, WIDTH - 10, 26, "", selected, ready ? () -> savedList.select(index) : null))
            tip = label(pattern.labelKey()) + "\n" + label("saved_noise", Long.toString(settings.seed()));
        paletteStrip(g, settings.paletteStrip(), y + 13, Strip.SAVED, entry.controls());
        pattern.draw(g, RIGHT - 31, y + 5);
    }

    private void headerTitle(GuiGraphicsExtractor g, int titleWidth) {
        String title = preview.label();
        String header = font.width(title) > titleWidth && title.endsWith(" blocks")
                ? title.substring(0, title.length() - " blocks".length()) : title;
        if (font.width(header) > titleWidth && title.contains(" · "))
            header = title.substring(title.lastIndexOf(" · ") + 3);
        text(g, fit(header, titleWidth), EDGE, 8, TEXT);
        if (region(EDGE, 4, titleWidth, 16, null)) tip = title;
    }

    private int materialsButton(GuiGraphicsExtractor g, boolean header) {
        String title = label("materials") + "  >";
        int width = Math.min(WIDTH / 2, font.width(title) + 8);
        int x = header ? RIGHT - 20 - width : EDGE;
        int y = header ? 4 : panelHeight() - BrushLayout.FOOTER;
        if (button(g, x, y, width, header ? 16 : 17, title, false, () -> {
            materialsOpen = true;
            page = 0;
        })) tip = label("materials_hint");
        return width + 4;
    }

    private void footer(GuiGraphicsExtractor g, boolean editing, int titleWidth) {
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
        int space = editing ? titleWidth : WIDTH;
        if (!editing && !preview.creative() && !materialsOpen) space -= materialsButton(g, false);
        if (!message.isEmpty()) {
            String status = fit(message, space);
            text(g, status, editing ? EDGE : RIGHT - font.width(status), editing ? 8 : y + 4, pending ? QUIET : RED);
            if (region(editing ? EDGE : RIGHT - space, editing ? 4 : y, space, 16, null)) tip = message;
        } else if (editing) {
            headerTitle(g, titleWidth);
        }
        int divider = BrushLayout.divider(panelHeight());
        g.fill(EDGE, divider, RIGHT, divider + 1, LINE);
        int top = y + 27;
        int resetWidth = 65;
        if (button(g, EDGE, top, resetWidth, 17, label("reset"), false,
                !pending && history.canReset() ? () -> restore(history.reset(draft, palette)) : null))
            tip = label("reset_hint");
        int left = EDGE + resetWidth + 4;
        boolean hover = region(left, top, RIGHT - left, 17, ready ? this::apply : null);
        g.fill(left, top, RIGHT, top + 17, !ready ? 0xff303030 : hover ? 0xffffffff : ACCENT);
        center(g, fit(label("apply", preview.blocks().size()), RIGHT - left - 4),
                (left + RIGHT) / 2, top + 5, ready ? PANEL : QUIET);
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
        boolean editing = !materialsOpen && tab.equals("palette_edit");
        if (editing && !preview.creative()) titleWidth -= materialsButton(g, true);
        if (!editing) headerTitle(g, titleWidth);
        if (icon(g, RIGHT - BrushIcon.BUTTON, 4, BrushIcon.CLOSE, this::minimize)) tip = label("close");
        g.fill(EDGE, 21, RIGHT, 22, LINE);
        if (materialsOpen) costs(g, 0);
        else switch (tab) {
            case "home" -> home(g);
            case "mixes" -> savedPalettes(g);
            case "palette_edit" -> paletteEdit(g);
        }
        footer(g, editing, titleWidth);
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
        return loadingPreset || awaiting > 0 && !preview.settings().wheelMode().equals(BrushSettings.wheelMode(draft.mode));
    }

    @Override
    //? if >=26.1 {
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = event.x(), y = event.y();
        int button = event.button();
    //?} else {
    /*public boolean mouseClicked(double x, double y, int button) {
    *///?}
        if (!BrushLayout.acceptsClick(button)) return false;
        if (switchingMode() || !swatches.current()) return true;
        // The pointer may have moved since the last frame, especially on a scrollbar click.
        mouseX = (int) (x / scale());
        mouseY = (int) (y / scale());
        if (tab.equals("palette_edit") && !materialsOpen && search.isMouseOver(mouseX, mouseY)) {
            releaseMovement();
            setFocused(search);
            //? if >=26.1 {
            search.mouseClicked(new MouseButtonEvent(mouseX, mouseY, event.buttonInfo()), twice);
            //?} else {
            /*search.mouseClicked(mouseX, mouseY, button);
            *///?}
            return true;
        }
        if (search.isFocused()) setFocused(null);
        for (Hit hit : hits) {
            if (hit.over(mouseX, mouseY)) {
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
    //?} else {
    /*public boolean mouseReleased(double x, double y, int button) {
    *///?}
        dragOffset = -1;
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0) return false;
        if (switchingMode()) return true;
        if (tab.equals("mixes") && !materialsOpen) {
            if (awaiting == 0 && x / scale() < RIGHT + EDGE) {
                savedList.scroll(vertical);
                hits.clear();
            }
            return true;
        }
        // A click can arrive before the next frame rebuilds the rows after scrolling.
        hits.clear();
        int delta = vertical > 0 ? 1 : -1;
        boolean sidebar = x / scale() < RIGHT + EDGE;
        if (materialsOpen) {
            if (sidebar) page -= delta;
        } else if (tab.equals("palette_edit")) {
            if (!sidebar || emptyInventory()) return true;
            double localY = y / scale();
            if (localY >= BrushLayout.GRID_TOP && localY < gridBottom()) {
                if (searchText().isBlank()) column().view.scrollBy(-delta);
                else if (matches != null) matches.view.scrollBy(-delta);
            } else if (localY < BrushLayout.GRID_TOP) {
                atlasOffset = Math.clamp(atlasOffset - delta, 0, Math.max(0, atlasRows() - ATLAS_ROWS));
            }
        } else if (sidebar && tab.equals("home") && y / scale() >= BrushLayout.LOCKS_TOP) {
            lockOffset = Math.clamp(lockOffset - delta, 0, Math.max(0, rows.size() - lockCapacity()));
        }
        return true;
    }

    @Override
    //? if >=26.1 {
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
    //?} else {
    /*public boolean keyPressed(int key, int scan, int modifiers) {
    *///?}
        if (key == InputConstants.KEY_ESCAPE) {
            if (!materialsOpen && tab.equals("palette_edit") && (search.isFocused() || !searchText().isEmpty())) clearSearch();
            else back();
            return true;
        }
        //? if >=26.1 {
        if (search.isFocused()) {
            search.keyPressed(event);
            return true;
        }
        return movement(binding -> binding.matches(event), true) || super.keyPressed(event);
        //?} else {
        /*if (search.isFocused()) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return movement(binding -> binding.matches(key, scan), true) || super.keyPressed(key, scan, modifiers);
        *///?}
    }

    @Override
    //? if >=26.1 {
    public boolean keyReleased(KeyEvent event) {
        return movement(binding -> binding.matches(event), false) || super.keyReleased(event);
    }
    //?} else {
    /*public boolean keyReleased(int key, int scan, int modifiers) {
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

    private void minimize() {
        onClose();
    }

    private void releaseMovement() {
        for (var binding : heldMovement) binding.setDown(false);
        heldMovement.clear();
    }

    @Override public void removed() {
        releaseMovement();
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }
}
