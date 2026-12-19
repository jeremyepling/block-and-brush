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
        assertEquals(95,sent.intensity());
        controls.scroll(start,-3);
        controls.cycle(start);
        controls.scroll(start,-2);
        assertNull(controls.poll());
        controls.received(sent);
        assertTrue(controls.pending());
        var last = controls.poll();
        assertEquals(80,last.intensity());
        assertEquals(start.tuning(),last.tuning());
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
        for (String key : List.of("intensity","size","reach","intensity")) {
            assertEquals(key,controls.field(weather));
            controls.scroll(weather,.75);
            controls.cycle(weather);
            assertNull(controls.poll());
        }
        assertEquals(List.of("intensity"),BrushControls.options(mix("paint")));
        assertEquals(List.of("depth"),BrushControls.options(mix("depth")));
        controls.scroll(mix("depth"),100);
        assertEquals(100,controls.poll().depth());
        controls.reset();
        assertFalse(controls.pending());
        assertEquals("intensity",controls.field(weather));
        controls.scroll(mix("paint"),1);
        assertFalse(controls.pending());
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
