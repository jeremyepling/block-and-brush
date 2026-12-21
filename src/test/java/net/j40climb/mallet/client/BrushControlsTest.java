package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushControlsTest {
    private static BrushSettings mix(String mode) {
        return BrushSettings.defaults(mode,List.of("minecraft:stone","minecraft:andesite"),8);
    }

    @Test void rapidScrollKeepsOneUpdateInFlightAcrossSettingChanges() {
        var controls = new BrushControls();
        var start = mix("texture").withShape(BrushSettings.Shape.WALL);
        controls.scroll(start,-.5);
        assertNull(controls.poll());
        controls.scroll(start,-.5);
        var sent = controls.poll();
        assertEquals(2, sent.size());
        controls.scroll(start,-3);
        controls.cycle(start);
        controls.scroll(start,-2);
        assertNull(controls.poll());
        controls.received(sent);
        assertTrue(controls.pending());
        var last = controls.poll();
        assertEquals(100, last.intensity());
        assertEquals(60, last.tuning().weight());
        assertEquals(1,last.size());
        assertEquals(start.seed(),last.seed());
        assertEquals(start.mix(),last.mix());
        assertEquals(BrushSettings.Shape.WALL,last.shape());
        controls.received(last);
        assertFalse(controls.pending());
    }

    @Test void onlyRelevantSettingsCycleAndFractionalStepsCannotLeak() {
        var controls = new BrushControls();
        var weather = mix("weather");
        for (String key : List.of("size","reach","size")) {
            assertEquals(key,controls.field(weather));
            controls.scroll(weather,.75);
            controls.cycle(weather);
            assertNull(controls.poll());
        }
        assertEquals(List.of("size","weight"), BrushControls.options(mix("texture")));
        assertTrue(BrushControls.options(mix("paint")).isEmpty());
        assertEquals(List.of("depth"),BrushControls.options(mix("depth")));
        controls.scroll(mix("depth"),100);
        assertEquals(100,controls.poll().depth());
        controls.reset();
        assertFalse(controls.pending());
        assertEquals("size",controls.field(weather));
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
        assertTrue(BrushSettings.axes("texture", "random").isEmpty());
        assertEquals(List.of("size","reach"), BrushSettings.axes("weather", "ground"));
    }

    @Test void replacementReplyCannotResendAnOldModesSettings() {
        var controls = new BrushControls();
        var start = mix("texture");
        controls.scroll(start,-1);
        assertNotNull(controls.poll());
        controls.scroll(start,-2);
        controls.received(mix("depth"));
        assertNull(controls.poll());
        assertFalse(controls.pending());
    }
}
