package net.j40climb.mallet.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.j40climb.mallet.client.MalletGhost.Face;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** One immutable mesh and its most recent camera order. */
final class GhostFaceOrder {
    static final GhostFaceOrder EMPTY = new GhostFaceOrder(List.of());
    final List<Face> faces;
    private BlockPos origin;
    private List<Face> ordered;

    GhostFaceOrder(List<Face> faces) {
        this.faces = List.copyOf(faces);
    }

    List<Face> nearestFirst(Vec3 eye) {
        if (faces.size() < 2) return faces;
        if (origin == null || origin.getX() != Math.floor(eye.x) || origin.getY() != Math.floor(eye.y)
                || origin.getZ() != Math.floor(eye.z)) {
            origin = BlockPos.containing(eye);
            ordered = sort(origin);
        }
        return ordered;
    }

    // These translucent quads write depth. Draw the nearest block first or a rear wall
    // will already have blended into the pixel. Each grid crossing along a camera ray
    // increases Manhattan distance, independent of view direction and sub-block motion.
    private List<Face> sort(BlockPos camera) {
        int min = Integer.MAX_VALUE, max = 0;
        for (var face : faces) {
            int distance = camera.distManhattan(face.pos());
            min = Math.min(min,distance);
            max = Math.max(max,distance);
        }
        if (min == max) return faces;
        var result = new Face[faces.size()];
        if (max - min > Math.max(64,faces.size())) {
            // Distant, disconnected groups must not allocate one bucket per intervening block.
            faces.toArray(result);
            Arrays.sort(result,Comparator.comparingInt(face -> camera.distManhattan(face.pos())));
        } else {
            // Stable counting sort keeps every model's original quad order.
            int[] ends = new int[max - min + 1];
            for (var face : faces) ends[camera.distManhattan(face.pos()) - min]++;
            for (int i = 1; i < ends.length; i++) ends[i] += ends[i-1];
            for (int i = faces.size() - 1; i >= 0; i--) {
                var face = faces.get(i);
                result[--ends[camera.distManhattan(face.pos()) - min]] = face;
            }
        }
        // A deferred draw may still reference this snapshot when the camera moves.
        return Collections.unmodifiableList(Arrays.asList(result));
    }
}
