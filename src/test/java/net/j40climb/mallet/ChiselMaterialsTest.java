package net.j40climb.mallet;

import net.j40climb.mallet.edit.ChiselPlanner.Band;
import net.j40climb.mallet.edit.ChiselPlanner.Voxel;
import net.j40climb.mallet.edit.ChiselSettings;
import net.j40climb.mallet.edit.Plan;
import org.junit.jupiter.api.Test;

import static net.j40climb.mallet.edit.ChiselSettings.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class ChiselMaterialsTest {
    private static final Plan.Point ORIGIN = new Plan.Point(0,0,0);

    @Test void branchesKeepTheItemButFollowTheAxis() {
        var logs = new ChiselMaterials(ChiselSettings.DEFAULT,"minecraft:oak_log");
        assertEquals("minecraft:oak_log",logs.block(new Voxel(ORIGIN,"y",Band.CENTER)));
        var lateral = logs.block(new Voxel(ORIGIN,"z",Band.CENTER));
        assertEquals("minecraft:oak_log[axis=z]",lateral);
        assertEquals("minecraft:oak_log",Plan.item(lateral));
        assertTrue(ChiselMaterials.wood(lateral));
        assertFalse(ChiselMaterials.wood("minecraft:oak_planks"));
    }

    @Test void theCenterWearsFirstAndCustomUsesOnlyTheSelectedBlock() {
        var trail = ChiselSettings.defaults(TRAIL).adjust("wear",-10);
        var footpath = new ChiselMaterials(trail,Plan.AIR);
        assertEquals("minecraft:dirt_path",footpath.block(new Voxel(ORIGIN,"y",Band.CENTER)));
        assertNotEquals("minecraft:dirt_path",footpath.block(new Voxel(ORIGIN,"y",Band.EDGE)));
        var mixed = trail.adjust("style",1).adjust("interior",1).adjust("edge",4);
        var bands = new ChiselMaterials(ChiselSettings.decode(mixed.encode()),Plan.AIR);
        assertEquals("minecraft:stone",bands.block(new Voxel(ORIGIN,"y",Band.CENTER)));
        assertEquals("minecraft:coarse_dirt",bands.block(new Voxel(ORIGIN,"y",Band.INTERIOR)));
        assertEquals("minecraft:moss_block",bands.block(new Voxel(ORIGIN,"y",Band.EDGE)));
        var custom = new ChiselMaterials(trail.adjust("style",2),"minecraft:bricks");
        for (var band : Band.values()) assertEquals("minecraft:bricks",custom.block(new Voxel(ORIGIN,"y",band)));
    }
}
