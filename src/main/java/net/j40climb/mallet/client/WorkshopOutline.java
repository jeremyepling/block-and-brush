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

/** Draw the dark border first, then a narrow cyan stroke against either light or dark terrain. */
public final class WorkshopOutline {
    private static final float BORDER_SCALE = 2.2F;

    //? if <26.1 {
    /*// Legacy lines specify width per render type instead of per vertex.
    public static final RenderType BORDER = new RenderType("workshop_border", DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES, 1536, false, false, () -> {
                RenderType.lines().setupRenderState();
                RenderSystem.lineWidth(RenderSystem.getShaderLineWidth() * BORDER_SCALE);
            }, () -> RenderType.lines().clearRenderState()) {};
    *///?}

    public static void draw(List<WorkshopTarget.Line> lines, Vec3 camera, PoseStack.Pose pose,
                            VertexConsumer vertices, boolean border) {
        int color = border ? 0xFF000000 : 0xFF26F2FF;
        float width = border ? BORDER_SCALE : 1.0F;
        //? if >=26.1 {
        width *= net.minecraft.client.Minecraft.getInstance().getWindow().getAppropriateLineWidth();
        //?}
        var normal = new Vector3f();
        for (var line : lines) {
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
