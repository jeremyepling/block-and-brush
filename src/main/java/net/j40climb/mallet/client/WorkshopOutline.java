package net.j40climb.mallet.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Keep the vanilla stroke width. Shader previews add a dark rim outside the stroke. */
public final class WorkshopOutline {
    // Match Hammer's charge bar without requiring Hammer to be installed.
    static final int PREVIEW = 0xFFAC72ED;
    //? if >=26.1 {
    public static final net.minecraft.client.renderer.rendertype.RenderType MATERIAL =
            net.minecraft.client.renderer.rendertype.RenderTypes.text(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
    // Iris maps this full-bright translucent pipeline. Some packs discard debug quads
    // and replace the vanilla line width with a constant.
    public static final net.minecraft.client.renderer.rendertype.RenderType PREVIEW_QUADS =
            net.minecraft.client.renderer.rendertype.RenderTypes.text(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("block_and_brush", "textures/preview.png"));

    //?}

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

    //? if >=26.1 {
    /** Vanilla's line pass can render a translucent border nearly white. Use the blended
     * texture pass for translucent edges and keep vanilla strokes for opaque tools. */
    public static boolean useQuads(List<WorkshopTarget.Line> lines) {
        if (SHADERS.getAsBoolean()) return true;
        for (var line : lines) if ((line.color() >>> 24) < 255) return true;
        return false;
    }

    public static void shaderPreview(List<WorkshopTarget.Line> lines,
            net.minecraft.client.renderer.state.level.CameraRenderState state, PoseStack.Pose pose, VertexConsumer vertices) {
        shaderPreview(lines,state.pos,state.orientation,state.projectionMatrix.m11(),pose,vertices);
    }
    //?}

    public static void shaderPreview(List<WorkshopTarget.Line> lines, Vec3 camera, org.joml.Quaternionfc orientation,
                                     float projectionY, PoseStack.Pose pose, VertexConsumer vertices) {
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        // Convert half a vanilla stroke from pixels to view space at unit depth.
        //? if >=26.1 {
        float width = window.getAppropriateLineWidth();
        //?} else {
        /*float width = Math.max(2f, window.getWidth() / 1920f * 2.5f);
        *///?}
        float scale = width / (window.getHeight() * Math.abs(projectionY));
        boolean contrast = SHADERS.getAsBoolean();
        var a = new Vector3f();
        var b = new Vector3f();
        var normal = new Vector3f();
        for (var line : lines) {
            a.set((float)(line.x1()-camera.x), (float)(line.y1()-camera.y), (float)(line.z1()-camera.z));
            b.set((float)(line.x2()-camera.x), (float)(line.y2()-camera.y), (float)(line.z2()-camera.z));
            orientation.transformInverse(a);
            orientation.transformInverse(b);
            if (a.z >= 0 && b.z >= 0) continue;
            // Perpendicular to the projected segment, without dividing by either endpoint depth.
            normal.set(a.y*b.z - b.y*a.z, b.x*a.z - a.x*b.z, 0);
            if (normal.lengthSquared() < 1e-12f) continue;
            orientation.transform(normal.normalize(scale));
            float da = -a.z, db = -b.z;
            orientation.transform(a);
            orientation.transform(b);
            int color = line.color();
            if (contrast && (color == MalletGhost.BORDER || color == PREVIEW)) {
                // Adjacent bands avoid drawing over the fill or relying on translucent sort order.
                band(vertices,pose,a,b,normal,da,db, 2, 1,0xf0181226);
                band(vertices,pose,a,b,normal,da,db,-1,-2,0xf0181226);
                color = color == PREVIEW ? 0xffd5a5ff : 0xf5ffffff;
            }
            band(vertices,pose,a,b,normal,da,db,1,-1,color);
        }
    }

    private static void band(VertexConsumer v, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f normal,
                             float da, float db, float from, float to, int color) {
        stroke(v,pose,a,normal,da*from,color);
        stroke(v,pose,b,normal,db*from,color);
        stroke(v,pose,b,normal,db*to,color);
        stroke(v,pose,a,normal,da*to,color);
    }

    private static void stroke(VertexConsumer v, PoseStack.Pose pose, Vector3f p, Vector3f n, float d, int color) {
        v.addVertex(pose, p.x + n.x*d, p.y + n.y*d, p.z + n.z*d)
                .setColor(color).setUv(.5f, .5f).setLight(0xF000F0);
    }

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
