package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.Tool;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SelectionChoiceTest {
    @Test void onlyOutlineExtrudeAndBothBrushTreatmentsCanSwitch() {
        var choice = new SelectionChoice();
        assertFalse(choice.cycle());
        for (var tool : Tool.values()) for (String mode : tool.modes) {
            choice.mode(mode);
            boolean fixedBox = List.of("break","move","copy","cut").contains(mode);
            boolean canSwitch = List.of("line","extrude","paint","texture").contains(mode);
            assertEquals(fixedBox,choice.box(),mode);
            assertEquals(canSwitch,choice.cycle(),mode);
            assertEquals(fixedBox || canSwitch,choice.box(),mode);
            assertEquals(fixedBox || canSwitch || mode.equals("roof"), Tool.usesCorners(mode,choice.alternate()),mode);
            choice.mode(mode);
            assertEquals(canSwitch,choice.alternate(),mode);
            assertEquals(canSwitch,choice.cycle(),mode);
            assertEquals(fixedBox,choice.box(),mode);
        }
    }

    @Test void onlyOutlineOffersAirAndItDoesNotPersistAcrossModeChanges() {
        var choice = new SelectionChoice();
        choice.mode("line");
        for (String next : List.of("selection_box","selection_air","selection_path","selection_box","selection_air")) {
            assertTrue(choice.cycle());
            assertEquals(next, choice.label());
            assertEquals(next.equals("selection_air"), choice.air());
            assertEquals(next.equals("selection_box"), choice.alternate());
        }
        choice.mode("extrude");
        assertFalse(choice.air());
        choice.cycle();
        choice.cycle();
        assertEquals("selection_surface",choice.label());
        assertFalse(choice.air());
    }

    @Test void lockedBoxesSurviveTreatmentChangesUntilTheToolChanges() {
        var choice = new SelectionChoice();
        choice.mode("paint");
        assertEquals("selection_surface",choice.label());
        choice.cycle();
        choice.mode("texture",true);
        assertEquals("selection_box",choice.label());
        choice.mode("line",true);
        assertEquals("selection_path",choice.label());
        choice.cycle();
        choice.mode("");
        choice.mode("line");
        assertFalse(choice.box());
    }

    @Test void firstPointDoesNotOfferAnEarlyBuildOrExtrudeSettings() {
        for (String mode : List.of("line","extrude")) {
            var first = MalletHudState.of(mode,false,1,0,1,false,true,false,ExtrudeStop.MANUAL,true);
            assertEquals("first_set",first.stage());
            assertTrue(first.cancel());
            assertEquals("",first.useHint());
            assertEquals("",first.scroll());
        }
        assertEquals("build",MalletHudState.of("line",true,1,0,3,false,true,false,ExtrudeStop.MANUAL,true).useHint());
        var extrude = MalletHudState.of("extrude",false,1,6,2,false,true,false,ExtrudeStop.MANUAL,true);
        assertEquals("extend",extrude.useHint());
        assertEquals("scroll_extrude",extrude.scroll());
    }
}
