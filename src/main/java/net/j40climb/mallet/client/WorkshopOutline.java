package net.j40climb.mallet.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Render each colored edge once at the vanilla line width. */
public final class WorkshopOutline {
    // Match Hammer's charge bar without requiring Hammer to be installed.
    static final int PREVIEW = 0xFFAC72ED;
    // Corners indexed by their x, y, z bits. Wind outward around each face.
    private static final int[] DOWN = {0,4,5,1}, UP = {2,3,7,6}, NORTH = {0,2,6,4},
            SOUTH = {1,5,7,3}, WEST = {0,1,3,2}, EAST = {4,6,7,5};

    //? if >=26.1 {
    // Iris maps this full-bright translucent pipeline. Some packs discard debug quads
    // and replace the vanilla line width with a constant.
    public static final net.minecraft.client.renderer.rendertype.RenderType PREVIEW_QUADS =
            net.minecraft.client.renderer.rendertype.RenderTypes.text(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("builders_workshop", "textures/preview.png"));

    // Cache API lookup only. Shader packs can be switched while playing.
    public static final java.util.function.BooleanSupplier SHADERS = shaderCheck();

    private static java.util.function.BooleanSupplier shaderCheck() {
        try {
            var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var instance = api.getMethod("getInstance").invoke(null);
            var active = api.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return Boolean.TRUE.equals(active.invoke(instance));
                } catch (ReflectiveOperationException ignored) {
                    return false;
                }
            };
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return () -> false;
        }
    }

    public static void shaderPreview(List<MalletGhost.Face> faces, List<WorkshopTarget.Line> lines,
            net.minecraft.client.renderer.state.level.CameraRenderState state, PoseStack.Pose pose, VertexConsumer vertices) {
        var camera = state.pos;
        fill(faces, camera, pose, vertices, true);
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        // Convert half a vanilla stroke from pixels to view space at unit depth.
        float scale = window.getAppropriateLineWidth() / (window.getHeight() * Math.abs(state.projectionMatrix.m11()));
        var a = new Vector3f();
        var b = new Vector3f();
        var normal = new Vector3f();
        for (var line : lines) {
            a.set((float)(line.x1()-camera.x), (float)(line.y1()-camera.y), (float)(line.z1()-camera.z));
            b.set((float)(line.x2()-camera.x), (float)(line.y2()-camera.y), (float)(line.z2()-camera.z));
            state.orientation.transformInverse(a);
            state.orientation.transformInverse(b);
            if (a.z >= 0 && b.z >= 0) continue;
            // Perpendicular to the projected segment, without dividing by either endpoint depth.
            normal.set(a.y*b.z - b.y*a.z, b.x*a.z - a.x*b.z, 0);
            if (normal.lengthSquared() < 1e-12f) continue;
            state.orientation.transform(normal.normalize(scale));
            float da = -a.z, db = -b.z;
            state.orientation.transform(a);
            state.orientation.transform(b);
            stroke(vertices, pose, a, normal, da, line.color());
            stroke(vertices, pose, b, normal, db, line.color());
            stroke(vertices, pose, b, normal, -db, line.color());
            stroke(vertices, pose, a, normal, -da, line.color());
        }
    }

    private static void stroke(VertexConsumer v, PoseStack.Pose pose, Vector3f p, Vector3f n, float d, int color) {
        v.addVertex(pose, p.x + n.x*d, p.y + n.y*d, p.z + n.z*d)
                .setColor(color).setUv(.5f, .5f).setLight(0xF000F0);
    }
    //?}

    public static void fill(List<MalletGhost.Face> faces, Vec3 camera, PoseStack.Pose pose, VertexConsumer vertices, boolean shaded) {
        for (var face : faces) {
            int[] corners = switch (face.normal()) {
                case DOWN -> DOWN;
                case UP -> UP;
                case NORTH -> NORTH;
                case SOUTH -> SOUTH;
                case WEST -> WEST;
                case EAST -> EAST;
            };
            var p = face.pos();
            // Lift off the terrain without covering the edge stroke.
            double x = p.getX() - camera.x + face.normal().getStepX() * .002;
            double y = p.getY() - camera.y + face.normal().getStepY() * .002;
            double z = p.getZ() - camera.z + face.normal().getStepZ() * .002;
            int color = face.color();
            if (shaded) {
                // Preserve the tint through tonemapping, keeping blocked and cut faces translucent.
                int alpha = Math.min(180, (color >>> 24) * 2);
                color = (color & 0xffffff) | (alpha << 24);
            }
            for (int i : corners) {
                vertices.addVertex(pose, (float)(x + (i >> 2)), (float)(y + (i >> 1 & 1)), (float)(z + (i & 1)))
                        .setColor(color);
                if (shaded) vertices.setUv(.5f, .5f).setLight(0xF000F0);
            }
        }
    }

    public static void draw(List<WorkshopTarget.Line> lines, Vec3 camera, PoseStack.Pose pose,
                            VertexConsumer vertices) {
        //? if >=26.1 {
        float width = net.minecraft.client.Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        //?} else {
        /*float width = 1.0F; // Legacy RenderType.lines() sets the width for the entire batch.
        *///?}
        var normal = new Vector3f();
        for (var line : lines) {
            int color = line.color();
            normal.set((float) (line.x2() - line.x1()), (float) (line.y2() - line.y1()),
                    (float) (line.z2() - line.z1())).normalize();
            vertex(vertices, pose, line.x1() - camera.x, line.y1() - camera.y, line.z1() - camera.z, normal, color, width);
            vertex(vertices, pose, line.x2() - camera.x, line.y2() - camera.y, line.z2() - camera.z, normal, color, width);
        }
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, double x, double y, double z,
                               Vector3f normal, int color, float width) {
        vertices.addVertex(pose, (float) x, (float) y, (float) z)
                .setColor(color).setNormal(pose, normal.x, normal.y, normal.z);
        //? if >=26.1 {
        vertices.setLineWidth(width);
        //?}
    }

    private WorkshopOutline() {}
}
