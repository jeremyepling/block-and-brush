package net.j40climb.mallet.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? if <26.1 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
*///?}
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/** Keep a dark border around the colored stroke against both light and dark terrain. */
public final class WorkshopOutline {
    // Match Hammer's charge bar without requiring Hammer to be installed.
    static final int PREVIEW = 0xFFAC72ED;
    private static final float STROKE_SCALE = 1.0F;
    private static final float BORDER_SCALE = STROKE_SCALE + 1.0F;
    // Corners indexed by their x, y, z bits. Wind outward around each face.
    private static final int[] DOWN = {0,4,5,1}, UP = {2,3,7,6}, NORTH = {0,2,6,4},
            SOUTH = {1,5,7,3}, WEST = {0,1,3,2}, EAST = {4,6,7,5};

    public static void fill(List<MalletGhost.Face> faces, Vec3 camera, PoseStack.Pose pose, VertexConsumer vertices) {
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
            for (int i : corners) {
                vertices.addVertex(pose, (float)(x + (i >> 2)), (float)(y + (i >> 1 & 1)), (float)(z + (i & 1)))
                        .setColor(face.color());
            }
        }
    }

    //? if <26.1 {
    /*// Legacy lines specify width per render type instead of per vertex.
    public static final RenderType BORDER = lines("workshop_border", BORDER_SCALE);
    public static final RenderType STROKE = lines("workshop_stroke", STROKE_SCALE);

    private static RenderType lines(String name, float scale) {
        return new RenderType(name, DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536,
                false, false, () -> {
                    RenderType.lines().setupRenderState();
                    RenderSystem.lineWidth(RenderSystem.getShaderLineWidth() * scale);
                }, () -> RenderType.lines().clearRenderState()) {};
    }
    *///?}

    public static void draw(List<WorkshopTarget.Line> lines, Vec3 camera, PoseStack.Pose pose,
                            VertexConsumer vertices, boolean border) {
        float width = border ? BORDER_SCALE : STROKE_SCALE;
        //? if >=26.1 {
        width *= net.minecraft.client.Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        //?}
        var normal = new Vector3f();
        for (var line : lines) {
            int color = border ? 0xFF000000 : line.color();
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
