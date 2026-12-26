package net.j40climb.mallet.client;

import java.util.List;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.j40climb.mallet.brush.Pigments;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushPaletteTest {
    private static final String LIGHT = "minecraft:calcite", DARK = "minecraft:tuff";

    @Test void switchingBetweenLockedRowsRestoresTheirBaseAndKeepsOnlyMatchingPins() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(DARK, LIGHT), 123));
        var palette = new BrushPalette(draft);
        var shortRow = new BrushPalette.Suggestion(1, List.of(LIGHT, DARK), DARK, null);
        var longRow = new BrushPalette.Suggestion(2, List.of(LIGHT, "minecraft:stone", DARK), LIGHT, DARK);
        palette.rows.toggle(0, shortRow);
        palette.rows.toggle(1, longRow);
        palette.choices = palette.rows.arrange(shortRow, 0, List.of());
        palette.select(draft, 1);
        assertEquals(3, palette.steps);
        for (int i = 0; i < 3; i++) palette.toggle(i);
        palette.choices = palette.rows.arrange(longRow, 1, List.of());
        palette.select(draft, 0);
        palette.sync(draft);
        assertEquals(java.util.Map.of(0, LIGHT), palette.locked);
        assertEquals(DARK, palette.start);
        assertNull(palette.end);
        palette.replace(draft, 1, "minecraft:diorite");
        assertEquals(List.of(LIGHT, "minecraft:diorite"), draft.mix);
        assertTrue(palette.rows.reserved(shortRow.colors()));
    }

    @Test void reopeningALockedGradientKeepsItsDarkGeneratorBase() {
        var draft = new BrushDraft(BrushSettings.defaults("gradient", List.of(DARK), 8)
                .withColors(List.of(LIGHT, DARK)));
        var lock = new BrushPalette.Suggestion(17, List.of(LIGHT, DARK), DARK, null);
        var rows = new BrushRows();
        rows.toggle(3, lock);
        var reopened = new BrushPalette(draft);
        reopened.attachRows(rows, draft, true);
        var faces = new Pigments.Faces() {};
        reopened.rows(BrushPattern.GRADIENT, Set.of(), true, faces, false);
        assertEquals(3, reopened.selected);
        assertEquals(DARK, reopened.anchor(true));
        assertEquals(lock, reopened.choices.rows().get(3));
        reopened.select(draft, 0);
        reopened.select(draft, 3);
        assertEquals(DARK, reopened.anchor(true));
        assertEquals(17, reopened.seed);
        reopened.resize(1);
        reopened.generate(draft, Set.of(), true, faces);
        assertTrue(reopened.colors.contains(DARK));
        assertTrue(rows.reserved(lock.colors()));
    }

    @Test void fullLocksOnlyAllowHistoryThatFitsAnExistingRow() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT), 91));
        var palette = new BrushPalette(draft);
        var history = new BrushHistory();
        history.begin(draft, palette);
        palette.replace(draft, 0, DARK);
        history.remember(draft, palette);
        for (int i = 0; i < BrushChoices.COUNT; i++)
            palette.rows.toggle(i, new BrushPalette.Suggestion(i, List.of(i == 0 ? DARK : "block" + i)));
        assertFalse(history.canRestore(palette.rows, true));
        assertTrue(history.canRestore(palette.rows, false));
        palette.rows.toggle(0, palette.current());
        assertTrue(history.canRestore(palette.rows, true));
    }

    @Test
    void choicesAreDistinctAndPickingOneKeepsThePlacementAndHistory() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of("minecraft:stone"), 671));
        var palette = new BrushPalette(draft);
        var faces = new Pigments.Faces() {};
        var history = new BrushHistory();
        for (var scheme : PaletteBuilder.Scheme.values()) {
            palette.scheme = scheme;
            palette.choices = null;
            var before = draft.settings();
            palette.rows(BrushPattern.BLEND, Set.of(), true, faces, false);
            var rows = palette.choices.rows();
            assertEquals(7, rows.stream().map(BrushPalette.Suggestion::colors).distinct().count());
            assertEquals(before.mix(), rows.get(palette.selected).colors());
            history.remember(draft, palette);
            int index = (palette.selected + 3) % rows.size();
            palette.select(draft, index);
            assertEquals(before.withColors(rows.get(index).colors()), draft.settings());
            assertEquals(rows, palette.choices.rows());
            var chosen = draft.settings();
            palette.rows(BrushPattern.BLEND, Set.of(), true, faces, true);
            assertEquals(chosen, draft.settings());
            assertEquals(index, palette.selected);
            for (int i = 0; i < 7; i++) {
                var after = palette.choices.rows().get(i).colors();
                if (i == index) assertEquals(chosen.mix(), after);
                else assertFalse(rows.stream().anyMatch(old -> old.colors().equals(after)));
            }
            assertEquals(rows, history.previous().palette().choices.rows());
        }
    }

    @Test void everyIconKeepsTheExactSelectedRowAndOffersSixOtherChoices() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK, "minecraft:stone"), 42));
        var palette = new BrushPalette(draft);
        var faces = new Pigments.Faces() {};
        palette.selected = 5;
        var original = palette.colors;
        for (var goal : BrushPattern.STRIP) {
            palette.pattern(draft, goal);
            palette.rows(goal, Set.of(), true, faces, false);
            assertEquals(7, palette.choices.rows().size(), goal.name());
            assertEquals(5, palette.selected);
            assertEquals(original, palette.choices.rows().get(5).colors());
            assertEquals(original, draft.settings().paletteStrip());
            assertEquals(goal, BrushPattern.of(draft));
            assertEquals(42, draft.seed);
            if (!goal.mode.equals("weather")) continue;
            int greens = 0;
            for (var row : palette.choices.rows()) {
                if (row.colors().equals(original)) continue;
                var colors = row.colors();
                var end = faces.tone(colors.getLast());
                double hue = Math.toDegrees(Math.atan2(end.b(), end.a()));
                if (hue >= 105 && hue <= 165 && Math.hypot(end.a(), end.b()) >= .035) greens++;
                for (int i = 1; i < colors.size(); i++)
                    assertTrue(Pigments.lightness(colors.get(i-1)) >= Pigments.lightness(colors.get(i)));
                assertTrue(Pigments.lightness(colors.getFirst()) > Pigments.lightness(colors.getLast()));
            }
            if (goal == BrushPattern.GROUND) assertTrue(greens > 0 && greens < 6, "mossy rows: " + greens);
        }
    }

    @Test void pinkBlendKeepsTheOpeningAndShuffledRowsInTheSameColorFamily() {
        String pink = "minecraft:pink_wool";
        var faces = new Pigments.Faces() {};
        var base = faces.tone(pink);
        java.util.function.Predicate<String> pinkShade = id -> {
            var tone = faces.tone(id);
            double chroma = Math.hypot(tone.a(), tone.b());
            return Math.abs(tone.l() - base.l()) <= .125 && chroma >= .025
                    && tone.a() * base.a() + tone.b() * base.b()
                    >= chroma * Math.hypot(base.a(), base.b()) * Math.cos(Math.toRadians(28));
        };
        var settings = BrushSettings.defaults("texture", List.of(pink), 42);
        var draft = new BrushDraft(settings.automaticPalette(true));
        assertEquals(5, Set.copyOf(draft.mix).size());
        assertTrue(draft.mix.stream().allMatch(pinkShade), draft.mix.toString());
        assertEquals(draft.mix, settings.resample(true).mix());
        var palette = new BrushPalette(draft);
        for (boolean shuffle : List.of(false, true)) {
            palette.rows(BrushPattern.BLEND, Set.of(), true, faces, shuffle);
            var rows = palette.choices.rows();
            assertEquals(7, rows.stream().map(BrushPalette.Suggestion::colors).distinct().count());
            assertEquals(draft.mix, rows.get(palette.selected).colors());
            for (var row : rows) {
                assertEquals(pink, row.colors().getFirst());
                assertTrue(row.colors().size() >= 2 && row.colors().stream().allMatch(pinkShade), row.toString());
                assertEquals(row.colors().size(), Set.copyOf(row.colors()).size());
            }
            if (!shuffle) {
                assertEquals(7, rows.stream().map(row -> Set.copyOf(row.colors())).distinct().count());
                palette.select(draft, 4);
            }
        }
    }

    @Test void shuffleCannotRecycleAnUnsupportedOrMissingManualChoice() {
        String gravel = "minecraft:gravel", stone = "minecraft:stone";
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(gravel), 42));
        var palette = new BrushPalette(draft);
        var faces = new Pigments.Faces() {
            @Override public boolean supported(String id) { return !id.equals(gravel); }
        };
        palette.inventory = true;
        palette.rows(BrushPattern.SOLID, Set.of(gravel, stone, LIGHT), false, faces, false);
        int index = palette.choices.rows().stream().map(BrushPalette.Suggestion::colors).toList().indexOf(List.of(stone));
        palette.select(draft, index);
        palette.rows(BrushPattern.SOLID, Set.of(gravel, stone), false, faces, true);
        assertEquals(index, palette.selected);
        assertEquals(List.of(stone), palette.choices.rows().stream()
                .flatMap(row -> row.colors().stream()).toList());
    }

    @Test void sparseBlendKeepsTheManualSelectionAndPinButNeverFillsFromUnmatchedStock() {
        String pink = "minecraft:pink_wool", concrete = "minecraft:pink_concrete";
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(pink, DARK, LIGHT), 42));
        var palette = new BrushPalette(draft);
        palette.inventory = true;
        palette.toggle(1);
        var faces = new Pigments.Faces() {};
        palette.rows(BrushPattern.BLEND, Set.of(concrete, LIGHT, "minecraft:purple_wool"), false, faces, false);
        assertEquals(List.of(draft.mix, List.of(pink, DARK, concrete)), palette.choices.rows().stream()
                .map(BrushPalette.Suggestion::colors).toList());
        palette.rows(BrushPattern.BLEND, Set.of(LIGHT, "minecraft:purple_wool"), false, faces, true);
        assertEquals(1, palette.choices.rows().size());
        assertEquals(draft.mix, palette.choices.rows().getFirst().colors());
    }

    @Test void sparseBlendBandOffersSevenRealPalettesEvenOnMagenta() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of("minecraft:magenta_concrete"), 42)
                .automaticPalette(true));
        var palette = new BrushPalette(draft);
        var faces = new Pigments.Faces() {};
        assertEquals(5, Set.copyOf(draft.mix).size());
        for (var pattern : List.of(BrushPattern.BLEND, BrushPattern.PATCHES, BrushPattern.RANDOM)) {
            palette.pattern(draft, pattern);
            palette.rows(pattern, Set.of(), true, faces, false);
            var before = palette.choices.rows();
            assertEquals(7, before.stream().map(row -> Set.copyOf(row.colors())).distinct().count());
            palette.select(draft, 4);
            palette.rows(pattern, Set.of(), true, faces, true);
            for (int i = 0; i < 7; i++) {
                var colors = palette.choices.rows().get(i).colors();
                assertEquals("minecraft:magenta_concrete", colors.getFirst());
                assertTrue(colors.size() >= 2 && colors.size() <= 5);
                assertEquals(colors.size(), Set.copyOf(colors).size());
                if (i == 4) assertEquals(before.get(i).colors(), colors);
                assertEquals(i == 4, before.stream().anyMatch(r -> r.colors().equals(colors)));
            }
        }
    }

    @Test void smallTwoColorSelectionsAlsoOfferSevenPalettes() {
        for (var goal : BrushPattern.STRIP) {
            var draft = new BrushDraft(BrushSettings.defaults("texture", List.of("minecraft:stone", DARK), 8));
            var palette = new BrushPalette(draft);
            palette.pattern(draft, goal);
            var faces = new Pigments.Faces() {};
            palette.rows(goal, Set.of(), true, faces, false);
            var rows = palette.choices.rows();
            assertEquals(7, rows.size(), goal.name());
            palette.rows(goal, Set.of(), true, faces, true);
            for (var row : palette.choices.rows().subList(1, 7))
                assertTrue(rows.stream().noneMatch(old -> old.colors().equals(row.colors())), goal.name());
        }
    }

    @Test void sparseInventoryCannotInventGreenMaterials() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(LIGHT), 9));
        var palette = new BrushPalette(draft);
        palette.inventory = true;
        var faces = new Pigments.Faces() {};
        palette.rows(BrushPattern.of(draft), Set.of(), false, faces, false);
        assertEquals(1, palette.choices.rows().size());
        palette.pattern(draft, BrushPattern.GROUND);
        var stock = Set.of(LIGHT, DARK);
        palette.rows(BrushPattern.GROUND, stock, false, faces, false);
        for (var option : palette.choices.rows()) assertTrue(stock.containsAll(option.colors()));
    }

    private static List<BrushPalette.Suggestion> suggestions(BrushPalette palette, boolean creative, Pigments.Faces faces) {
        var rows = BrushChoices.build(palette, BrushPattern.GRADIENT, Set.of(), creative, faces, null).rows();
        return rows.subList(1, rows.size());
    }

    @Test
    void automaticGradientFromDarkColorRunsLightToDarkButPinnedStopsStayPut() {
        var palette = new BrushPalette("minecraft:black_concrete");
        var faces = new Pigments.Faces() {};
        for (var option : suggestions(palette, true, faces)) {
            var colors = option.colors();
            assertTrue(colors.contains(palette.start));
            for (int i = 1; i < colors.size(); i++)
                assertTrue(Pigments.lightness(colors.get(i - 1)) >= Pigments.lightness(colors.get(i)));
        }
        palette.locked.put(2, LIGHT);
        for (var option : suggestions(palette, true, faces)) assertEquals(LIGHT, option.colors().get(2));
        palette.inventory = true;
        assertTrue(suggestions(palette, false, faces).isEmpty());
    }

    @Test
    void generateChangesColorsWithoutChangingThePattern() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(DARK), 123));
        var palette = new BrushPalette(LIGHT);
        assertNull(palette.end);
        palette.anchor(false, DARK);
        assertEquals(List.of(DARK), draft.mix);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        var settings = draft.settings();
        assertEquals(5, settings.mix().size());
        assertEquals(123, settings.seed());
        assertEquals("paint", settings.mode());
        assertEquals("patches", settings.pattern());
        assertTrue(settings.tuning().ordered());
        assertEquals(LIGHT, settings.mix().getFirst());
        assertEquals(DARK, settings.mix().getLast());
        assertEquals(LIGHT, Pigments.orderedGradient(settings).getLast());
    }

    @Test
    void pinnedBlendColorOverridesAnOlderGradientEndUntilUnpinned() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT), 101));
        var palette = new BrushPalette(LIGHT);
        var faces = new Pigments.Faces() {};
        palette.anchor(false, DARK);
        palette.scheme = PaletteBuilder.Scheme.BLEND;
        palette.generate(draft, Set.of(), true, faces);
        var pin = palette.colors.getLast();
        assertNotEquals(DARK, pin);
        palette.toggle(palette.steps - 1);
        palette.scheme = PaletteBuilder.Scheme.GRADIENT;
        palette.generate(draft, Set.of(), true, faces);
        assertEquals(pin, palette.anchor(false));
        assertEquals(pin, draft.mix.getLast());
        var options = suggestions(palette, true, faces);
        assertFalse(options.isEmpty());
        for (var option : options) assertEquals(pin, option.colors().getLast());
        palette.toggle(palette.steps - 1);
        palette.generate(draft, Set.of(), true, faces);
        assertEquals(DARK, draft.mix.getLast());
    }

    @Test
    void changingAnAnchorReplacesItsPinButShrinkingCannotDiscardPins() {
        var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(DARK), 321));
        var palette = new BrushPalette(DARK);
        palette.resize(2);
        palette.anchor(false, LIGHT);
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertTrue(draft.reversed);
        var before = draft.settings();
        for (int index : List.of(0, 2, 5, 6)) palette.toggle(index);
        palette.anchor(true, "minecraft:stone");
        assertFalse(palette.canResize(-1));
        palette.resize(-1);
        assertEquals(7, palette.steps);
        assertEquals(Set.of(2, 5, 6), palette.locked.keySet());
        palette.toggle(6);
        assertFalse(palette.canResize(-1));
        palette.toggle(5);
        assertTrue(palette.canResize(-1));
        palette.resize(-1);
        assertEquals(Set.of(2), palette.locked.keySet());
        assertEquals(before, draft.settings());
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(6, draft.mix.size());
        assertEquals(before.mix().get(2), draft.mix.get(2));
        palette.toggle(2);
        assertTrue(palette.locked.isEmpty());
        palette.resize(-20);
        assertEquals(2, palette.steps);
        palette.resize(20);
        assertEquals(9, palette.steps);
    }

    @Test
    void adoptedAutomaticMixDoesNotRerollOnNavigationOrResizeOnShuffle() {
        var automatic = PaletteBuilder.automatic(LIGHT, 5, true);
        var draft = new BrushDraft(BrushSettings.defaults("texture", automatic, 31));
        draft.ordered = true;
        draft.reversed = true;
        var palette = new BrushPalette(draft, DARK);
        assertEquals(LIGHT, palette.start);
        assertEquals(5, palette.steps);
        draft.pattern = "horizontal";
        draft.reversed = false;
        palette.sync(draft);
        assertEquals(automatic, palette.colors);
        assertEquals(0, palette.seed);
        var before = draft.settings();
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(5, draft.mix.size());
        assertNotEquals(automatic, draft.mix);
        assertEquals(before.withMix(draft.mix), draft.settings());
    }

    @Test
    void manualPicksPinTheExactVariantAndMoveWithTheirSwatches() {
        String axis = "minecraft:basalt[axis=z]";
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK, "minecraft:stone"), 40));
        var palette = new BrushPalette(draft);
        palette.replace(draft, 1, axis);
        assertEquals(axis, palette.locked.get(1));
        palette.move(draft, 1, 2);
        assertEquals(List.of(LIGHT, "minecraft:stone", axis), draft.mix);
        assertEquals(axis, palette.locked.get(2));
        palette.remove(draft, 1);
        assertEquals(List.of(LIGHT, axis), draft.mix);
        assertEquals(axis, palette.locked.get(1));
        palette.resize(3);
        palette.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        assertEquals(axis, draft.mix.get(1));
        assertTrue(draft.ordered);
        assertEquals(40, draft.seed);
        palette.toggle(1);
        assertTrue(palette.locked.isEmpty());
    }

    @Test
    void repeatedColorsKeepSeparatePinsWhenOtherSlotsMove() {
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK, DARK, DARK), 5));
        var palette = new BrushPalette(draft);
        palette.toggle(1);
        palette.toggle(3);
        palette.move(draft, 0, 3);
        assertEquals(Set.of(0, 2), palette.locked.keySet());
        palette.replace(draft, 1, LIGHT);
        assertEquals(Set.of(0, 1, 2), palette.locked.keySet());
        palette.remove(draft, 0);
        assertEquals(Set.of(0, 1), palette.locked.keySet());
        assertEquals(LIGHT, palette.locked.get(0));
        assertEquals(DARK, palette.locked.get(1));
    }

    @Test
    void resetSurvivesHistoryEvictionAndCanItselfBeUndone() {
        var history = new BrushHistory();
        var original = BrushSettings.defaults("texture", List.of(LIGHT, DARK), 10);
        var draft = new BrushDraft(original);
        var palette = new BrushPalette(draft);
        palette.toggle(0);
        history.begin(draft, palette);
        for (int i = 0; i < 70; i++) {
            history.remember(draft, palette);
            draft.seed++;
            palette.seed++;
        }
        var opened = history.reset(draft, palette);
        assertFalse(history.canReset());
        assertEquals(original, opened.settings());
        assertEquals(0, opened.palette().seed);
        opened.palette().toggle(0);
        var previous = history.previous();
        assertEquals(draft.settings(), previous.settings());
        assertEquals(70, previous.palette().seed);
        assertEquals(LIGHT, history.reset(draft, palette).palette().locked.get(0));
        history.begin(draft, palette);
        assertFalse(history.hasPrevious());
    }

    @Test
    void previousRestoresEachPreviewIncludingLocalGeneratorStateAndPins() {
        var history = new BrushHistory();
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, DARK), 10));
        var initial = draft.settings();
        var palette = new BrushPalette(draft);
        history.remember(draft, palette);
        palette.anchor(false, DARK);
        palette.resize(5);
        palette.scheme = PaletteBuilder.Scheme.GRADIENT;
        palette.range = 2;
        palette.shift = 2;
        palette.seed = 7;
        palette.inventory = true;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        palette.toggle(2);
        draft.seed++;
        var generated = draft.settings();
        history.remember(draft, palette);
        palette.toggle(2);
        palette.seed++;
        draft.seed++;
        palette.generate(draft, Set.of(), true, new Pigments.Faces() {});
        var previous = history.previous();
        assertEquals(generated, previous.settings());
        var restored = previous.palette();
        assertEquals(generated.mix(), restored.colors);
        assertEquals(restored.colors.get(2), restored.locked.get(2));
        assertEquals(7, restored.seed);
        assertEquals(7, restored.steps);
        assertEquals(DARK, restored.end);
        assertEquals(PaletteBuilder.Scheme.GRADIENT, restored.scheme);
        assertEquals(2, restored.range);
        assertEquals(2, restored.shift);
        assertTrue(restored.inventory);
        assertTrue(history.hasPrevious());
        assertEquals(initial, history.previous().settings());
        assertFalse(history.hasPrevious());
        history.remember(draft, palette);
        history.begin(draft, palette);
        assertFalse(history.hasPrevious());
    }

    @Test void losingSupportInvalidatesOnlyTheCachedAlternativesInHistory() {
        var history = new BrushHistory();
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of("minecraft:pink_wool"), 10));
        var palette = new BrushPalette(draft);
        palette.rows(BrushPattern.BLEND, Set.of(), true, new Pigments.Faces() {}, false);
        assertNotNull(palette.choices);
        history.begin(draft, palette);
        history.remember(draft, palette);
        history.invalidateSuggestions();
        var previous = history.previous().palette();
        assertNull(previous.choices);
        assertEquals(palette.colors, previous.colors);
        assertNull(history.reset(draft, palette).palette().choices);
    }

    @Test void onlyTheChosenAnchorCanMatchAnAccentAndItSurvivesHistoryAndReopening() {
        String ore = "minecraft:nether_gold_ore", other = "minecraft:deepslate_gold_ore";
        var red = Pigments.Tone.of(0x6d2d29);
        var gold = Pigments.Tone.of(0xfbdb66);
        var brown = Pigments.Tone.of(0x7f4e30);
        var faces = new Pigments.Faces() {
            @Override public List<Pigments.Tone> components(String id) {
                return id.equals(ore) || id.equals(other) ? List.of(red, gold) : List.of();
            }
            @Override public Pigments.Tone tone(String id) { return brown; }
        };
        var matching = BrushColor.ACCENT.forPalette(faces, ore);
        assertEquals(gold, matching.tone(ore));
        assertEquals(red, matching.tone(other));
        assertEquals(brown, matching.tone(LIGHT));
        assertEquals(brown, BrushColor.AVERAGE.forPalette(faces, ore).tone(ore));
        var draft = new BrushDraft(BrushSettings.defaults("texture", List.of(ore, LIGHT), 7));
        var palette = new BrushPalette(draft);
        palette.startWith(ore, BrushColor.ACCENT);
        var history = new BrushHistory();
        history.remember(draft, palette);
        palette.rows.rememberSize(palette);
        palette.anchor(true, LIGHT);
        assertEquals(BrushColor.MAIN, palette.pick().forFace(ore));
        assertEquals(BrushColor.ACCENT, history.previous().palette().pick().forFace(ore));
        var reopened = new BrushPalette(draft);
        reopened.attachRows(palette.rows, draft, true);
        assertEquals(BrushColor.ACCENT, reopened.pick().forFace(ore));
        assertEquals(ore, reopened.anchor(true));
        reopened.editEndpoints(other, ore);
        assertEquals(gold, reopened.pick().matching(faces).tone(ore));
        assertEquals(red, reopened.pick().matching(faces).tone(other));
        reopened.anchor(false, LIGHT);
        assertEquals(red, reopened.pick().matching(faces).tone(ore));
        palette.startWith(ore, BrushColor.ACCENT);
        palette.locked.put(0, other);
        assertEquals(BrushColor.Pick.AUTO, palette.current().pick());
        assertEquals(red, palette.pick().matching(faces).tone(other));
        var fresh = new BrushPalette(draft);
        fresh.attachRows(new BrushRows(), draft, true);
        assertEquals(BrushColor.MAIN, fresh.pick().forFace(ore));
        fresh.startWith(ore, BrushColor.ACCENT);
        fresh.replace(draft, 1, ore);
        assertEquals(ore, fresh.anchor(false));
        assertEquals(gold, fresh.pick().matching(faces).tone(ore));
        fresh.rows.rememberSize(fresh);
        var restored = new BrushPalette(draft);
        restored.attachRows(fresh.rows, draft, true);
        assertEquals(ore, restored.anchor(false));
        assertEquals(ore, restored.locked.get(1));
        assertEquals(fresh.scheme, restored.scheme);
        assertEquals(gold, restored.pick().matching(faces).tone(ore));
        var shortRow = restored.current();
        restored.rows.toggle(2, shortRow);
        restored.resize(2);
        assertEquals(4, restored.steps);
        restored.choices = restored.rows.arrange(shortRow, 2, List.of());
        restored.select(draft, 2);
        assertEquals(2, restored.steps);
        assertEquals(ore, restored.anchor(false));
        assertEquals(gold, restored.pick().matching(faces).tone(ore));
    }

    @Test void transparentPreferenceIsOffByDefaultAndSurvivesRestart(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        var preferences = new BrushPreferences(dir);
        assertFalse(preferences.transparent());
        preferences.toggleTransparent();
        var reopened = new BrushPreferences(dir);
        assertTrue(reopened.transparent());
        reopened.toggleTransparent();
        assertFalse(new BrushPreferences(dir).transparent());
    }

    @Test void lockedRestrictedRowsStayExplicitAndCannotBecomeAlternatives() {
        for (String id : List.of("minecraft:reinforced_deepslate", "minecraft:glass")) {
            var faces = new Pigments.Faces() {
                @Override public boolean included(String face) { return !face.equals("minecraft:glass"); }
                @Override public Pigments.Tone tone(String face) { return Pigments.Tone.of(Pigments.rgb(face)); }
            };
            var draft = new BrushDraft(BrushSettings.defaults("paint", List.of(id), 1));
            var palette = new BrushPalette(draft);
            palette.rows.toggle(0, palette.current());
            palette.rows(BrushPattern.SOLID, Set.of(), false, faces, false);
            assertEquals(List.of(id), palette.choices.rows().getFirst().colors());
            palette.select(draft, 1);
            palette.invalidateIfFiltered(0, false, faces);
            assertNotNull(palette.choices);
            palette.rows.toggle(0, palette.choices.rows().getFirst());
            palette.invalidateIfFiltered(0, false, faces);
            assertNull(palette.choices);
            palette.rows(BrushPattern.SOLID, Set.of(), false, faces, false);
            assertTrue(palette.choices.rows().stream().noneMatch(row -> row.colors().contains(id)));
        }
    }

    @Test void transparentOnlyStockKeepsThePreviewAndSolidCanOfferItsOnlyReplacement() {
        var glass = "minecraft:pink_stained_glass";
        var faces = new Pigments.Faces() {
            boolean transparent;
            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
                return List.of(LIGHT, glass);
            }
            @Override public boolean included(String id) { return transparent || !id.equals(glass); }
            @Override public Pigments.Tone tone(String id) { return Pigments.Tone.of(Pigments.rgb(id)); }
        };
        var palette = new BrushPalette(new BrushDraft(BrushSettings.defaults("texture", List.of(LIGHT, glass), 1)));
        palette.inventory = true;
        faces.transparent = true;
        assertTrue(palette.copy().prepareMatches(Set.of(glass), false, faces));
        faces.transparent = false;
        assertFalse(palette.copy().prepareMatches(Set.of(glass), false, faces));
        var solid = new BrushPalette(new BrushDraft(BrushSettings.defaults("paint", List.of(glass), 1)));
        solid.inventory = true;
        solid.rows.toggle(0, solid.current());
        solid.rows(BrushPattern.SOLID, Set.of(LIGHT), false, faces, false);
        assertEquals(List.of(glass), solid.choices.rows().get(0).colors());
        assertEquals(List.of(LIGHT), solid.choices.rows().get(1).colors());
    }
}
