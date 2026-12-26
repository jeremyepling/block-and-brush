package net.j40climb.mallet;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.edit.ChiselPlanner;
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

    @Test void branchProfilesQuoteTheExactMaterialsAlongTheStrand() {
        var straight = ChiselSettings.DEFAULT.adjust("profile",-1).adjust("curvature",-15);
        String wall = "minecraft:mud_brick_wall[up=true]", fence = "minecraft:spruce_fence[west=true]";
        var pins = List.of(ORIGIN,ORIGIN.offset(1,0,0),ORIGIN.offset(8,0,0));
        for (int i = 1; i <= 2; i++) {
            var single = new ChiselMaterials(straight.adjust("profile",i),"minecraft:spruce_log",wall,fence);
            var blocks = ChiselPlanner.plan(single.settings(),pins);
            assertEquals(List.of(i == 1 ? wall : fence),blocks.stream().map(single::block).distinct().toList());
        }
        var mixed = new ChiselMaterials(straight.adjust("profile",3),"minecraft:spruce_log",wall,fence);
        var blocks = ChiselPlanner.plan(mixed.settings(),pins);
        String log = "minecraft:spruce_log[axis=x]";
        assertEquals(List.of(log,log,log,wall,wall,wall,log,fence,fence),
                blocks.stream().map(mixed::block).toList());
        var plan = new Plan("branch",blocks.stream().map(v -> new Plan.Change(v.point(),Plan.EMPTY,
                new Plan.Cell(mixed.block(v),null))).toList());
        assertEquals(Map.of("minecraft:spruce_log",4,"minecraft:mud_brick_wall",3,"minecraft:spruce_fence",2),plan.costs());
        assertEquals(Map.of("minecraft:spruce_log",-4,"minecraft:mud_brick_wall",-3,"minecraft:spruce_fence",-2),
                plan.inverse().costs());
        assertEquals("minecraft:spruce_fence",ChiselMaterials.fenceItem(fence));
        assertEquals("minecraft:dark_oak_fence",ChiselMaterials.fenceItem("minecraft:stripped_dark_oak_wood"));
        assertEquals("minecraft:warped_fence",ChiselMaterials.fenceItem("minecraft:warped_stem"));
        assertEquals("minecraft:oak_fence",ChiselMaterials.fenceItem(wall));
    }

    @Test void automaticAccentsRespectAvailabilityWithoutReplacingTheOffhand() {
        String base = "minecraft:stone", restricted = "minecraft:infested_stone";
        var choices = List.of(base, restricted);
        Function<String, Pigments.Tone> tones =
                id -> Pigments.Tone.of(0x707070);
        assertEquals(base, ChiselMaterials.companion(base, choices, false, tones));
        assertEquals(restricted, ChiselMaterials.companion(base, choices, true, tones));
        assertEquals(restricted, ChiselMaterials.companion(restricted, List.of(restricted), false, tones));
    }

    @Test void mixedVolumesUseTheClosestVisibleAccentRegardlessOfItsName() {
        for (var mode : java.util.List.of(FORM, FOLIAGE)) {
            var settings = ChiselSettings.defaults(mode).adjust("mix",1);
            for (String base : java.util.List.of("minecraft:white_wool", "minecraft:oak_leaves")) {
                String suffix = base.endsWith("_leaves") ? "_leaves" : "";
                String near = "mod:close" + suffix, far = "minecraft:andesite" + suffix;
                var accent = ChiselMaterials.companion(base, List.of(far, near, base), false, id ->
                        Pigments.Tone.of(id.equals(base) ? 0xeeeeee :
                                id.equals(near) ? 0xdfdfdf : 0x707070));
                assertEquals(near, accent);
                var mixed = new ChiselMaterials(settings,base,base,base,accent);
                var palette = new HashSet<String>();
                for (int x = 0; x < 100; x++)
                    palette.add(mixed.block(new Voxel(ORIGIN.offset(x,0,0),"y",Band.CENTER)));
                assertEquals(java.util.Set.of(base,near),palette);
            }
        }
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
