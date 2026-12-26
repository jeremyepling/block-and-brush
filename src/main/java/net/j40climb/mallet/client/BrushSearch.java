package net.j40climb.mallet.client;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Localized names and registry IDs for the current set of eligible faces. */
final class BrushSearch {
    private record Entry(String id, String name, String terms) {}

    private final List<Entry> index;
    private List<String> results = List.of();
    private String query = "";
    final BrushLayout.GridScroll view = new BrushLayout.GridScroll();

    BrushSearch(List<String> faces, Function<String, String> name) {
        index = faces.stream().map(id -> {
            String title = normalize(name.apply(id));
            return new Entry(id, title, title + " " + normalize(id));
        }).sorted(Comparator.comparing(Entry::name).thenComparing(Entry::id)).toList();
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    void filter(String text) {
        String next = normalize(text);
        if (next.equals(query)) return;
        query = next;
        String[] words = next.split("\\s+");
        results = next.isBlank() ? List.of() : index.stream()
                .filter(entry -> Arrays.stream(words).allMatch(entry.terms::contains))
                .sorted(Comparator.comparingInt(e -> e.name.equals(next) ? 0 : e.name.startsWith(next) ? 1 : 2))
                .map(Entry::id).toList();
        view.reset(rows() * BrushLayout.TILE);
    }

    int rows() { return Math.ceilDiv(results.size(), BrushColors.SIDE); }
    int firstRow() { return view.offset() / BrushLayout.TILE; }
    int y(int slot) { return BrushLayout.colorY(slot) - view.offset() % BrushLayout.TILE; }

    String result(int slot) {
        int i = firstRow() * BrushColors.SIDE + slot;
        return i < results.size() ? results.get(i) : null;
    }
}
