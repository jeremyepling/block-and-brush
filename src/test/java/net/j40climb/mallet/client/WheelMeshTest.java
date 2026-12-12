package net.j40climb.mallet.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.internal.toolkit.radial.RadialWheel;
import org.junit.jupiter.api.Test;

class WheelMeshTest {
    private record Vertex(float x, float y, int color) {}

    @Test
    void sidesFollowThePaintedRaysWithOneDisplayPixelOfCoverage() {
        for (var tool : List.of(Tool.MALLET, Tool.BRUSH)) {
            int count = WheelAction.forTool(tool).size();
            for (int scale : new int[]{1, 2, 4}) {
                for (int i = 0; i < count; i++) {
                    var wedge = new RadialWheel(0, 0, 138).wedge(i, count);
                    var vertices = new ArrayList<Vertex>();
                    new WheelMesh(wedge, WheelPalette.FACE, WheelPalette.RIM, scale)
                            .emit((x, y, color) -> vertices.add(new Vertex(x, y, color)));
                    checkSide(vertices, wedge.start(), scale, 1);
                    checkSide(vertices, wedge.end(), scale, -1);
                }
            }
        }
    }

    private static void checkSide(List<Vertex> vertices, double angle, int scale, int inward) {
        double dx = Math.cos(angle), dy = Math.sin(angle);
        // At each band boundary the same ray must bisect the transparent and solid vertices.
        double h = 0.5 / scale;
        for (double radius : new double[]{46 + h, 136 - h, 136 + h, 138 - h}) {
            int color = radius < 136 ? WheelPalette.FACE : WheelPalette.RIM;
            for (int side : new int[]{-1, 1}) {
                double offset = inward * side * h;
                double x = radius * dx - offset * dy, y = radius * dy + offset * dx;
                int expected = side == 1 ? color : color & 0xffffff;
                assertTrue(vertices.stream().anyMatch(v -> v.color == expected
                        && Math.hypot(v.x - x, v.y - y) < 0.0001));
            }
        }
    }
}
