package net.j40climb.toolkit.radial;

/** One opening hold, shared by all rings and pages of a menu. */
public final class RadialSelection {
    /** Only selectable controls participate. Use the same active hit test as the highlight. */
    public interface Target {
        boolean isMouseOver(double x, double y);
        void selectOnRelease();
    }

    private boolean consumed;

    /** Explicit choices can repeat while held, but release must not add another one. */
    public void choseExplicitly() {
        consumed = true;
    }

    public boolean consumed() {
        return consumed;
    }

    /** Resolve the current widgets at release, even between frames or after a page change. */
    public void release(Iterable<?> controls, double x, double y) {
        if (consumed) return;
        consumed = true;
        for (var control : controls) {
            if (control instanceof Target target && target.isMouseOver((int) x, (int) y)) {
                target.selectOnRelease();
                return;
            }
        }
    }
}
