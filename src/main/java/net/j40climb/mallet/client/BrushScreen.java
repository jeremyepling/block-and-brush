package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import java.util.function.IntConsumer;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.ToolTarget;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.Direction;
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
    private static final int EDGE = 6, WIDTH = BrushLayout.WIDTH - EDGE * 2, RIGHT = EDGE + WIDTH;
    private static final int PANEL = 0xff202020, LINE = 0xff474747, FACE = 0xff393939, HOVER = 0xff525252;
    private static final int TEXT = 0xfff5f5f5, QUIET = 0xffbcbcbc, RED = 0xffff9898;
    private static final List<String> TABS = List.of("paint", "depth", "select");
    private static final List<String> STYLES = List.of("flat","patches","random","blend","vertical",
            "horizontal","ground","shadow","runoff","depth_only");
    private static final String[] SHAPES = { "stairs", "walls", "slabs" };
    private static final String[] PRESETS = { "no_depth", "light", "worn", "ruined" };
    private static final int[] DEPTH = { 0, 15, 35, 70 }, MASK = { 7, 1, 3, 7 };

    private record Hit(int x, int y, int width, int height, Runnable click) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private final SwatchFace swatches;
    private String hovered;
    private BrushSettings trial;
    private boolean sendTrial;
    private final Map<String, ItemStack> items = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private BrushPreview preview;
    private BrushDraft draft;
    private String tab, tip;
    private int mouseX, mouseY, page, pickerPage, editing, shape = -1;
    private boolean comparing, dragging, inventory, supplies;
    private int awaiting;
    private List<String> choices = List.of();
    private List<String> costs = List.of();
    private int suggestions;

    BrushScreen(BrushPreview preview) {
        super(Component.translatable("brush.builders_workshop.title"));
        var player = net.minecraft.client.Minecraft.getInstance().player;
        var hit = player == null ? null : ToolTarget.pick(player);
        swatches = new SwatchFace(hit == null ? Direction.NORTH : hit.getDirection());
        refresh(preview);
        inventory = !preview.creative();
        tab = draft.mode.equals("depth") ? "depth" : "paint";
    }

    void refresh(BrushPreview next) {
        hover(null);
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
            if (editing > draft.mix.size()) open("paint");
            else choices();
        }
    }

    private void update() {
        hover(null);
        awaiting++;
        BrushClient.editorRequest(minecraft);
        BrushNetwork.send("update", preview.id(), draft.settings());
    }

    private void command(String action) {
        boolean refresh = action.equals("reset") || action.equals("recall");
        if (refresh) open("paint");
        refresh |= action.equals("lock") || action.equals("unlock");
        if (refresh) awaiting++;
        BrushClient.editorRequest(minecraft);
        BrushNetwork.send(action, preview.id(), null);
        if (!refresh) onClose();
    }

    private void open(String name) {
        hover(null);
        supplies = false;
        tab = name;
        page = 0;
        shape = -1;
    }

    private String currentTab() {
        return switch (tab) {
            case "picker" -> shape < 0 ? "paint" : "depth";
            case "style" -> "paint";
            default -> tab;
        };
    }

    private void back() {
        if (supplies) {
            supplies = false;
            page = pickerPage;
        } else if (!TABS.contains(tab)) open(currentTab());
        else minimize();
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
        if (active) g.fill(x, y + h - 2, x + w, y + h, TEXT);
        if (!text.isEmpty()) {
            center(g, fit(text, w - 4), x + w / 2, y + (h - 8) / 2, action == null ? 0xff999999 : TEXT);
            if (hover && font.width(text) > w - 4) tip = text;
        }
        return hover;
    }

    private boolean link(GuiGraphicsExtractor g, int x, int y, int w, String title, Runnable action) {
        boolean hover = region(x, y, w, 17, action);
        if (hover && action != null) g.fill(x, y, x + w, y + 17, FACE);
        center(g, title, x + w / 2, y + 4, action == null ? 0xff898989 : hover ? TEXT : QUIET);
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
        String number = value + (max == 100 ? "%" : "");
        text(g, label(key), EDGE + 24, y + 2, QUIET);
        text(g, number, RIGHT - 24 - font.width(number), y + 2, TEXT);
        g.fill(EDGE + 24, y + 13, RIGHT - 24, y + 15, LINE);
        g.fill(EDGE + 24, y + 13, EDGE + 24 + (WIDTH - 48) * value / max, y + 15, TEXT);
        if (max == 100 && region(EDGE + 19, y, WIDTH - 38, 16, null)) tip = label("scroll");
    }

    private boolean swatch(GuiGraphicsExtractor g, String id, int x, int y, int width, boolean chosen, Runnable action) {
        boolean hover = region(x, y, width, 22, action);
        g.fill(x, y, x + width, y + 22, chosen ? TEXT : hover ? QUIET : FACE);
        // Raw face sprites lose leaf tint and hide the difference between planks and fences.
        if (Pigments.shape(id) == BrushSettings.Shape.FULL)
            swatches.draw(g, item(id), x + (width - 20) / 2, y + 1);
        else g.item(item(id), x + (width - 16) / 2, y + 3);
        if (hover) {
            tip = name(id) + (preview.creative() ? "" : " · " + label("stock", preview.stock().getOrDefault(id, 0)));
            if (tab.equals("paint")) tip += "\n" + label("mix_help");
        }
        return hover && action != null;
    }

    private int paint(GuiGraphicsExtractor g) {
        for (int i = 0; i < draft.mix.size(); i++) {
            int index = i;
            swatch(g, draft.mix.get(i), EDGE + i * 31, 48, 28, false, () -> picker(index, -1));
        }
        if (draft.mix.size() < 5 && button(g, EDGE + draft.mix.size() * 31, 48, 28, 22,
                "+", false, () -> picker(draft.mix.size(), -1))) tip = label("add_shade");

        String pattern = style();
        boolean shuffle = BrushLayout.canShuffle(draft);
        int selector = shuffle ? WIDTH - 55 : WIDTH;
        if (button(g, EDGE, 75, selector, 18, "", false, () -> open("style"))) {
            tip = label(switch (pattern) {
                case "flat" -> "flat_hint";
                case "depth_only" -> "shape_hint";
                case "vertical", "horizontal" -> "gradient_hint";
                case "random" -> "random_hint";
                default -> "style_help";
            });
        }
        String value = label(pattern) + " >";
        text(g, fit(label("pattern"), selector - 14 - font.width(value)), EDGE + 5, 80, QUIET);
        text(g, value, EDGE + selector - 5 - font.width(value), 80, TEXT);
        if (shuffle && button(g, RIGHT - 51, 75, 51, 18, label("shuffle"), false, () -> {
            draft.seed++;
            update();
        })) tip = label("shuffle_hint");

        if (draft.mode.equals("depth")) {
            counter(g, 97, "depth", draft.depth, 0, 100, 5, n -> draft.depth = n);
            button(g, EDGE, 117, WIDTH, 18, label("choose_shape"), false, () -> open("depth"));
            return 135;
        }
        counter(g, 97, "intensity", draft.intensity, 0, 100, 5, n -> draft.intensity = n);
        int y = 115;
        boolean sized = !pattern.equals("flat") && !pattern.equals("random");
        if (sized) {
            counter(g, y, "size", draft.size, 1, 12, 1, n -> draft.size = n);
            y += 18;
        }
        if (draft.mode.equals("weather")) {
            counter(g, y, "reach", draft.reach, 1, 12, 1, n -> draft.reach = n);
            y += 18;
        }
        boolean tone = sized && !draft.mode.equals("gradient");
        String filter = label("shape_filter") + " " + label("shape_" + draft.shape.name().toLowerCase(Locale.ROOT)) + " >";
        if (button(g, EDGE, y, tone ? 80 : WIDTH, 15, filter, draft.shape != BrushSettings.Shape.ALL,
                () -> { draft.cycleShape(); update(); })) tip = label("shape_filter_hint");
        if (tone) {
            button(g, EDGE + 82, y, 44, 15, label("original"), !draft.darker, () -> { draft.darker = false; update(); });
            button(g, EDGE + 128, y, 38, 15, label("darker"), draft.darker, () -> { draft.darker = true; update(); });
        }
        return y + 15;
    }

    private String style() {
        return switch (draft.mode) {
            case "paint", "single" -> "flat";
            case "depth" -> "depth_only";
            default -> draft.pattern;
        };
    }

    private void heading(GuiGraphicsExtractor g, String title) {
        button(g, EDGE, 46, 47, 16, label("back"), false, this::back);
        center(g, title, EDGE + WIDTH / 2, 50, TEXT);
    }

    private void styles(GuiGraphicsExtractor g) {
        heading(g, label("pattern"));
        for (int i = 0; i < STYLES.size(); i++) {
            String style = STYLES.get(i);
            button(g, EDGE + i % 2 * 84, 64 + i / 2 * 21, 82, 17, label(style), style().equals(style), awaiting > 0 ? null : () -> {
                draft.mode = switch (style) {
                    case "flat" -> "paint";
                    case "vertical", "horizontal" -> "gradient";
                    case "shadow", "runoff", "ground" -> "weather";
                    case "depth_only" -> "depth";
                    default -> "texture";
                };
                draft.pattern = style.equals("flat") || style.equals("depth_only") ? "patches" : style;
                if (draft.mode.equals("depth") && draft.depth == 0) draft.depth = 35;
                open(draft.mode.equals("depth") ? "depth" : "paint");
                update();
            });
        }
    }

    private void depth(GuiGraphicsExtractor g) {
        for (int i = 0; i < PRESETS.length; i++) {
            int index = i;
            button(g, EDGE + i * 42, 47, 40, 17, label(PRESETS[i]), draft.depth == DEPTH[i] && draft.mask == MASK[i],
                    () -> { draft.preset(DEPTH[index], MASK[index]); update(); });
        }
        counter(g, 68, "depth", draft.depth, 0, 100, 5, n -> draft.depth = n);
        for (int i = 0; i < SHAPES.length; i++) {
            int bit = 1 << i, index = i, y = 88 + 20 * i;
            String id = draft.overrides[i];
            button(g, EDGE, y, 55, 18, label(SHAPES[i]), (draft.mask & bit) != 0,
                    () -> { draft.mask ^= bit; update(); });
            button(g, EDGE + 57, y, 109, 18, id.isEmpty() ? label("auto") : name(id),
                    !id.isEmpty(), () -> picker(-1, index));
        }
        button(g, EDGE, 148, WIDTH, 17, label("similar"), draft.similar,
                () -> { draft.similar = !draft.similar; update(); });
    }

    private void select(GuiGraphicsExtractor g) {
        var actions = List.of("piece", "surface", "rectangle", "single", "sample", "recall");
        for (int i = 0; i < actions.size(); i++) {
            String action = actions.get(i);
            if (button(g, EDGE + i % 2 * 84, 47 + i / 2 * 22, 82,
                    19, label(action), false, awaiting > 0 ? null : () -> command(action))) {
                tip = label("select_" + action);
            }
        }
        if (!minecraft.options.keyAttack.isUnbound()) {
            String attack = HudShortcut.label(minecraft.options.keyAttack);
            center(g, fit(label("extend", attack), WIDTH), EDGE + WIDTH / 2, 117, QUIET);
        }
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
            ordered.addAll(preview.creative() ? Pigments.creativeSuggestions(sample, available, draft.shape)
                    : Pigments.suggest(sample, available, draft.shape));
        }
        suggestions = ordered.size();
        var all = shape < 0 ? Pigments.catalog(preview.creative(), draft.shape) : WorkshopStates.shapes(1 << shape);
        all.stream().filter(id -> !inventory || available.contains(id))
                .sorted(Comparator.comparingDouble(Pigments::lightness).reversed()).forEach(ordered::add);
        choices = List.copyOf(ordered);
    }

    private void replace(BrushDraft target, String id) {
        if (shape < 0) target.choose(editing, id);
        else {
            target.overrides[shape] = id;
            target.mask |= 1 << shape;
        }
    }

    private void choose(String id) {
        replace(draft, id);
        open(shape < 0 ? "paint" : "depth");
        update();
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
        return "picker".equals(tab) && !supplies && !comparing && awaiting == 0
                && preview.id() == result.id() && result.settings().equals(trial);
    }

    private int paginate(GuiGraphicsExtractor g, int count, int capacity) {
        int last = Math.max(0, (count - 1) / capacity);
        page = Math.clamp(page, 0, last);
        if (last == 0) return 0;
        int y = panelHeight() - BrushLayout.PAGER;
        button(g, EDGE, y, 37, 16, "<", false, page == 0 ? null : () -> page--);
        button(g, RIGHT - 37, y, 37, 16, ">", false, page == last ? null : () -> page++);
        center(g, (page + 1) + " / " + (last + 1), EDGE + WIDTH / 2, y + 4, QUIET);
        return page * capacity;
    }

    private void picker(GuiGraphicsExtractor g) {
        button(g, EDGE, 46, 47, 16, label("back"), false, this::back);
        button(g, EDGE + 49, 46, 65, 16, label("inventory"), inventory, () -> {
            inventory = !inventory;
            page = 0;
            choices();
        });
        boolean removable = editing < draft.mix.size() && draft.mix.size() > 1;
        button(g, EDGE + 116, 46, 50, 16, label(shape < 0 ? "remove" : "auto"), false,
                shape >= 0 ? () -> choose("") : !removable ? null : () -> {
                    draft.remove(editing);
                    open("paint");
                    update();
                });
        int capacity = BrushLayout.pickerRows(panelHeight()) * 7;
        int start = paginate(g, choices.size(), capacity);
        String header = choices.isEmpty() ? "empty" : shape >= 0 ? SHAPES[shape]
                : start < suggestions ? "suggestions" : "shades";
        center(g, label(header), EDGE + WIDTH / 2, 65, QUIET);
        String underPointer = null;
        for (int i = 0; i < capacity && start + i < choices.size(); i++) {
            String id = choices.get(start + i);
            int x = EDGE + (i % 7) * 24, y = 76 + i / 7 * 23;
            boolean inMix = shape < 0 ? draft.mix.contains(id) : draft.overrides[shape].equals(id);
            boolean disabled = shape < 0 && inMix && editing == draft.mix.size();
            if (swatch(g, id, x, y, 22, inMix, disabled ? null : () -> choose(id))) underPointer = id;
        }
        hover(awaiting == 0 ? underPointer : null);
    }

    private void costs(GuiGraphicsExtractor g, int contentEnd) {
        int capacity = BrushLayout.costRows(panelHeight(), contentEnd, supplies);
        if (supplies) heading(g, label("materials"));
        if (capacity == 0 || costs.isEmpty()) return;
        int start = supplies ? paginate(g, costs.size(), capacity) : 0;
        int rows = Math.min(costs.size() - start, capacity);
        int top = supplies ? 68 : panelHeight() - BrushLayout.FOOTER - 14 - rows * 18;
        if (!supplies) g.fill(EDGE, top - 5, RIGHT, top - 4, LINE);
        if (preview.creative()) text(g, label("creative"), EDGE, top, QUIET);
        else {
            text(g, label("material"), EDGE, top, QUIET);
            String spend = label("spend");
            text(g, spend, RIGHT - font.width(spend), top, QUIET);
        }
        for (int i = 0; i < rows; i++) {
            String id = costs.get(start + i);
            int y = top + 12 + i * 18;
            int amount = preview.costs().get(id);
            int missing = BrushDraft.missing(preview, id);
            String number = preview.creative() ? Integer.toString(amount)
                    : amount < 0 ? label("refund", -amount) : amount + "/" + preview.stock().getOrDefault(id, 0);
            int numberWidth = font.width(number);
            String full = name(id);
            g.item(item(id), EDGE, y);
            text(g, fit(full, WIDTH - 23 - numberWidth), EDGE + 20, y + 4, TEXT);
            text(g, number, RIGHT - numberWidth, y + 4, missing > 0 ? RED : TEXT);
            if (region(EDGE, y, WIDTH, 18, null))
                tip = full + (missing > 0 ? " · " + label("missing", missing) : "");
        }
    }

    private void footer(GuiGraphicsExtractor g) {
        int y = panelHeight() - BrushLayout.FOOTER;
        boolean pending = awaiting > 0;
        int missing = BrushDraft.missing(preview);
        boolean ready = !pending && preview.message().isBlank() && missing == 0 && !preview.blocks().isEmpty();
        String message = pending ? label("pending") : !preview.message().isBlank() ? preview.message() :
                missing != 0 ? label("missing", missing) : "";
        if (!supplies) {
            if (link(g, EDGE, y, 58, label("materials") + "  >", () -> {
                supplies = true;
                pickerPage = page;
                page = 0;
            })) tip = label("supplies_hint");
        }
        int space = supplies ? WIDTH : WIDTH - 62;
        String status = fit(message, space);
        text(g, status, RIGHT - font.width(status), y + 4, pending ? QUIET : RED);
        if (!message.isEmpty() && region(RIGHT - space, y, space, 17, null)) tip = message;
        center(g, BrushClient.compareHint().getString(), EDGE + WIDTH / 2, y + 19, QUIET);
        g.fill(EDGE, y + 30, RIGHT, y + 31, LINE);
        if (link(g, EDGE, y + 31, 42, label("reset"), pending ? null : () -> command("reset")))
            tip = label("reset_hint");
        String lock = preview.paletteLocked() ? "unlock" : "lock";
        if (button(g, EDGE + 44, y + 31, 68, 17, label(lock), preview.paletteLocked(),
                pending ? null : () -> command(lock))) tip = label(lock + "_hint");
        if (link(g, EDGE + 114, y + 31, 52, label("keep"), pending ? null : () -> command("keep")))
            tip = label("save_hint");
        if (button(g, EDGE, y + 49, 60, 20, label("cancel"), false, () -> command("cancel")))
            tip = label("clear_hint");
        boolean hover = region(EDGE + 63, y + 49, 103, 20, ready ? () -> command("apply") : null);
        g.fill(EDGE + 63, y + 49, RIGHT, y + 69, !ready ? 0xff303030 : hover ? 0xffffffff : 0xffededed);
        center(g, label("apply", preview.blocks().size()), EDGE + 114, y + 55, ready ? PANEL : QUIET);
        if (hover) tip = message.isEmpty() ? label("apply_hint") : message;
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
        text(g, fit(preview.label(), WIDTH - 20), EDGE, 8, TEXT);
        if (region(EDGE, 4, WIDTH - 20, 16, null)) tip = preview.label() + "\n" + label("scroll");
        if (link(g, RIGHT - 17, 4, 17, "×", this::minimize)) tip = label("close");
        g.fill(EDGE, 41, RIGHT, 43, LINE);
        for (int i = 0; i < TABS.size(); i++) {
            String key = TABS.get(i);
            int left = EDGE + 56 * i;
            boolean active = currentTab().equals(key);
            boolean hover = region(left, 23, 54, 20, () -> open(key));
            if (hover) g.fill(left, 23, left + 54, 41, FACE);
            center(g, label(key), left + 27, 28, active || hover ? TEXT : QUIET);
            if (active) g.fill(left, 41, left + 54, 43, TEXT);
        }
        if (supplies) costs(g, 0);
        else switch (tab) {
            case "paint" -> costs(g, paint(g));
            case "style" -> styles(g);
            case "depth" -> {
                depth(g);
                costs(g, 165);
            }
            case "select" -> {
                select(g);
                costs(g, 132);
            }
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

    // Until the server resolves a mode change, the draft still contains the old mode's swatches.
    private boolean switchingMode() {
        return awaiting > 0 && !preview.settings().wheelMode().equals(BrushSettings.wheelMode(draft.mode));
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
        if (switchingMode()) return true;
        hover(null);
        int delta = vertical > 0 ? 1 : -1;
        if (x / scale() < RIGHT + EDGE && (tab.equals("picker") || supplies)) page -= delta;
        else {
            draft.adjust(tab.equals("depth") || draft.mode.equals("depth") ? "depth" : "intensity",delta);
            update();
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
