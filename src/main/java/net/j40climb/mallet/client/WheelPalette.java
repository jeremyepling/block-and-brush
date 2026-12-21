package net.j40climb.mallet.client;

import net.j40climb.mallet.Tool;

/** Block & Brush owns the colors. The toolkit only describes where to draw the wedges. */
record WheelPalette(int metal) {
    static final int FACE = 0xee282828;
    static final int RIM = 0xff838383;
    static final int LABEL = 0xfffff8dd;
    static final int HONEY = 0xfff0cd83;
    static final int HIGHLIGHT = 0xfc422b1b;

    static WheelPalette forTier(Tool.Tier tier) {
        return new WheelPalette(switch (tier) {
            case BASIC -> 0xffffad79;
            case REINFORCED -> 0xffd9e7ea;
            case MASTERWORK -> 0xff56f7e8;
        });
    }
}
