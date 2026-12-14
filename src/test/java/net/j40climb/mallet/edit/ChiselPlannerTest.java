package net.j40climb.mallet.edit;

import java.util.*;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.ChiselPlanner.*;
import static net.j40climb.mallet.edit.ChiselSettings.*;
import static net.j40climb.mallet.edit.Plan.Point;
import static org.junit.jupiter.api.Assertions.*;

class ChiselPlannerTest {
    private static final Point CENTER = new Point(-10,64,3);

    private static Set<Point> positions(ChiselSettings s, Point... pins) {
        Set<Point> result = new HashSet<>();
        for (var voxel : plan(s,List.of(pins))) assertTrue(result.add(voxel.point()),"duplicate voxel");
        return result;
    }

    @Test void eachControlRoundTripsAndMalformedPacketsFailClosed() {
        for (Mode mode : Mode.values()) {
            var s = defaults(mode);
            for (String axis : s.axes()) {
                var changed = s.adjust(axis,1);
                assertNotEquals(s.value(axis),changed.value(axis),axis);
                assertEquals(changed,decode(changed.encode()));
                assertEquals(s,changed.adjust(axis,-1));
            }
        }
        var ellipse = defaults(Mode.FORM).adjust("form",1);
        assertEquals(345,ellipse.adjust("rotation",-1).rotation());
        assertEquals(MAX_DIMENSION,ellipse.adjust("depth",Integer.MAX_VALUE).depth());
        assertEquals(1,ellipse.adjust("height",Integer.MIN_VALUE).height());
        assertThrows(IllegalArgumentException.class,() -> decode(new int[0]));
        for (int i = 0; i < ENCODED_SIZE; i++) {
            int[] packet = DEFAULT.encode();
            packet[i] = -1;
            if (i == 15) assertEquals(-1,decode(packet).seed());
            else assertThrows(IllegalArgumentException.class,() -> decode(packet),"field " + i);
        }
        assertEquals(DEFAULT,DEFAULT.adjust("subtract",1));
    }

    @Test void oldSettingsDefaultToSolidAndOnlyBranchesAcceptProfiles() {
        for (var mode : Mode.values()) {
            var settings = defaults(mode);
            assertEquals(Profile.SOLID,decode(Arrays.copyOf(settings.encode(),21)).profile());
        }
        assertEquals(Profile.WALL,DEFAULT.profile());
        assertEquals(Profile.TAPERED,DEFAULT.adjust("profile",2).profile());
        assertEquals(DEFAULT,DEFAULT.adjust("profile",4));
        int[] invalid = defaults(Mode.FORM).encode();
        invalid[21] = Profile.FENCE.ordinal();
        assertThrows(IllegalArgumentException.class,() -> decode(invalid));
    }

    @Test void routeProgressIncludesBridgesAndIgnoresWidthAndPinSpacing() {
        var straight = DEFAULT.adjust("profile",2).adjust("curvature",-15).adjust("irregularity",-2);
        var diagonal = plan(straight,List.of(CENTER,CENTER.offset(1,1,0)));
        assertEquals(List.of(Profile.SOLID,Profile.WALL,Profile.FENCE),diagonal.stream().map(Voxel::section).toList());
        var horizontal = plan(straight,List.of(CENTER,CENTER.offset(3,0,0)));
        assertEquals(List.of(Profile.SOLID,Profile.WALL,Profile.SOLID,Profile.FENCE),
                horizontal.stream().map(Voxel::section).toList());
        var shortTwig = plan(straight,List.of(CENTER,CENTER.offset(2,0,0)));
        assertEquals(List.of(Profile.SOLID,Profile.SOLID,Profile.FENCE),shortTwig.stream().map(Voxel::section).toList());
        var pins = List.of(CENTER,CENTER.offset(1,0,0),CENTER.offset(8,0,0),CENTER.offset(8,4,0));
        var wide = plan(straight.adjust("width",4).adjust("endWidth",4),pins);
        var sections = new HashMap<Point,Profile>();
        wide.forEach(v -> sections.put(v.point(),v.section()));
        assertEquals(Profile.SOLID,sections.get(pins.get(1)));
        assertEquals(Profile.WALL,sections.get(CENTER.offset(4,0,0)));
        assertEquals(Profile.WALL,sections.get(CENTER.offset(6,0,2)));
        assertEquals(Profile.SOLID,sections.get(pins.get(2)));
        assertEquals(Profile.FENCE,sections.get(pins.getLast()));
    }

    @Test void diagonalTwigsRemainFaceConnectedThroughAllPins() {
        var pins = List.of(CENTER,CENTER.offset(0,8,2),CENTER.offset(7,11,4),CENTER.offset(9,13,-4));
        var twig = DEFAULT;
        var cells = plan(twig,pins);
        assertTrue(cells.stream().anyMatch(v -> v.axis().equals("x")));
        assertTrue(cells.stream().anyMatch(v -> v.axis().equals("y")));
        assertTrue(cells.stream().anyMatch(v -> v.axis().equals("z")));
        var unseen = new HashSet<Point>();
        for (var cell : cells) assertTrue(unseen.add(cell.point()));
        assertTrue(unseen.containsAll(pins));
        assertConnected(unseen);
        assertNotEquals(cells,plan(twig.adjust("curvature",-15),pins));
    }

    private static void assertConnected(Set<Point> cells) {
        var unseen = new HashSet<>(cells);
        var queue = new ArrayDeque<Point>();
        queue.add(CENTER);
        assertTrue(unseen.remove(CENTER));
        while (!queue.isEmpty()) {
            Point p = queue.removeFirst();
            for (int d : List.of(-1,1)) {
                for (Point q : List.of(p.offset(d,0,0),p.offset(0,d,0),p.offset(0,0,d)))
                    if (unseen.remove(q)) queue.addLast(q);
            }
        }
        assertTrue(unseen.isEmpty());
    }

    @Test void branchDefaultsToASingleConnectedStrandEvenWithMaximumVariation() {
        assertEquals(1,DEFAULT.width());
        assertEquals(1,DEFAULT.endWidth());
        var flat = DEFAULT.adjust("curvature",-15);
        var pins = List.of(CENTER,CENTER.offset(14,0,-8));
        var strand = plan(flat,pins);
        assertEquals(1 + 14 + 8,strand.size());
        for (int seed = 0; seed < 8; seed++)
            assertEquals(strand,plan(flat.adjust("irregularity",20).adjust("seed",seed),pins));
        assertTrue(plan(flat.adjust("width",2),pins).size() > strand.size());
    }

    @Test void branchTapersFromBaseToTipAndTwoPinsCanBow() {
        var limb = DEFAULT.adjust("width",4).adjust("curvature",-15).adjust("irregularity",-2);
        Point end = CENTER.offset(20,0,0);
        var cells = positions(limb,CENTER,end);
        assertTrue(cells.contains(CENTER.offset(0,2,0)));
        assertFalse(cells.contains(end.offset(0,1,0)));
        assertTrue(cells.contains(end));
        assertTrue(positions(limb.adjust("taper",10),CENTER,end).size() < cells.size());
        assertTrue(positions(limb.adjust("endWidth",3),CENTER,end).size() > cells.size());
        var bow = positions(limb.adjust("curvature",20),CENTER,end);
        assertTrue(bow.stream().anyMatch(p -> p.y() > CENTER.y() + 2));
    }

    @Test void formsRotateHaveCapsAndHollowOnlyTheInterior() {
        var sphere = defaults(Mode.FORM);
        assertEquals(32,positions(sphere,CENTER).size());
        var oval = sphere.adjust("form",1).adjust("width",5).adjust("height",1).adjust("depth",-1);
        var ellipse = positions(oval,CENTER);
        assertTrue(ellipse.contains(CENTER.offset(4,0,0)));
        assertFalse(ellipse.contains(CENTER.offset(0,0,4)));
        var turned = positions(oval.adjust("rotation",6),CENTER);
        assertTrue(turned.contains(CENTER.offset(0,0,4)));
        assertEquals(ellipse.size(),turned.size());
        var cylinder = oval.adjust("form",1);
        var shell = positions(cylinder.adjust("hollow",1),CENTER);
        assertFalse(shell.contains(CENTER));
        assertTrue(shell.contains(CENTER.offset(0,2,0)));
        assertTrue(shell.contains(CENTER.offset(4,0,0)));
        var cone = positions(cylinder.adjust("form",1),CENTER);
        assertTrue(cone.contains(CENTER.offset(4,-2,0)));
        assertFalse(cone.contains(CENTER.offset(4,2,0)));
        assertTrue(cone.contains(CENTER.offset(0,2,0)));
        var rock = oval.adjust("form",3).adjust("irregularity",10);
        assertNotEquals(ellipse,positions(rock,CENTER));
        assertEquals(positions(rock,CENTER),positions(rock.adjust("subtract",1),CENTER));
    }

    @Test void boulderHasSeededFlatCutsAndCornersBeyondTheEllipse() {
        var rock = defaults(Mode.FORM).adjust("form",4).adjust("width",9).adjust("height",5).adjust("depth",9);
        var cells = positions(rock,CENTER);
        assertConnected(cells);
        assertEquals(cells,positions(rock,CENTER));
        assertNotEquals(cells,positions(rock.adjust("seed",1),CENTER));
        assertNotEquals(cells,positions(rock.adjust("irregularity",12),CENTER));
        assertTrue(cells.stream().anyMatch(p -> Math.hypot(p.x()-CENTER.x(),p.z()-CENTER.z()) > 6.5));
        assertFalse(cells.contains(CENTER.offset(6,4,6)));
        assertFalse(positions(rock.adjust("hollow",1),CENTER).contains(CENTER));
        // Clipping a convex rock with planes must leave every vertical column uninterrupted.
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            boolean started = false, ended = false;
            for (int y = -4; y <= 4; y++) {
                if (cells.contains(CENTER.offset(x,y,z))) {
                    assertFalse(ended);
                    started = true;
                } else if (started) ended = true;
            }
        }
        var turned = positions(rock.adjust("rotation",6),CENTER);
        assertEquals(cells.size(),turned.size());
        for (Point p : cells)
            assertTrue(turned.contains(CENTER.offset(CENTER.z()-p.z(),p.y()-CENTER.y(),p.x()-CENTER.x())));
    }

    @Test void quarterTurnsSwapHalfBlockCentersForMixedEvenAndOddDiameters() {
        var thin = defaults(Mode.FORM).adjust("form",1).adjust("width",-3).adjust("height",-2);
        var across = thin.adjust("width",3).adjust("depth",-3);
        var northSouth = positions(thin,CENTER);
        var eastWest = positions(across,CENTER);
        assertTrue(northSouth.contains(CENTER.offset(0,1,2)));
        assertTrue(eastWest.contains(CENTER.offset(2,1,0)));
        for (int turn = 0; turn < 4; turn++) {
            assertEquals(turn % 2 == 0 ? northSouth : eastWest,positions(thin.adjust("rotation",6*turn),CENTER));
            assertEquals(turn % 2 == 0 ? eastWest : northSouth,positions(across.adjust("rotation",6*turn),CENTER));
        }
    }

    @Test void foliageDensityOnlyAddsLeavesAndShuffleIsRepeatableAcrossOverlappingCenters() {
        var bush = defaults(Mode.FOLIAGE);
        assertTrue(positions(bush,CENTER).size() <= 64);
        var next = CENTER.offset(3,1,-1);
        var dense = bush.adjust("density",20);
        var sparse = dense.adjust("density",-12);
        var leaves = positions(sparse,CENTER,next);
        assertFalse(leaves.isEmpty());
        var union = positions(sparse,CENTER);
        union.addAll(positions(sparse,next));
        assertEquals(union,leaves);
        assertEquals(leaves,positions(sparse,next,CENTER,CENTER));
        assertTrue(positions(dense,CENTER,next).containsAll(leaves));
        assertTrue(positions(sparse.adjust("density",-8),CENTER).isEmpty());
        assertNotEquals(leaves,positions(sparse.adjust("seed",1),CENTER,next));
        var smooth = dense.adjust("irregularity",-12);
        var drooping = positions(smooth.adjust("droop",15),CENTER);
        assertTrue(drooping.stream().anyMatch(p -> p.y() < CENTER.y()-1));
    }

    @Test void aSinglePinGrowsConnectedAsymmetricTuftsWithInteriorGaps() {
        var bush = defaults(Mode.FOLIAGE);
        assertEquals(55,bush.density());
        assertTrue(positions(bush,CENTER).size() < 25);
        var crown = bush.adjust("width",4).adjust("height",3).adjust("depth",4).adjust("droop",-3);
        for (int seed = 0; seed < 5; seed++) {
            var shape = crown.adjust("seed",seed);
            var leaves = positions(shape,CENTER);
            assertConnected(leaves);
            var full = positions(shape.adjust("density",20),CENTER);
            assertTrue(full.containsAll(leaves));
            assertTrue(full.stream().filter(p -> Math.abs(p.x()-CENTER.x()) <= 2
                    && Math.abs(p.z()-CENTER.z()) <= 2 && Math.abs(p.y()-CENTER.y()) <= 1)
                    .filter(p -> !leaves.contains(p)).count() >= 8);
            assertTrue(full.stream().anyMatch(p -> !full.contains(
                    new Point(2*CENTER.x()-p.x(),p.y(),2*CENTER.z()-p.z()))));
        }
        var tiny = bush.adjust("width",-2).adjust("height",-2).adjust("depth",-4)
                .adjust("density",20).adjust("droop",-5).adjust("irregularity",-12);
        assertEquals(Set.of(CENTER.offset(-1,0,0),CENTER,CENTER.offset(1,0,0)),positions(tiny,CENTER));
    }

    @Test void trailsProjectOneSamplePerColumnWithStableBandsAndHeightHints() {
        var trail = defaults(Mode.TRAIL).adjust("width",2).adjust("irregularity",-7);
        var pins = List.of(CENTER,CENTER.offset(12,6,0));
        var samples = plan(trail,pins);
        for (int dz = 0; dz <= 2; dz++) {
            int z = CENTER.z() + dz;
            var v = samples.stream().filter(q -> q.point().x() == CENTER.x()+6 && q.point().z() == z)
                    .findFirst().orElseThrow();
            assertEquals(Band.values()[dz],v.band());
            assertEquals(CENTER.y()+3,v.point().y());
        }
        var crossing = List.of(CENTER,CENTER.offset(10,2,10),CENTER.offset(0,4,10),CENTER.offset(10,6,0));
        var rough = trail.adjust("irregularity",20);
        var route = plan(rough,crossing);
        var columns = new HashSet<Point>();
        for (var v : route) assertTrue(columns.add(new Point(v.point().x(),0,v.point().z())));
        assertEquals(route,plan(rough.adjust("trail",1).adjust("style",1),crossing));
        assertNotEquals(route,plan(rough.adjust("seed",1),crossing));
    }

    @Test void invalidAndOversizeShapesStopBeforeAWorldQuery() {
        assertThrows(IllegalStateException.class,() -> plan(DEFAULT,List.of(CENTER)));
        assertThrows(IllegalStateException.class,() -> plan(DEFAULT,Collections.nCopies(MAX_POINTS+1,CENTER)));
        assertThrows(IllegalStateException.class,() -> plan(DEFAULT,List.of(CENTER,new Point(Integer.MIN_VALUE,0,0))));
        var sphere = defaults(Mode.FORM);
        assertThrows(IllegalStateException.class,() -> plan(sphere,List.of(new Point(Integer.MAX_VALUE,0,0))));
        assertThrows(IllegalStateException.class,() -> plan(sphere.adjust("width",100),List.of(CENTER)));
        var sparse = defaults(Mode.FOLIAGE).adjust("width",100).adjust("height",100)
                .adjust("depth",100).adjust("density",-20).adjust("irregularity",-20);
        var pins = new ArrayList<Point>();
        for (int i = 0; i < MAX_POINTS; i++) pins.add(CENTER.offset(i,0,0));
        assertThrows(IllegalStateException.class,() -> plan(sparse,pins));
    }
}
