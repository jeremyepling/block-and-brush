package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;

/** Keep one update in flight and fold intervening detents into the next complete draft. */
final class BrushControls {
    private final WheelSteps wheel = new WheelSteps();
    private String field = "";
    private BrushSettings desired, sent;

    static List<String> options(BrushSettings settings) {
        return switch (settings.mode()) {
            case "depth" -> List.of("depth");
            case "paint", "single" -> List.of("intensity");
            case "weather" -> List.of("intensity","size","reach");
            default -> settings.pattern().equals("random") ? List.of("intensity") : List.of("intensity","size");
        };
    }

    String field(BrushSettings settings) {
        var options = options(settings);
        return options.contains(field) ? field : options.getFirst();
    }

    void cycle(BrushSettings settings) {
        var options = options(settings);
        field = options.get((options.indexOf(field(settings))+1)%options.size());
        wheel.reset();
    }

    void scroll(BrushSettings current, double delta) {
        String key = field(current);
        int n = wheel.steps(key,delta);
        if (n == 0) return;
        var draft = new BrushDraft(desired == null ? current : desired);
        draft.adjust(key,n);
        desired = draft.settings();
        if (sent == null && desired.equals(current)) desired = null;
    }

    BrushSettings poll() {
        if (sent != null || desired == null) return null;
        return sent = desired;
    }

    void received(BrushSettings actual) {
        if (sent == null || !sent.equals(actual) || sent.equals(desired)) desired = null;
        sent = null;
    }

    boolean pending() { return desired != null; }

    void reset() {
        wheel.reset();
        desired = sent = null;
        field = "";
    }
}
