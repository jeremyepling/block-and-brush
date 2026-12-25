package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.brush.PaletteBuilder;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The seven goals on the brush strip. Direction and scatter are details of a goal. */
enum BrushPattern {
    BLEND("texture", "blend", new int[]{0x704734,0x9b6547,0xbd8158,0xd69e70,0xeab884,0xffda9b},
            "4455544433332322",
            "4554444433322212",
            "5444453333322221",
            "4443334333222121",
            "4433343322222111",
            "3333323232211112",
            "3322322222111212",
            "3222212112112223",
            "2322111112122233",
            "2221110122223334",
            "2211011112333433",
            "1111121223334344",
            "0111222333434454",
            "1112223334444554",
            "2122233444455445",
            "1223334445455544"),
    PATCHES("texture", "patches", new int[]{0x59352c,0x804336,0xb8623e,0xd9824d,0xe8b47e,0xffda99},
            "4455444444445544",
            "4444444454444444",
            "4333344444444111",
            "4323333444444110",
            "3333223444444101",
            "3333333445544444",
            "4433334454444444",
            "5444444444444334",
            "4444444444333333",
            "4444111444332233",
            "4411101114332222",
            "4411111014433323",
            "4410111114433334",
            "4444111144444444",
            "4544444444544444",
            "4444455444444554"),
    GRADIENT("gradient", "vertical", new int[]{0x373355,0x604878,0x98557c,0xd97874,0xf8a46e,0xffdc92,0xfff1bd},
            "6666666666666666",
            "6656665566665656",
            "5555555555555555",
            "5455554555555455",
            "4444444444444444",
            "4443444434443444",
            "3334433334333334",
            "3333333333333333",
            "3233332333332323",
            "2223222222322222",
            "2222222222222222",
            "1222122122221222",
            "1111111111111111",
            "1101110111011101",
            "0001000010000000",
            "0000000000000000"),
    SHADOW("weather", "shadow", new int[]{0x1b1a30,0x363656,0x565479,0x8985a2,0xc7bba7,0xf8ddaa},
            "5555555555555555",
            "4445444444454444",
            "3333333333333333",
            "0000000000000000",
            "1110001111000011",
            "1111111111111123",
            "1121111111122334",
            "2221122221233445",
            "2222222223344454",
            "2232222334444444",
            "3333233444544444",
            "3333344444444544",
            "3334444445444444",
            "3444544444444445",
            "4444444444445444",
            "4444444454444444"),
    GROUND("weather", "ground", new int[]{0x3b3534,0x665549,0x908071,0xbaa996,0x39532d,0x66843a,0x9bb94d,0xd5dc76},
            "3332333333233333",
            "3333332333333233",
            "2333333332333332",
            "3332333333333333",
            "3322332333222333",
            "2232333232332322",
            "2222222232222222",
            "2212222222221222",
            "2122121221222162",
            "1621111121612151",
            "1571611111511651",
            "5416510167517546",
            "5565416564554555",
            "4454554455444544",
            "0144401440144410",
            "1001000010010010"),
    RUNOFF("weather", "runoff", new int[]{0x203b51,0x245b71,0x4397a5,0x95e0d4,0x938b81,0xb8afa0,0xd5c9b2},
            "6666655666666556",
            "4444444444444444",
            "1001111011110011",
            "2122221222221222",
            "4122451255421254",
            "5134552255512355",
            "5125554255512256",
            "5125654555512555",
            "5235552555512555",
            "5225655555522556",
            "5525555555523555",
            "5525656555525555",
            "5555555555525556",
            "5525555655555655",
            "5655555555525555",
            "5555655555555556"),
    SOLID("paint", "flat", new int[]{0x933e33,0xbc4837,0xcf523a,0xe96749,0xff9465},
            "4444444444444443",
            "4333333333333331",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4322222222222221",
            "4311111111111111",
            "3100000000000000"),
    RANDOM("texture", "random", new int[]{0x503a60,0x865070,0xbf6871,0xe68c69,0xffc37f},
            "0022114400221133",
            "0022114400221133",
            "3322001144332200",
            "3322001144332200",
            "1144332222004433",
            "1144332222004433",
            "2200114433110022",
            "2200114433110022",
            "3311220033443311",
            "3311220033443311",
            "4422441133002244",
            "4422441133002244",
            "1100332200114422",
            "1100332200114422",
            "2244114400330011",
            "2244114400330011");

    static final List<BrushPattern> STRIP = List.of(values());
    final String mode, pattern;
    private final List<Run> runs;
    private record Run(int x, int y, int end, int color) {}

    BrushPattern(String mode, String pattern, int[] colors, String... rows) {
        this.mode = mode;
        this.pattern = pattern;
        var pixels = new ArrayList<Run>();
        if (rows.length != 16) throw new IllegalArgumentException(pattern);
        for (int y = 0; y < 16; y++) {
            String row = rows[y];
            if (row.length() != 16) throw new IllegalArgumentException(pattern);
            for (int x = 0; x < 16;) {
                int start = x++;
                while (x < 16 && row.charAt(x) == row.charAt(start)) x++;
                pixels.add(new Run(start, y, x, 0xff000000 | colors[row.charAt(start) - '0']));
            }
        }
        runs = List.copyOf(pixels);
    }

    void draw(GuiGraphicsExtractor g, int x, int y) {
        for (Run run : runs)
            g.fill(x + run.x, y + run.y, x + run.end, y + run.y + 1, run.color);
    }

    String labelKey() { return this == GRADIENT ? "scheme_gradient" : pattern; }

    PaletteBuilder.Scheme scheme() {
        return switch (this) {
            case BLEND, PATCHES, SOLID, RANDOM -> PaletteBuilder.Scheme.BLEND;
            default -> PaletteBuilder.Scheme.GRADIENT;
        };
    }

    static BrushPattern of(BrushDraft draft) {
        return switch (draft.mode) {
            case "single", "paint" -> SOLID;
            case "gradient" -> GRADIENT;
            case "depth" -> null;
            default -> switch (draft.pattern) {
                case "vertical", "horizontal" -> GRADIENT;
                case "patches" -> PATCHES;
                case "random" -> RANDOM;
                case "ground" -> GROUND;
                case "shadow" -> SHADOW;
                case "runoff" -> RUNOFF;
                default -> BLEND;
            };
        };
    }
}
