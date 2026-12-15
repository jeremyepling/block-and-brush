package net.j40climb.mallet.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Render tool outlines at vanilla width and keep the ruler readable on light and dark blocks. */
public final class WorkshopOutline {
    // Match Hammer's charge bar without requiring Hammer to be installed.
    static final int PREVIEW = 0xFFAC72ED;
    //? if >=26.1 {
    private static float strokeWidth(int color, float width) {
        return switch (color) {
            case MalletRuler.TICK_BORDER -> width * 2.5f;
            case MalletRuler.CENTER -> width * 1.5f;
            default -> width;
        };
    }

    public static final net.minecraft.client.renderer.rendertype.RenderType MATERIAL =
            net.minecraft.client.renderer.rendertype.RenderTypes.text(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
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

    /** Vanilla's line pass can render a translucent border nearly white. Use the blended
     * texture pass for translucent edges and keep vanilla strokes for opaque tools. */
    public static boolean useQuads(List<WorkshopTarget.Line> lines) {
        if (SHADERS.getAsBoolean()) return true;
        for (var line : lines) if ((line.color() >>> 24) < 255) return true;
        return false;
    }

    public static void shaderPreview(List<WorkshopTarget.Line> lines,
            net.minecraft.client.renderer.state.level.CameraRenderState state, PoseStack.Pose pose, VertexConsumer vertices) {
        var camera = state.pos;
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
            state.orientation.transform(normal.normalize(strokeWidth(line.color(), scale)));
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

    public static void fill(List<MalletGhost.Face> faces, Vec3 camera, PoseStack.Pose pose, VertexConsumer vertices) {
        for (int index = 0; index < faces.size(); index++) {
            var face = faces.get(index);
            var quad = face.quad();
            var pos = face.pos();
            float x = (float)(pos.getX() - camera.x);
            float y = (float)(pos.getY() - camera.y);
            float z = (float)(pos.getZ() - camera.z);
            //? if >=26.1 {
            var n = quad.direction();
            //?} else {
            /*var n = quad.getDirection();
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            *///?}
            for (int i = 0; i < 4; i++) {
                //? if >=26.1 {
                var point = quad.position(i);
                float px = x + point.x(), py = y + point.y(), pz = z + point.z();
                long uv = quad.packedUV(i);
                float u = net.minecraft.client.model.geom.builders.UVPair.unpackU(uv);
                float v = net.minecraft.client.model.geom.builders.UVPair.unpackV(uv);
                //?} else {
                /*int base = i * stride;
                float px = x + Float.intBitsToFloat(data[base]);
                float py = y + Float.intBitsToFloat(data[base+1]);
                float pz = z + Float.intBitsToFloat(data[base+2]);
                float u = Float.intBitsToFloat(data[base+4]), v = Float.intBitsToFloat(data[base+5]);
                *///?}
                // Draw only the near face, even on pipelines that disable culling.
                if (i == 0 && px*n.getStepX() + py*n.getStepY() + pz*n.getStepZ() >= 0) break;
                vertices.addVertex(pose, px + n.getStepX()*.001f, py + n.getStepY()*.001f, pz + n.getStepZ()*.001f)
                        .setColor(face.color()).setUv(u,v).setLight(0xF000F0);
            }
        }
    }

    public static void draw(List<WorkshopTarget.Line> lines, Vec3 camera, PoseStack.Pose pose,
                            VertexConsumer vertices) {
        //? if >=26.1 {
        float baseWidth = net.minecraft.client.Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        //?} else {
        /*float width = 1.0F; // Legacy RenderType.lines() sets the width for the entire batch.
        var offset = new Vector3f();
        *///?}
        var normal = new Vector3f();
        for (var line : lines) {
            int color = line.color();
            normal.set((float) (line.x2() - line.x1()), (float) (line.y2() - line.y1()),
                    (float) (line.z2() - line.z1())).normalize();
            //? if >=26.1 {
            float width = strokeWidth(color, baseWidth);
            //?} else {
            /*if (color == MalletRuler.TICK_BORDER) {
                // Spread two fixed-width strokes across the sight line to frame the mint stroke.
                offset.set((float)(line.x1()-camera.x), (float)(line.y1()-camera.y), (float)(line.z1()-camera.z));
                float spread = offset.length() * .0015f;
                offset.cross(normal);
                if (offset.lengthSquared() > 1e-12f) {
                    offset.normalize(spread);
                    for (int side = -1; side <= 1; side += 2) {
                        double x = camera.x + side*offset.x, y = camera.y + side*offset.y, z = camera.z + side*offset.z;
                        vertex(vertices, pose, line.x1()-x, line.y1()-y, line.z1()-z, normal, color, width);
                        vertex(vertices, pose, line.x2()-x, line.y2()-y, line.z2()-z, normal, color, width);
                    }
                }
            }
            *///?}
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
