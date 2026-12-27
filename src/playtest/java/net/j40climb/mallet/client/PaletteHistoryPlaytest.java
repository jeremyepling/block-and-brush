package net.j40climb.mallet.client;

import static net.j40climb.mallet.client.BrushPlaytest.require;
import static net.j40climb.mallet.client.MalletWheelInput.screen;
import static net.j40climb.mallet.client.PalettePlaytest.allSavedRowY;
import static net.j40climb.mallet.client.PalettePlaytest.checkAutomaticPins;
import static net.j40climb.mallet.client.PalettePlaytest.fullSavedOutline;
import static net.j40climb.mallet.client.PalettePlaytest.matches;
import static net.j40climb.mallet.client.PalettePlaytest.samePreview;
import static net.j40climb.mallet.client.PalettePlaytest.savedOutline;
import static net.j40climb.mallet.client.PalettePlaytest.savedRowTop;
import static net.j40climb.mallet.client.PalettePlaytest.savedRowY;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.j40climb.mallet.BrushMemory;
import net.j40climb.mallet.brush.BrushPreset;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder.Style;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Cross-pattern Load and Reset via the two independent Undo controls. */
final class PaletteHistoryPlaytest {
    private record Palette(List<String> strip, String base, Style style, int seed, int steps, int pins) {}
    private record Draft(BrushPreview preview, Palette palette) {}

    private final BrushPlaytest test;
    private Draft current, blend, runoff;

    PaletteHistoryPlaytest(BrushPlaytest test) { this.test = test; }

    void checkLoadAndReset(BrushSettings savedRunoff, BrushSettings savedBlend, int cells) {
        test.client("record the newly sampled Blend before any saved load", mc -> {
            var editor = (BrushScreen) screen(mc);
            var opened = editor.preview();
            if (opened.requestPalette() || !opened.equals(BrushClient.selection()) || WorkshopTarget.selectedCount() == 0)
                return false;
            current = blend = snapshot(editor);
            require(opened.creative() && opened.face() == Direction.NORTH && WorkshopTarget.selectedCount() == cells
                    && opened.source().equals("minecraft:quartz_block") && opened.settings().mode().equals("texture")
                    && opened.settings().pattern().equals("blend") && opened.settings().seed() == savedBlend.seed()
                    && blend.palette().style() == Style.SUBTLE
                    && blend.palette().strip().getFirst().equals(opened.source()) && blend.palette().pins() == 1
                    && editor.savedCount() == 2, "Expected fresh quartz Blend with its sampled pin and two saved rows, got "
                    + describe(blend) + ", source=" + opened.source() + ", cells=" + WorkshopTarget.selectedCount()
                    + ", saved=" + editor.savedCount());
            return true;
        });
        loadRunoff(savedRunoff);
        undoBoth("Load", false, () -> blend, () -> runoff);
        loadRunoff(savedRunoff);
        undoBoth("Load", true, () -> blend, () -> runoff);

        loadRunoff(savedRunoff);
        reset();
        undoBoth("Reset", false, () -> runoff, () -> blend);
        reset();
        undoBoth("Reset", true, () -> runoff, () -> blend);
    }

    private void loadRunoff(BrushSettings saved) {
        openSaved(test);
        loadSaved(test, "load the pre-existing four-block Runoff from the second All saved row", 1);
        revision("receive the exact saved Runoff settings and a distinct palette", next -> {
            require(next.preview().settings().equals(saved) && !next.palette().strip().equals(blend.palette().strip())
                    && next.palette().pins() == 0 && next.palette().style() == Style.DARK,
                    "Expected an exact zero-pin Dark Runoff " + saved + " distinct from quartz Blend, got " + describe(next));
            if (runoff == null) runoff = next;
            else sameDraft(runoff, next);
        });
    }

    private void reset() {
        test.click("reset Runoff to the sampled opening", 38, -13);
        revision("Reset restores the exact opening Blend", next -> sameDraft(blend, next));
    }

    private void undoBoth(String action, boolean patternFirst, Supplier<Draft> before,
            Supplier<Draft> after) {
        if (patternFirst) test.undoPattern("undo " + action + " placement first");
        else test.previous("undo " + action + " palette first");
        revision("the first " + action + " Undo restores only its own section", next -> {
            var placement = patternFirst ? before.get() : after.get();
            var palette = patternFirst ? after.get() : before.get();
            require(next.preview().settings().equals(placement.preview().settings().withColors(palette.palette().strip()))
                    && next.palette().equals(palette.palette()), "Undo changed the untouched " + action + " section: expected placement "
                    + placement.preview().settings() + ", palette " + palette.palette() + ", got " + describe(next));
        });
        if (patternFirst) test.previous("undo " + action + " palette after placement");
        else test.undoPattern("undo " + action + " placement after palette");
        revision("both " + action + " Undos restore the full original draft", next -> sameDraft(before.get(), next));
    }

    private void revision(String name, Consumer<Draft> check) {
        test.client(name, mc -> {
            var editor = (BrushScreen) screen(mc);
            var next = snapshot(editor);
            if (next.preview().id() == current.preview().id() || !next.preview().equals(BrushClient.selection())) return false;
            check.accept(next);
            current = next;
            return true;
        });
    }

    private static Draft snapshot(BrushScreen editor) {
        var strip = editor.preview().settings().paletteStrip();
        int pins = 0;
        for (int i = 0; i < strip.size(); i++) if (editor.pinned(i)) pins |= 1 << i;
        return new Draft(editor.preview(), new Palette(strip, editor.colorBase(), editor.paletteStyle(), editor.paletteSeed(),
                editor.paletteSize(), pins));
    }

    private static void sameDraft(Draft expected, Draft actual) {
        require(actual.preview().settings().equals(expected.preview().settings())
                && actual.preview().blocks().equals(expected.preview().blocks())
                && actual.preview().blocked().equals(expected.preview().blocked())
                && actual.palette().equals(expected.palette()), "Expected " + describe(expected) + ", got " + describe(actual));
    }

    private static String describe(Draft draft) {
        return draft.preview().settings() + ", palette=" + draft.palette() + ", planned=" + draft.preview().blocks().size()
                + ", blocked=" + draft.preview().blocked().size();
    }

    void savedDeleteHistory(PalettePlaytest fixture, ItemStack[] original) {
        var expected = new ArrayList<BrushPreset>();
        test.client("record exact identity for all three snapshots before deleting", mc -> {
            var editor = (BrushScreen) screen(mc);
            expected.addAll(BrushMemory.entries(original[0]));
            require(expected.size() == 3 && expected.get(0).settings().equals(expected.get(1).settings())
                    && !expected.get(0).controls().equals(expected.get(1).controls())
                    && editor.pinned(0) && !editor.pinned(1), "Need two settings-identical entries and the active unpinned variant");
            return true;
        });
        fixture.hoverSavedRow("reveal the Delete action on the settings-identical recent row", 1, 159);
        test.click("delete the settings-identical row with the other pin mask from Home", 159, savedRowY(1));
        fixture.revision("deleting the other mask leaves the active draft alone", next -> {
            samePreview(fixture.currentPreview(), next);
            expected.remove(1);
        });
        verifySavedEntries(fixture, expected, false, "deleting the other pin mask");
        openSaved(test);
        test.click("delete a second snapshot in All saved", 159, allSavedRowY(1));
        fixture.revision("the second delete also preserves the working snapshot", next -> {
            samePreview(fixture.currentPreview(), next);
            expected.remove(1);
        });
        verifySavedEntries(fixture, expected, true, "the second delete");
        test.click("undo the second deletion in All saved", 163, 33);
        fixture.revision("restore the second deleted snapshot first", next -> {
            samePreview(fixture.currentPreview(), next);
            expected.add(1, BrushMemory.entries(original[0]).get(2));
        });
        verifySavedEntries(fixture, expected, true, "the first Undo");
        test.back("return to Home with the earlier deletion still available to Undo");
        test.click("undo the earlier deletion from Home", 127, BrushPlaytest.SAVED_Y);
        fixture.revision("restore the mask-specific snapshot at its original index", next -> {
            samePreview(fixture.currentPreview(), next);
            expected.add(1, BrushMemory.entries(original[0]).get(1));
        });
        verifySavedEntries(fixture, expected, false, "the second Undo");
        test.client("a third Delete Undo is unavailable", mc -> {
            var editor = (BrushScreen) screen(mc);
            require(!editor.preview().canUndoDelete(), "The exhausted Delete history still reported an available Undo");
            return true;
        });
        openSaved(test);
        test.frame("palette-saved-pin-identity", image -> fullSavedOutline(image, 0, 5)
                && !BrushPlaytest.mint(image, 5, allSavedRowY(1)));
        loadSaved(test, "load the restored snapshot with the interior pin", 1);
        fixture.revision("the restored row matches the live treatment but changes its pin controls",
                next -> samePreview(fixture.currentPreview(), next));
        test.client("the loaded row has the exact alternate pin mask", mc -> {
            checkAutomaticPins((BrushScreen) screen(mc), 3);
            PlaytestInput.move(mc, 300, 150);
            return true;
        });
        test.frame("palette-saved-pin-identity-loaded", image -> BrushPlaytest.home(image)
                && savedOutline(image, savedRowTop(1), 171)
                && !BrushPlaytest.mint(image, 5, savedRowY(0)));
    }

    private void verifySavedEntries(PalettePlaytest fixture, List<BrushPreset> entries, boolean allSaved, String action) {
        test.server("verify saved order and exact presets after " + action, p -> {
            require(BrushMemory.entries(p.getMainHandItem()).equals(entries) && matches(p.level(), null),
                    "Saved history changed the wrong entry, controls, order, or canvas after " + action);
            return true;
        });
        test.client("receive unchanged draft and the saved entries after " + action, mc -> {
            if (!BrushMemory.entries(mc.player.getMainHandItem()).equals(entries)) return false;
            var editor = (BrushScreen) screen(mc);
            require(editor.showingAllSaved() == allSaved && editor.selectedSaved() == -1 && editor.savedCount() == entries.size(),
                    "Saved history changed the page or entered comparison after " + action);
            require(editor.preview().equals(fixture.currentPreview()), "Saved history changed the live preview after " + action);
            checkAutomaticPins(editor, 1);
            return true;
        });
    }

    static void openSaved(BrushPlaytest test) {
        test.client("open All saved from the sidebar", mc -> {
            var editor = (BrushScreen) screen(mc);
            return PlaytestInput.click(editor, 45 * editor.scale(), recentRowY(Math.min(editor.savedCount(), 4)) * editor.scale());
        });
        test.client("show the All saved page", mc -> screen(mc) instanceof BrushScreen editor && editor.showingAllSaved());
    }

    static void loadSaved(BrushPlaytest test, String action, int row) {
        test.click(action, 15, BrushLayout.ALL_SAVED_TOP + row * BrushLayout.TILE + BrushLayout.TILE / 2);
        test.client("loading the saved row returns directly to the working palette", mc ->
                screen(mc) instanceof BrushScreen editor && !editor.showingAllSaved());
    }

    private static int recentRowY(int row) {
        return BrushLayout.SAVED_TOP + row * BrushLayout.TILE + BrushLayout.TILE / 2;
    }
}
