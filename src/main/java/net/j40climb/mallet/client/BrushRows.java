package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.client.BrushPalette.Suggestion;

/** Whole palette rows belong to the live selection, independent of editor history and item data. */
final class BrushRows {
    private final Map<Integer, Suggestion> locks = new HashMap<>();
    private static final Suggestion EMPTY = new Suggestion(0, List.of());
    private int requestedSize;
    private Suggestion lastChoice;

    void rememberSize(BrushPalette palette) {
        requestedSize = palette.steps;
        lastChoice = palette.current();
    }

    int openingSize(List<String> colors) {
        return lastChoice(colors) != null ? requestedSize : Math.max(BrushSettings.DEFAULT_MIX_SIZE, colors.size());
    }

    Suggestion lastChoice(List<String> colors) {
        return lastChoice != null && lastChoice.colors().equals(colors) ? lastChoice : null;
    }

    boolean locked(int row) { return locks.containsKey(row); }
    boolean full() { return locks.size() == BrushChoices.COUNT; }
    boolean empty() { return locks.isEmpty(); }

    void toggle(int row, Suggestion suggestion) {
        if (locks.remove(row) == null && !suggestion.colors().isEmpty()) locks.put(row, suggestion);
    }

    void excludeLocked(Set<List<String>> seen) {
        locks.values().forEach(row -> seen.add(row.colors()));
    }

    Suggestion matching(List<String> colors) {
        for (var row : locks.values()) if (row.colors().equals(colors)) return row;
        return null;
    }

    boolean reserved(List<String> colors) { return matching(colors) != null; }

    int active(int preferred, List<String> colors) {
        for (var entry : locks.entrySet())
            if (entry.getValue().colors().equals(colors)) return entry.getKey();
        if (preferred >= 0 && preferred < BrushChoices.COUNT && !locked(preferred)) return preferred;
        for (int i = 0; i < BrushChoices.COUNT; i++) if (!locked(i)) return i;
        return -1;
    }

    BrushChoices arrange(Suggestion current, int preferred, List<Suggestion> candidates) {
        int active = active(preferred, current.colors());
        var rows = new ArrayList<>(Collections.nCopies(BrushChoices.COUNT, EMPTY));
        locks.forEach(rows::set);
        if (active >= 0 && !locked(active)) rows.set(active, current);
        int slot = 0;
        for (var row : candidates) {
            if (row.colors().isEmpty() || reserved(row.colors()) || row.colors().equals(current.colors())) continue;
            while (slot < rows.size() && rows.get(slot) != EMPTY) slot++;
            if (slot == rows.size()) break;
            rows.set(slot++, row);
        }
        // An inventory filter may leave gaps. Never compact past a reserved position.
        while (rows.getLast() == EMPTY) rows.removeLast();
        return new BrushChoices(List.copyOf(rows));
    }
}
