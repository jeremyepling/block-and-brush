// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.camera;

import net.j40climb.mallet.client.camera.CameraBook.Pose;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

final class Flight {
    private static final double RADIUS = 0.17;
    private static final double STEP = 0.12;

    private Flight() {}

    static Pose rotate(Pose pose, double dx, double dy) {
        return new Pose(pose.x(), pose.y(), pose.z(), pose.yaw() + (float) dx * 0.15f,
                pose.pitch() + (float) dy * 0.15f, pose.fov());
    }

    static Pose zoom(Pose pose, double delta) {
        return new Pose(pose.x(), pose.y(), pose.z(), pose.yaw(), pose.pitch(), pose.fov() - 4 * (float) Math.signum(delta));
    }

    static Pose advance(Pose pose, double speed, double dt) {
        var keys = Minecraft.getInstance().options;
        int forward = direction(keys.keyUp, keys.keyDown);
        int right = direction(keys.keyRight, keys.keyLeft);
        int rise = direction(keys.keyJump, keys.keyShift);
        if (forward == 0 && right == 0 && rise == 0) return pose;
        Vec3 delta = direction(pose.yaw(), forward, right, rise).scale(Math.min(dt, 0.05) * speed * 10);
        Vec3 p = sweep(pose.position(), delta, Flight::clear);
        return new Pose(p.x, p.y, p.z, pose.yaw(), pose.pitch(), pose.fov());
    }

    private static int direction(KeyMapping positive, KeyMapping negative) {
        return (positive.isDown() ? 1 : 0) - (negative.isDown() ? 1 : 0);
    }

    static Vec3 direction(float yaw, int forward, int right, int rise) {
        double angle = Math.toRadians(yaw);
        return new Vec3(-Math.sin(angle) * forward - Math.cos(angle) * right, rise,
                Math.cos(angle) * forward - Math.sin(angle) * right).normalize();
    }

    // Sweep the entire volume on each axis. Short steps let diagonal movement slide along a wall.
    static Vec3 sweep(Vec3 p, Vec3 delta, Predicate<AABB> clear) {
        int steps = Math.max(1, (int) Math.ceil(delta.length() / STEP));
        Vec3 d = delta.scale(1.0 / steps);
        for (int i = 0; i < steps; i++) {
            if (d.x != 0 && clear.test(box(p).expandTowards(d.x, 0, 0))) p = p.add(d.x, 0, 0);
            if (d.y != 0 && clear.test(box(p).expandTowards(0, d.y, 0))) p = p.add(0, d.y, 0);
            if (d.z != 0 && clear.test(box(p).expandTowards(0, 0, d.z))) p = p.add(0, 0, d.z);
        }
        return p;
    }

    private static AABB box(Vec3 at) {
        return new AABB(at, at).inflate(RADIUS);
    }

    static Vec3 raiseTripod(Vec3 point) {
        // The pin already stands 0.35 blocks above the top face.
        return clear(box(point).expandTowards(0, 1.15, 0)) ? point.add(0, 1.15, 0) : point;
    }

    static boolean available(Vec3 at) {
        return Double.isFinite(at.x) && Double.isFinite(at.y) && Double.isFinite(at.z) && clear(box(at));
    }

    private static boolean clear(AABB box) {
        var level = Minecraft.getInstance().level;
        if (level == null || level.isOutsideBuildHeight((int) Math.floor(box.minY))
                || level.isOutsideBuildHeight((int) Math.floor(box.maxY))) return false;
        var border = level.getWorldBorder();
        if (!border.isWithinBounds(box.minX, box.minZ) || !border.isWithinBounds(box.maxX, box.maxZ)) return false;
        int maxX = (int) Math.floor(box.maxX) >> 4;
        int maxZ = (int) Math.floor(box.maxZ) >> 4;
        for (int x = (int) Math.floor(box.minX) >> 4; x <= maxX; x++) {
            for (int z = (int) Math.floor(box.minZ) >> 4; z <= maxZ; z++) {
                if (!level.hasChunk(x, z)) return false;
            }
        }
        return !level.getBlockCollisions(null, box).iterator().hasNext();
    }
}
