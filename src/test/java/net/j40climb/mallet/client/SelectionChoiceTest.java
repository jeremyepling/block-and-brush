package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.ExtrudeStop;
import net.j40climb.mallet.Tool;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SelectionChoiceTest {
    @Test void everyModeStartsWithTheExpectedSelection() {
        var choice = new SelectionChoice();
        assertFalse(choice.cycle());
        for (var tool : Tool.values()) for (String mode : tool.modes) {
            choice.mode(mode);
            boolean fixedBox = List.of("break","move","copy","cut","rectangle","cube").contains(mode);
            boolean defaultAir = mode.equals("line") || mode.equals("circle");
            boolean defaultSurface = List.of("extrude","paint","texture").contains(mode);
            assertEquals(fixedBox,choice.box(),mode);
            assertEquals(defaultAir,choice.air(),mode);
            assertEquals(defaultAir || defaultSurface,choice.cycle(),mode);
            assertEquals(fixedBox || defaultSurface,choice.box(),mode);
            assertEquals(fixedBox || defaultSurface || mode.equals("roof"), Tool.usesCorners(mode,choice.alternate()),mode);
            choice.mode(mode);
            assertFalse(choice.air(),mode);
            assertEquals(defaultSurface,choice.alternate(),mode);
        }
    }

    @Test void buildsNeedBothCornersAndOnlyALockedCubeOffersFill() {
        for (String mode : List.of("rectangle","cube")) {
            var anchor = new MalletControls.Anchor(1,mode,mode,false);
            assertEquals(mode.equals("cube"),anchor.adjustable());
            for (int points : List.of(0,1)) {
                var hover = MalletHudState.of(mode,false,points,0,3,false,true,false);
                assertEquals("",hover.useHint());
                assertEquals("",hover.scroll());
            }
            var locked = MalletHudState.of(mode,true,1,0,3,false,true,false);
            assertEquals("build",locked.useHint());
            assertEquals(mode.equals("cube") ? "scroll_cube" : "",locked.scroll());
            assertFalse(locked.cycle());
        }
    }

    @Test void outlineCyclesFromAirThroughPathAndBox() {
        var choice = new SelectionChoice();
        choice.mode("line");
        assertEquals("selection_air",choice.label());
        for (String next : List.of("selection_path","selection_box","selection_air")) {
            assertTrue(choice.cycle());
            assertEquals(next,choice.label());
            assertEquals(next.equals("selection_air"),choice.air());
            assertEquals(next.equals("selection_box"),choice.alternate());
        }
    }

    @Test void circleCyclesBetweenAirAndBlockFaceAndResetsOnModeChange() {
        var choice = new SelectionChoice();
        choice.mode("circle");
        assertEquals("selection_air",choice.label());
        assertTrue(choice.cycle());
        assertEquals("selection_block_face",choice.label());
        assertFalse(choice.air());
        assertFalse(choice.alternate());
        assertFalse(Tool.usesCorners("circle",true));
        assertTrue(choice.cycle());
        assertEquals("selection_air",choice.label());
        assertTrue(choice.cycle());
        choice.mode("extrude");
        assertEquals("selection_surface",choice.label());
        choice.mode("circle");
        assertEquals("selection_air",choice.label());
    }

    @Test void lockedBoxesSurviveTreatmentChangesUntilTheToolChanges() {
        var choice = new SelectionChoice();
        choice.mode("paint");
        assertEquals("selection_surface",choice.label());
        choice.cycle();
        choice.mode("texture",true);
        assertEquals("selection_box",choice.label());
        choice.mode("line",true);
        assertEquals("selection_air",choice.label());
        choice.cycle();
        choice.mode("");
        choice.mode("line");
        assertEquals("selection_air",choice.label());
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
