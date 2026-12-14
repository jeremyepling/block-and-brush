// Adapted from Building Wands under the Apache License 2.0. See WANDS-NOTICE.txt.
package net.j40climb.mallet.client.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.ToolItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Local geometry only. The pending pin uses slot zero and a copper pennant. */
public final class CameraMarkers {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID,
            "textures/entity/architects_camera.png");
    private static final int[] FLAGS = {0xffffad79, 0xfff0cd83, 0xff56f7e8, 0xffac72ed, 0xfffff8dd, 0xfff16942, 0xff84c26d};
    private static final int[][] FACES = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
    private static final int[][] NORMALS = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    private static final int WOOD = 0, BRASS = 1, BELLOWS = 2, GLASS = 3, CANVAS = 4, ROPE = 5, FLAG = 6;
    private static final int WHITE = 0xffffffff;

    private CameraMarkers() {}

    public static double groundY(Vec3 point) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return Double.NaN;
        var hit = game.level.clip(new ClipContext(point, point.add(0, -2.4, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, game.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().y : Double.NaN;
    }

    // Resolve the world, light and support while extracting the frame, before deferred rendering.
    private record Marker(CameraBook.View view, int light, float height) {}

    private static List<Marker> visible(Vec3 eye) {
        var views = ArchitectsCamera.markers();
        var level = Minecraft.getInstance().level;
        if (views.isEmpty() || level == null) return List.of();
        var markers = new ArrayList<Marker>();
        for (var view : views) {
            var point = view.pose().position();
            var pos = BlockPos.containing(point);
            double distance = eye.distanceToSqr(point);
            if (distance > 96 * 96 || distance < 1.4 || !level.hasChunkAt(pos)) continue;
            //? if >=26.3 {
            /*int light = net.minecraft.util.LightCoordsUtil.getLightCoords(level, pos);
            *///?} else if >=26.1 {
            int light = net.minecraft.client.renderer.LevelRenderer.getLightCoords(level, pos);
            //?} else {
            /*int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
            *///?}
            double floor = view.grounded() ? groundY(point) : Double.NaN;
            float height = Double.isFinite(floor) ? Math.clamp((float) (point.y - .13 - floor), .24f, 2.3f) : 1;
            markers.add(new Marker(view, light, height));
        }
        return markers;
    }

    //? if >=26.3 {
    /*public static void submit(PoseStack stack, net.minecraft.client.renderer.SubmitNodeCollector collector, Vec3 eye) {
        var markers = visible(eye);
        if (markers.isEmpty()) return;
        collector.submitCustomGeometry(stack, net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(TEXTURE),
                (pose, vertices) -> {
                    var matrices = new PoseStack();
                    matrices.last().set(pose);
                    draw(markers, matrices, vertices, eye);
                });
    }
    *///?} else {
    public static void draw(PoseStack stack, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, Vec3 eye) {
        var markers = visible(eye);
        if (markers.isEmpty()) return;
        //? if >=26.1 {
        var layer = net.minecraft.client.renderer.rendertype.RenderTypes.entityCutout(TEXTURE);
        //?} else {
        /*var layer = net.minecraft.client.renderer.RenderType.entityCutout(TEXTURE);
        *///?}
        draw(markers, stack, buffers.getBuffer(layer), eye);
        buffers.endBatch(layer);
    }
    //?}

    private static void rotate(PoseStack stack, Quaternionf rotation) {
        //? if >=26.3 {
        /*stack.rotate(rotation);
        *///?} else {
        stack.mulPose(rotation);
        //?}
    }

    private static void draw(List<Marker> markers, PoseStack stack, VertexConsumer out, Vec3 eye) {
        float wave = (float) Math.sin((System.nanoTime() % 4_000_000_000L) * Math.PI / 2_000_000_000L);
        for (var marker : markers) {
            var view = marker.view();
            var pose = view.pose();
            stack.pushPose();
            stack.translate(pose.x() - eye.x, pose.y() - eye.y - .13, pose.z() - eye.z);
            rotate(stack, Axis.YP.rotationDegrees(-pose.yaw()));
            if (view.grounded()) {
                tripod(stack, out, marker.light(), marker.height());
            } else {
                stack.translate(0, wave * .09, 0);
                rotate(stack, Axis.ZP.rotationDegrees(wave * 5));
                balloon(stack, out, marker.light());
            }
            rotate(stack, Axis.XP.rotationDegrees(pose.pitch()));
            camera(stack, out, marker.light(), FLAGS[view.id()]);
            stack.popPose();
        }
    }

    private static void camera(PoseStack m, VertexConsumer out, int light, int flag) {
        box(m, out, -.25f, -.18f, -.18f, .25f, .18f, -.06f, WOOD, WHITE, light);
        box(m, out, -.22f, -.14f, -.06f, .22f, .14f, .16f, BELLOWS, WHITE, light);
        for (int i = 0; i < 4; i++) {
            float z = i * .055f - .048f;
            box(m, out, -.24f, -.16f, z, .24f, .16f, z + .025f, BELLOWS, 0xffb6857b, light);
        }
        box(m, out, -.24f, -.17f, .16f, .24f, .17f, .22f, WOOD, WHITE, light);
        box(m, out, -.126f, -.118f, .22f, .126f, .118f, .32f, BRASS, WHITE, light);
        box(m, out, -.156f, -.146f, .29f, .156f, .146f, .34f, BRASS, WHITE, light);
        box(m, out, -.108f, -.10f, .34f, .108f, .10f, .348f, GLASS, WHITE, light);
        box(m, out, -.235f, .12f, .218f, -.17f, .166f, .229f, BRASS, WHITE, light);
        box(m, out, .17f, -.166f, .218f, .235f, -.12f, .229f, BRASS, WHITE, light);
        rod(m, out, new Vector3f(.23f, .08f, -.12f), new Vector3f(.35f, .28f, -.12f), .013f, WOOD, light);
        box(m, out, .34f, .17f, -.135f, .54f, .29f, -.1f, FLAG, flag, light);
    }

    private static void tripod(PoseStack m, VertexConsumer out, int light, float height) {
        box(m, out, -.21f, -.23f, -.17f, .21f, -.17f, .19f, WOOD, WHITE, light);
        float spread = Math.min(.48f, height * .55f);
        for (int i = 0; i < 3; i++) {
            double angle = i * Math.TAU / 3;
            float dx = (float) Math.sin(angle), dz = (float) Math.cos(angle);
            rod(m, out, new Vector3f(dx * .11f, -.20f, dz * .11f),
                    new Vector3f(dx * spread, -Math.max(.24f, height), dz * spread), .035f, WOOD, light);
        }
        box(m, out, -.12f, -.27f, -.12f, .12f, -.23f, .12f, BRASS, WHITE, light);
    }

    private static void balloon(PoseStack m, VertexConsumer out, int light) {
        box(m, out, -.34f, .59f, -.29f, .34f, 1.06f, .29f, CANVAS, WHITE, light);
        box(m, out, -.27f, 1.06f, -.22f, .27f, 1.15f, .22f, CANVAS, WHITE, light);
        box(m, out, -.24f, .47f, -.2f, .24f, .59f, .2f, CANVAS, 0xffd5ba92, light);
        for (int x : new int[]{-1, 1}) {
            for (int z : new int[]{-1, 1}) {
                rod(m, out, new Vector3f(x * .23f, .13f, z * .16f), new Vector3f(x * .29f, .64f, z * .24f),
                        .012f, ROPE, light);
            }
        }
    }

    private static void rod(PoseStack m, VertexConsumer out, Vector3f from, Vector3f to, float r, int tile, int light) {
        Vector3f axis = new Vector3f(to).sub(from);
        float length = axis.length();
        m.pushPose();
        m.translate(from.x, from.y, from.z);
        rotate(m, new Quaternionf().rotationTo(0, 1, 0, axis.x / length, axis.y / length, axis.z / length));
        box(m, out, -r, 0, -r, r, length, r, tile, WHITE, light);
        m.popPose();
    }

    private static void box(PoseStack m, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1,
                            int tile, int color, int light) {
        float[][] p = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
                {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        var transform = m.last();
        for (int face = 0; face < FACES.length; face++) {
            int[] n = NORMALS[face];
            for (int index = 3; index >= 0; index--) {
                var v = p[FACES[face][index]];
                float u = (tile * 16 + ((index == 1 || index == 2) ? 15.5f : .5f)) / 128;
                float t = (index < 2 ? 15.5f : .5f) / 16;
                out.addVertex(transform, v[0], v[1], v[2]).setColor(color).setUv(u, t)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(transform, n[0], n[1], n[2]);
            }
        }
    }
}
