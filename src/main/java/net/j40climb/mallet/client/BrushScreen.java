package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.function.IntConsumer;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.WorkshopStates;
import net.j40climb.mallet.brush.BrushPreview;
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

/** A non-pausing sidebar. Esc leaves the selection locked. Clear explicitly releases it. */
final class BrushScreen extends Screen {
    private static final int EDGE = 6, WIDTH = 166, RIGHT = EDGE + WIDTH;
    private static final int TEXT = 0xfffaf5ff, GOLD = 0xffffd48b, QUIET = 0xffcec2d6;
    private static final int MINT = 0xff90e8c6, RED = 0xffff9e97;
    private static final List<String> TABS = List.of("mix", "style", "depth", "select");
    private static final List<String> STYLES = List.of("flat","patches","random","blend","vertical",
            "horizontal","ground","shadow","runoff","depth_only");
    private static final String[] SHAPES = { "stairs", "walls", "slabs" };
    private static final String[] PRESETS = { "flat", "light", "worn", "ruined" };
    private static final int[] DEPTH = { 0, 15, 35, 70 }, MASK = { 7, 1, 3, 7 };

    private record Hit(int x, int y, int width, int height, Runnable click) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private final Map<String, ItemStack> items = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private BrushPreview preview;
    private BrushDraft draft;
    private String tab, tip;
    private int mouseX, mouseY, page, editing, shape = -1;
    private boolean comparing, dragging, inventory;
    private int awaiting;
    private List<String> choices = List.of();
    private List<String> costs = List.of();
    private int suggestions;

    BrushScreen(BrushPreview preview) {
        super(Component.translatable("brush.builders_workshop.title"));
        refresh(preview);
        inventory = !preview.creative();
        tab = draft.mode.equals("depth") ? "depth" : "mix";
    }

    void refresh(BrushPreview next) {
        preview = next;
        costs = preview.costs().keySet().stream()
                .sorted(Comparator.<String>comparingInt(id -> BrushDraft.missing(preview, id)).reversed()
                        .thenComparingInt(id -> -preview.costs().get(id)).thenComparing(id -> id)).toList();
        hits.clear();
        // Updates and replies are ordered. A -> B -> A must wait for the last A.
        if (awaiting > 0 && --awaiting > 0 && !next.open()) return;
        awaiting = 0;
        draft = new BrushDraft(next.settings());
        if ("picker".equals(tab)) {
            if (editing > draft.mix.size()) open("mix");
            else choices();
        }
    }

    private void update() {
        awaiting++;
        BrushNetwork.send("update", preview.id(), draft.settings());
    }

    private void command(String action) {
        boolean refresh = action.equals("reset") || action.equals("recall");
        if (refresh) {
            awaiting++;
            open("mix");
        }
        BrushNetwork.send(action, preview.id(), null);
        if (!refresh) onClose();
    }

    private void open(String name) {
        tab = name;
        page = 0;
        shape = -1;
    }

    private static String label(String key, Object... args) {
        return Component.translatable("brush.builders_workshop." + key, args).getString();
    }

    private ItemStack item(String id) {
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

    private boolean button(GuiGraphicsExtractor g, int x, int y, int w, int h, String text,
                           boolean active, Runnable action) {
        var hit = new Hit(x, y, w, h, action);
        boolean hover = hit.over(mouseX, mouseY);
        if (action != null) hits.add(hit);
        int face = action == null ? 0xff292431 : hover ? 0xff65506f : active ? 0xff543f60 : 0xff3b3043;
        g.fill(x, y, x + w, y + h, face);
        if (active || hover) g.fill(x, y + h - 1, x + w, y + h, active ? GOLD : QUIET);
        if (!text.isEmpty()) {
            g.centeredText(font, fit(text, w - 4), x + w / 2, y + (h - 8) / 2,
                    action == null ? 0xff9a8da5 : active || hover ? GOLD : TEXT);
            if (hover && font.width(text) > w - 4) tip = text;
        }
        return hover;
    }

    private void counter(GuiGraphicsExtractor g, int y, String key, int value, int min, int max,
                         int step, IntConsumer set) {
        button(g, EDGE, y, 19, 16, "−", false, value == min ? null : () -> {
            set.accept(Math.max(min, value - step));
            update();
        });
        button(g, RIGHT - 19, y, 19, 16, "+", false, value == max ? null : () -> {
            set.accept(Math.min(max, value + step));
            update();
        });
        g.centeredText(font, label(key) + "  " + value + (max == 100 ? "%" : ""), EDGE + WIDTH / 2, y + 3, TEXT);
        g.fill(EDGE + 22, y + 14, RIGHT - 22, y + 15, 0xff544259);
        g.fill(EDGE + 22, y + 14, EDGE + 22 + (WIDTH - 44) * value / max, y + 15, MINT);
    }

    private void swatch(GuiGraphicsExtractor g, String id, int x, int y, int width, boolean chosen, Runnable action) {
        boolean hover = button(g, x, y, width, 22, "", chosen, action);
        g.item(item(id), x + (width - 16) / 2, y + 1);
        g.fill(x + 2, y + 18, x + width - 2, y + 21, 0xff000000 | Pigments.rgb(id));
        if (hover) tip = name(id) + (preview.creative() ? "" : " · " + label("stock", preview.stock().getOrDefault(id, 0)));
    }

    private void mix(GuiGraphicsExtractor g) {
        for (int i = 0; i < draft.mix.size(); i++) {
            int index = i;
            swatch(g, draft.mix.get(i), EDGE + i * 28, 43, 26, i == 0, () -> picker(index, -1));
        }
        if (draft.mix.size() < 5) button(g, EDGE + draft.mix.size() * 28, 43, 26, 22,
                "+", false, () -> picker(draft.mix.size(), -1));
        boolean flat = style().equals("flat");
        boolean depthOnly = draft.mode.equals("depth");
        boolean gradient = draft.mode.equals("gradient");
        boolean scatter = style().equals("random");
        if (flat || depthOnly || gradient || scatter) {
            String hint = depthOnly ? "shape_hint" : flat ? "flat_hint" : gradient ? "gradient_hint" : "random_hint";
            g.centeredText(font, label(hint), EDGE + WIDTH / 2, 72, QUIET);
        } else {
            button(g, EDGE, 68, 82, 16, label("original"), !draft.darker, () -> { draft.darker = false; update(); });
            button(g, EDGE + 84, 68, 82, 16, label("darker"), draft.darker, () -> { draft.darker = true; update(); });
        }
        if (depthOnly) counter(g, 87, "depth", draft.depth, 0, 100, 5, n -> draft.depth = n);
        else counter(g, 87, "intensity", draft.intensity, 0, 100, 5, n -> draft.intensity = n);
        if (!flat && !depthOnly && !scatter)
            counter(g, 106, "size", draft.size, 1, 12, 1, n -> draft.size = n);
        if (draft.mode.equals("weather"))
            counter(g, 125, "reach", draft.reach, 1, 12, 1, n -> draft.reach = n);
        else if (flat || scatter)
            button(g, EDGE, 112, WIDTH, 18, label("choose_style"), false, () -> open("style"));
        else if (depthOnly)
            button(g, EDGE, 112, WIDTH, 18, label("choose_shape"), false, () -> open("depth"));
        button(g, EDGE, 144, 82, 16, label(style()), true, () -> open("style"));
        button(g, EDGE + 84, 144, 82, 16, label("shuffle"), false, () -> { draft.seed++; update(); });
        if (panelHeight() >= 270) {
            g.centeredText(font, label("mix_help"), EDGE + WIDTH / 2, 169, QUIET);
            g.centeredText(font, label("scroll"), EDGE + WIDTH / 2, 182, QUIET);
        }
    }

    private String style() {
        return switch (draft.mode) {
            case "paint", "single" -> "flat";
            case "depth" -> "depth_only";
            default -> draft.pattern;
        };
    }

    private void styles(GuiGraphicsExtractor g) {
        for (int i = 0; i < STYLES.size(); i++) {
            String style = STYLES.get(i);
            button(g, EDGE + i % 2 * 84, 43 + i / 2 * 20, 82, 18, label(style), style().equals(style), () -> {
                draft.mode = switch (style) {
                    case "flat" -> "paint";
                    case "vertical", "horizontal" -> "gradient";
                    case "shadow", "runoff", "ground" -> "weather";
                    case "depth_only" -> "depth";
                    default -> "texture";
                };
                draft.pattern = style.equals("flat") || style.equals("depth_only") ? "patches" : style;
                if (draft.mode.equals("depth") && draft.depth == 0) draft.depth = 35;
                open(draft.mode.equals("depth") ? "depth" : "mix");
                update();
            });
        }
        g.centeredText(font, label("style_help"), EDGE + WIDTH / 2, 148, QUIET);
    }

    private void depth(GuiGraphicsExtractor g) {
        for (int i = 0; i < PRESETS.length; i++) {
            int index = i;
            button(g, EDGE + i * 42, 43, 40, 17, label(PRESETS[i]), draft.depth == DEPTH[i] && draft.mask == MASK[i],
                    () -> { draft.preset(DEPTH[index], MASK[index]); update(); });
        }
        counter(g, 63, "depth", draft.depth, 0, 100, 5, n -> draft.depth = n);
        for (int i = 0; i < SHAPES.length; i++) {
            int bit = 1 << i, index = i, y = 82 + 20 * i;
            String id = draft.overrides[i];
            button(g, EDGE, y, 55, 18, label(SHAPES[i]), (draft.mask & bit) != 0,
                    () -> { draft.mask ^= bit; update(); });
            button(g, EDGE + 57, y, 109, 18, id.isEmpty() ? label("auto") : name(id),
                    !id.isEmpty(), () -> picker(-1, index));
        }
        button(g, EDGE, 143, WIDTH, 17, label("similar"), draft.similar,
                () -> { draft.similar = !draft.similar; update(); });
    }

    private void select(GuiGraphicsExtractor g) {
        var actions = List.of("piece", "surface", "rectangle", "single", "add", "sample", "recall", "cancel");
        for (int i = 0; i < actions.size(); i++) {
            String action = actions.get(i);
            button(g, EDGE + i % 2 * 84, 43 + i / 2 * 21, 82, 19, label(action), false,
                    awaiting > 0 ? null : () -> command(action));
        }
        g.centeredText(font, label("aim"), EDGE + WIDTH / 2, 133, QUIET);
        g.centeredText(font, label("middle"), EDGE + WIDTH / 2, 147, QUIET);
    }

    private void picker(int index, int override) {
        open("picker");
        editing = index;
        shape = override;
        choices();
    }

    private void choices() {
        var available = new HashSet<String>();
        if (inventory) preview.stock().forEach((id, count) -> { if (count > 0) available.add(id); });
        var ordered = new LinkedHashSet<String>();
        if (shape < 0 && (!inventory || !available.isEmpty())) {
            String sample = draft.mix.get(editing < draft.mix.size() ? editing : 0);
            ordered.addAll(Pigments.suggest(sample, available));
        }
        suggestions = ordered.size();
        var all = shape < 0 ? Pigments.catalog() : WorkshopStates.shapes(1 << shape);
        all.stream().filter(id -> !inventory || available.contains(id))
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()).forEach(ordered::add);
        choices = List.copyOf(ordered);
    }

    private void choose(String id) {
        if (shape < 0) {
            draft.choose(editing, id);
            open("mix");
        } else {
            draft.overrides[shape] = id;
            draft.mask |= 1 << shape;
            open("depth");
        }
        update();
    }

    private int paginate(GuiGraphicsExtractor g, int count, int capacity) {
        int last = Math.max(0, (count - 1) / capacity);
        page = Math.clamp(page, 0, last);
        int y = panelHeight() - 95;
        button(g, EDGE, y, 37, 16, "<", false, page == 0 ? null : () -> page--);
        button(g, RIGHT - 37, y, 37, 16, ">", false, page == last ? null : () -> page++);
        g.centeredText(font, (page + 1) + " / " + (last + 1), EDGE + WIDTH / 2, y + 4, QUIET);
        return page * capacity;
    }

    private void picker(GuiGraphicsExtractor g) {
        button(g, EDGE, 43, 47, 17, label("back"), false, () -> open(shape < 0 ? "mix" : "depth"));
        button(g, EDGE + 49, 43, 65, 17, label("inventory"), inventory, () -> {
            inventory = !inventory;
            page = 0;
            choices();
        });
        boolean removable = editing < draft.mix.size() && draft.mix.size() > 1;
        button(g, EDGE + 116, 43, 50, 17, label(shape < 0 ? "remove" : "auto"), false,
                shape >= 0 ? () -> choose("") : !removable ? null : () -> {
                    draft.remove(editing);
                    open("mix");
                    update();
                });
        int capacity = Math.max(1, (panelHeight() - 172) / 23) * 7;
        int start = paginate(g, choices.size(), capacity);
        String header = choices.isEmpty() ? "empty" : shape >= 0 ? SHAPES[shape]
                : start < suggestions ? "suggestions" : "shades";
        g.centeredText(font, label(header), EDGE + WIDTH / 2, 64, start < suggestions ? GOLD : QUIET);
        for (int i = 0; i < capacity && start + i < choices.size(); i++) {
            String id = choices.get(start + i);
            int x = EDGE + (i % 7) * 24, y = 76 + i / 7 * 23;
            boolean inMix = shape < 0 ? draft.mix.contains(id) : draft.overrides[shape].equals(id);
            boolean disabled = shape < 0 && inMix && editing == draft.mix.size();
            swatch(g, id, x, y, 22, inMix, disabled ? null : () -> choose(id));
            if (start + i < suggestions) g.fill(x, y, x + 4, y + 4, GOLD);
        }
    }

    private void costs(GuiGraphicsExtractor g, int top, boolean paged) {
        int capacity = (panelHeight() - (paged ? 96 : 78) - top - 12) / 18;
        if (capacity < 1 || costs.isEmpty()) return;
        g.centeredText(font, label(preview.creative() ? "creative" : "spend"), EDGE + WIDTH / 2, top, QUIET);
        int start = paged ? paginate(g, costs.size(), capacity) : 0;
        for (int i = 0; i < capacity && start + i < costs.size(); i++) {
            String id = costs.get(start + i);
            int y = top + 12 + i * 18;
            int amount = preview.costs().get(id);
            boolean missing = BrushDraft.missing(preview, id) > 0;
            String number = amount < 0 ? "+" + -amount : amount + (preview.creative() ? "" :
                    "/" + preview.stock().getOrDefault(id, 0));
            int numberWidth = font.width(number);
            String full = name(id);
            g.item(item(id), EDGE, y);
            g.centeredText(font, fit(full, WIDTH - 22 - numberWidth), EDGE + (WIDTH - numberWidth + 17) / 2, y + 4, TEXT);
            g.centeredText(font, number, RIGHT - (numberWidth + 1) / 2, y + 4, missing ? RED : amount < 0 ? MINT : GOLD);
            if (mouseY >= y && mouseY < y + 18 && mouseX < RIGHT)
                tip = full + (missing ? " · " + label("missing", BrushDraft.missing(preview, id)) : "");
        }
    }

    private void footer(GuiGraphicsExtractor g) {
        int y = panelHeight() - 75;
        boolean pending = awaiting > 0;
        int missing = BrushDraft.missing(preview);
        boolean ready = !pending && preview.message().isBlank() && missing == 0 && !preview.blocks().isEmpty();
        String materials = label("materials", preview.blocks().size());
        button(g, EDGE, y, WIDTH, 17, materials, tab.equals("costs"), () -> open(tab.equals("costs") ? "mix" : "costs"));
        String message = pending ? label("pending") : !preview.message().isBlank() ? preview.message() :
                missing != 0 ? label("missing", missing) : label("compare");
        g.centeredText(font, fit(message, WIDTH), EDGE + WIDTH / 2, y + 21, ready ? QUIET : RED);
        if (mouseX < RIGHT && mouseY >= y + 18 && mouseY < y + 32) tip = message;
        button(g, EDGE, y + 33, 60, 17, label("reset"), false, pending ? null : () -> command("reset"));
        button(g, EDGE + 62, y + 33, 104, 17, label("keep"), false, pending ? null : () -> command("keep"));
        button(g, EDGE, y + 52, 60, 18, label("cancel"), false, () -> command("cancel"));
        button(g, EDGE + 62, y + 52, 104, 18, label("apply"), ready, ready ? () -> command("apply") : null);
    }

    BrushPreview preview() { return preview; }

    // Keep the crosshair visible even at the minimum GUI width.
    float scale() {
        return Math.min(1f, Math.min((width / 2f - 8) / (RIGHT + EDGE), height / 240f));
    }

    int panelHeight() {
        return Math.max(240, (int) (height / scale()));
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
            g.centeredText(font, label("before"), width / 2, 10, GOLD);
            return;
        }
        //? if >=26.1 {
        g.pose().pushMatrix().scale(scale(), scale());
        //?} else {
        /*g.pose().pushPose();
        g.pose().scale(scale(), scale(), 1);
        *///?}
        g.fill(0, 0, RIGHT + EDGE, panelHeight(), 0xf31f1926);
        g.fill(RIGHT + EDGE - 1, 0, RIGHT + EDGE, panelHeight(), 0xff8c7499);
        String title = label("locked", preview.label());
        g.centeredText(font, fit(title, WIDTH - 20), EDGE + WIDTH / 2 - 10, 8, MINT);
        if (button(g, RIGHT - 17, 4, 17, 16, "×", false, this::minimize)) tip = label("close");
        for (int i = 0; i < TABS.size(); i++) {
            String key = TABS.get(i);
            button(g, EDGE + 42 * i, 23, 40, 17, label(key), tab.equals(key), () -> open(key));
        }
        switch (tab) {
            case "mix" -> mix(g);
            case "style" -> styles(g);
            case "depth" -> depth(g);
            case "select" -> select(g);
            case "picker" -> picker(g);
            case "costs" -> costs(g, 46, true);
        }
        if (TABS.contains(tab)) costs(g, tab.equals("mix") ? 201 : 171, false);
        footer(g);
        if (tip != null) {
            int tx = RIGHT + EDGE + 6, ty = Math.clamp(mouseY, 4, panelHeight() - 16);
            String value = fit(tip, (int)(width / scale()) - tx - 10);
            g.fill(tx, ty - 3, tx + font.width(value) + 8, ty + 12, 0xf31f1926);
            g.centeredText(font, value, tx + 4 + font.width(value) / 2, ty, TEXT);
        }
        //? if >=26.1 {
        g.pose().popMatrix();
        //?} else {
        /*g.pose().popPose();
        *///?}
    }

    @Override
    //? if >=26.1 {
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = event.x(), y = event.y();
        int button = event.button();
    //?} else {
    /*public boolean mouseClicked(double x, double y, int button) {
    *///?}
        if (comparing || button != 0) return false;
        for (Hit hit : hits) {
            if (hit.over(x / scale(), y / scale())) {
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
    //?} else {
    /*public boolean mouseReleased(double x, double y, int button) {
    *///?}
        dragging = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || comparing) return false;
        int delta = vertical > 0 ? 1 : -1;
        if (x / scale() < RIGHT + EDGE && (tab.equals("picker") || tab.equals("costs"))) page -= delta;
        else {
            if (tab.equals("depth") || draft.mode.equals("depth")) draft.depth = Math.clamp(draft.depth + delta * 5, 0, 100);
            else draft.intensity = Math.clamp(draft.intensity + delta * 5, 0, 100);
            update();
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
        if (key == InputConstants.KEY_SPACE) {
            BrushClient.compare(comparing = true);
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            if (tab.equals("picker") || tab.equals("costs")) open(shape < 0 ? "mix" : "depth");
            else minimize();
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
        if (event.key() != InputConstants.KEY_SPACE) return super.keyReleased(event);
    //?} else {
    /*public boolean keyReleased(int key, int scan, int modifiers) {
        if (key != InputConstants.KEY_SPACE) return super.keyReleased(key, scan, modifiers);
    *///?}
        BrushClient.compare(comparing = false);
        return true;
    }

    private void minimize() {
        BrushClient.remind(minecraft);
        onClose();
    }

    @Override public void removed() {
        BrushClient.compare(false);
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }
}
