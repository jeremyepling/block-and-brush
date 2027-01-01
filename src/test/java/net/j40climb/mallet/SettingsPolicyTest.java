package net.j40climb.mallet;

import java.util.List;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.ChiselSettings.Mode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettingsPolicyTest {
    @Test void onlyNewMaterialPlacementsDependOnTheOffhand() {
        for (String mode : List.of("line","circle","rectangle","cube","roof","wall","floor"))
            assertTrue(Tool.usesOffhand(mode), mode);
        for (String mode : List.of("edit","break","move","extrude","paint","texture"))
            assertFalse(Tool.usesOffhand(mode), mode);
        for (Mode mode : Mode.values()) {
            var settings = ChiselSettings.defaults(mode);
            assertEquals(mode != Mode.TRAIL, settings.usesOffhand());
            if (mode.fixedVolume()) assertFalse(settings.adjust("subtract",1).usesOffhand());
        }
        var trail = ChiselSettings.defaults(Mode.TRAIL);
        for (String setting : List.of("style","interior","edge")) {
            var custom = trail.adjust(setting, setting.equals("style") ? 2 : 3);
            assertTrue(custom.usesOffhand());
            assertFalse(custom.adjust("trail",2).usesOffhand());
        }
    }

    @Test void everyVisibleStopRoundTripsThroughTheServer() {
        assertEquals(List.of(ExtrudeStop.values()), ExtrudeStop.choices());
        for (var stop : ExtrudeStop.choices()) {
            assertEquals(stop, ExtrudeStop.fromStep(stop.choice()));
            assertEquals(stop == ExtrudeStop.MANUAL, stop.manualDistance());
        }
        assertThrows(IllegalArgumentException.class, () -> ExtrudeStop.fromStep(0));
        assertThrows(IllegalArgumentException.class, () -> ExtrudeStop.fromStep(4));
    }
}
