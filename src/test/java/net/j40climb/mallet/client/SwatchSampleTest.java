package net.j40climb.mallet.client;

import net.j40climb.mallet.brush.Pigments.Tone;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SwatchSampleTest {
    @Test void readsEveryPixelOnceIncludingAnOutlierBeyondTheFirstFrame() {
        int width = 128, height = 256;
        boolean[] seen = new boolean[width * height];
        var sample = SwatchSample.measure(width, height, (x, y) -> {
            int index = y * width + x;
            assertFalse(seen[index]);
            seen[index] = true;
            // A 32 by 32 grid would miss this pixel in both dimensions.
            return x == 1 && y == height - 1 ? 0xffff0000 : 0xff000000;
        });
        for (boolean read : seen) assertTrue(read);
        assertEquals(seen.length, sample.pixelCount());
        var red = Tone.of(0xff0000);
        double fraction = 1.0 / seen.length;
        double factor = fraction * (1 - fraction);
        assertEquals(factor * (red.a() * red.a() + red.b() * red.b()), sample.colorVariance(), 1e-15);
        assertEquals(factor * red.l() * red.l(), sample.lightnessVariance(), 1e-15);
    }

    @Test void flatColorsAndUnseenPixelsHaveNoVariation() {
        assertEquals(new SwatchSample(256, 0, 0), SwatchSample.measure(16, 16, (x, y) -> 0xff428c72));
        assertEquals(new SwatchSample(2, 0, 0), SwatchSample.measure(2, 1, (x, y) -> x == 0 ? 0xff00ff00 : 0x00ff0000));
        assertEquals(new SwatchSample(2, 0, 0), SwatchSample.measure(2, 1, (x, y) -> 0x00ffffff));
    }

    @Test void contrastIsUncappedAndPartialOpacityWeightsEachPixel() {
        var sample = SwatchSample.measure(2, 1, (x, y) -> x == 0 ? 0xff000000 : 0x55ffffff);
        double white = Tone.of(0xffffff).l();
        assertEquals(white * white * .75 * .25, sample.lightnessVariance(), 1e-14);
        assertEquals(0, sample.colorVariance(), 1e-14);
        var opaque = SwatchSample.measure(2, 1, (x, y) -> x == 0 ? 0xff000000 : 0xffffffff);
        assertTrue(opaque.lightnessVariance() > sample.lightnessVariance());
    }

    @Test void differentHuesCanVaryAtNearlyConstantLightness() {
        var sample = SwatchSample.measure(2, 1, (x, y) -> x == 0 ? 0xffff0000 : 0xff00a600);
        assertTrue(sample.colorVariance() > .03);
        assertTrue(sample.lightnessVariance() < .00001);
    }
}
