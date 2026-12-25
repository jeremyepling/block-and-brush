package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushControlsTest {
    private static BrushSettings mix(String mode) {
        return BrushSettings.defaults(mode,List.of("minecraft:stone","minecraft:andesite"),8);
    }

    @Test void rapidScrollKeepsOneUpdateInFlight() {
        var controls = new BrushControls();
        var start = mix("weather").withShape(BrushSettings.Shape.WALL);
        controls.scroll(start,-.5);
        assertNull(controls.poll());
        controls.scroll(start,-.5);
        var sent = controls.poll();
        assertEquals(3, sent.reach());
        controls.scroll(start,-3);
        controls.scroll(start,1);
        assertNull(controls.poll());
        controls.received(sent);
        assertTrue(controls.pending());
        var last = controls.poll();
        assertEquals(100, last.intensity());
        assertEquals(2, last.reach());
        assertEquals(start.size(), last.size());
        assertEquals(start.tuning(), last.tuning());
        assertEquals(start.seed(),last.seed());
        assertEquals(start.mix(),last.mix());
        assertEquals(BrushSettings.Shape.WALL,last.shape());
        controls.received(last);
        assertFalse(controls.pending());
    }

    @Test void onlyRelevantSettingsCycleAndFractionalStepsCannotLeak() {
        var controls = new BrushControls();
        var weather = mix("weather");
        for (int i = 0; i < 3; i++) {
            assertEquals("reach",controls.field(weather));
            controls.scroll(weather,.75);
            controls.cycle(weather);
            assertNull(controls.poll());
        }
        assertTrue(BrushControls.options(mix("texture")).isEmpty());
        assertTrue(BrushControls.options(mix("gradient")).isEmpty());
        assertTrue(BrushControls.options(mix("paint")).isEmpty());
        assertEquals(List.of("depth"),BrushControls.options(mix("depth")));
        controls.scroll(mix("depth"),100);
        assertEquals(100,controls.poll().depth());
        controls.reset();
        assertFalse(controls.pending());
        assertEquals("reach",controls.field(weather));
        controls.cycle(mix("paint"));
        assertEquals("", controls.field(mix("paint")));
        controls.scroll(mix("paint"),1);
        assertFalse(controls.pending());
    }

    @Test void editorWheelAndPresetBoundsAgreeEvenAtExtremeDeltas() {
        var brush = new BrushDraft(mix("weather"));
        for (String key : List.of("size","reach","depth","weight","range","variation")) {
            var scale = BrushSettings.Scale.of(key);
            brush.adjust(key, Integer.MIN_VALUE);
            assertEquals(scale.min, brush.value(key));
            assertEquals(scale.min, new BrushDraft(brush.settings()).value(key));
            brush.adjust(key, Integer.MAX_VALUE);
            assertEquals(scale.max, brush.value(key));
            assertEquals(scale.max, new BrushDraft(brush.settings()).value(key));
            assertFalse(scale.accepts(scale.max + 1));
            assertFalse(scale.accepts(scale.min - 1));
        }
    }

    @Test void onlyPatternsWithAdjustablePatchesOfferAdvanced() {
        assertEquals(List.of("reach"), BrushControls.options(mix("weather")));
        assertEquals(List.of("size", "weight"), BrushControls.advanced("texture", "patches"));
        assertEquals(List.of("size"), BrushControls.advanced("texture", "blend"));
        for (String name : List.of("ground", "shadow", "runoff")) {
            for (String mode : List.of("weather", "texture")) {
                assertEquals(List.of("size"), BrushControls.advanced(mode, name));
                assertTrue(BrushControls.hasReach(mode, name));
            }
        }
        for (String name : List.of("vertical", "horizontal")) {
            assertEquals(List.of("size"), BrushControls.advanced("gradient", name));
            assertEquals(List.of("size"), BrushControls.advanced("texture", name));
        }
        assertTrue(BrushControls.advanced("texture", "random").isEmpty());
        for (String mode : List.of("depth", "paint", "single"))
            assertTrue(BrushControls.advanced(mode, "patches").isEmpty());
    }

    @Test void replacementReplyCannotResendAnOldModesSettings() {
        var controls = new BrushControls();
        var start = mix("weather");
        controls.scroll(start,-1);
        assertNotNull(controls.poll());
        controls.scroll(start,-2);
        controls.received(mix("depth"));
        assertNull(controls.poll());
        assertFalse(controls.pending());
    }
}
