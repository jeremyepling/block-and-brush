package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=26.1 {
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.j40climb.mallet.client.mixin.WheelGuiAccessor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
//? if <26.3 {
import com.mojang.blaze3d.pipeline.RenderPipeline;
//?} else if <26.4 {
/*import com.mojang.renderpearl.api.pipeline.RenderPipeline;
*///?}
//? if <26.4 {
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*import net.minecraft.client.gui.GuiPipeline;
*///?}

record WheelSector(WheelMesh mesh, Matrix3x2f pose, ScreenRectangle bounds) implements GuiElementRenderState {
    //? if <26.4 {
    @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
    //?} else {
    /*@Override public GuiPipeline pipeline() { return GuiPipeline.DEFAULT; }
    *///?}
    @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
    @Override public ScreenRectangle scissorArea() { return null; }

    @Override
    public void buildVertices(VertexConsumer out) {
        mesh.emit((x, y, color) -> out.addVertexWith2DPose(pose, x, y).setColor(color));
    }
//?} else {
/*final class WheelSector {
*///?}
    static void draw(GuiGraphicsExtractor g, RadialWedge wedge, int face, int rim, double scale) {
        var mesh = new WheelMesh(wedge, face, rim, scale);
        //? if >=26.1 {
        var pose = new Matrix3x2f(g.pose());
        int r = wedge.outer() + 1;
        var bounds = new ScreenRectangle(wedge.cx() - r, wedge.cy() - r, 2 * r, 2 * r).transformMaxBounds(pose);
        ((WheelGuiAccessor) (Object) g).workshop$guiRenderState().addGuiElement(new WheelSector(mesh, pose, bounds));
        //?} else {
        /*var pose = g.pose().last().pose();
        var out = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        mesh.emit((x, y, color) -> out.addVertex(pose, x, y, 0).setColor(color));
        g.flush();
        *///?}
    }
}
