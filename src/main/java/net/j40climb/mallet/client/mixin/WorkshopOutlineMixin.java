package net.j40climb.mallet.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.j40climb.mallet.client.WorkshopOutline;
import net.j40climb.mallet.client.WorkshopTarget;
import net.j40climb.mallet.client.camera.CameraMarkers;
import net.minecraft.client.renderer.LevelRenderer;
//? if >=26.1 {
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The loader highlight callbacks require a vanilla block hit. The outline pass also runs on a miss. */
@Mixin(LevelRenderer.class)
abstract class WorkshopOutlineMixin {
    //? if >=26.3 {
    /*@Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
    private void workshop$outline(PoseStack stack, net.minecraft.client.renderer.SubmitNodeCollector collector,
                                  LevelRenderState state, CallbackInfo ci) {
        CameraMarkers.submit(stack, collector, state.cameraRenderState.pos);
        var lines = WorkshopTarget.renderLines();
        if (lines.isEmpty()) {
            if (WorkshopTarget.suppressVanillaOutline()) ci.cancel();
            return;
        }
        var camera = state.cameraRenderState.pos;
        var faces = WorkshopTarget.faces(camera);
        if (!faces.isEmpty()) collector.submitCustomGeometry(stack, WorkshopOutline.MATERIAL,
                (pose, vertices) -> WorkshopOutline.fill(faces, camera, pose, vertices));
        if (WorkshopOutline.useQuads(lines)) {
            collector.submitCustomGeometry(stack, WorkshopOutline.PREVIEW_QUADS,
                    (pose, vertices) -> WorkshopOutline.shaderPreview(lines, state.cameraRenderState, pose, vertices));
            ci.cancel();
            return;
        }
        collector.submitCustomGeometry(stack, RenderTypes.linesDepthBias(),
                (pose, vertices) -> WorkshopOutline.draw(lines, camera, pose, vertices));
        ci.cancel();
    }
    *///?} else if >=26.1 {
    @Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
    private void workshop$outline(net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers,
                                  PoseStack stack, boolean translucent, LevelRenderState state, CallbackInfo ci) {
        if (!translucent) CameraMarkers.draw(stack, buffers, state.cameraRenderState.pos);
        var lines = WorkshopTarget.renderLines();
        if (lines.isEmpty()) {
            if (WorkshopTarget.suppressVanillaOutline()) ci.cancel();
            return;
        }
        if (!translucent) {
            var camera = state.cameraRenderState.pos;
            var faces = WorkshopTarget.faces(camera);
            if (!faces.isEmpty()) WorkshopOutline.fill(faces, camera, stack.last(), buffers.getBuffer(WorkshopOutline.MATERIAL));
            if (WorkshopOutline.useQuads(lines)) {
                WorkshopOutline.shaderPreview(lines, state.cameraRenderState, stack.last(),
                        buffers.getBuffer(WorkshopOutline.PREVIEW_QUADS));
                ci.cancel();
                return;
            }
            WorkshopOutline.draw(lines, camera, stack.last(), buffers.getBuffer(RenderTypes.lines()));
        }
        ci.cancel();
    }
    //?} else {
    /*@org.spongepowered.asm.mixin.Unique private boolean workshop$replaceOutline;

    // 1.21.1 inlines the outline pass. The second hitResult read starts the block highlight check.
    @Inject(method = "renderLevel", at = @At(value = "FIELD", ordinal = 1,
            target = "Lnet/minecraft/client/Minecraft;hitResult:Lnet/minecraft/world/phys/HitResult;"))
    private void workshop$outline(net.minecraft.client.DeltaTracker delta, boolean renderOutline,
                                  net.minecraft.client.Camera camera, net.minecraft.client.renderer.GameRenderer renderer,
                                  net.minecraft.client.renderer.LightTexture light, org.joml.Matrix4f view,
                                  org.joml.Matrix4f projection, CallbackInfo ci) {
        workshop$replaceOutline = false;
        var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        CameraMarkers.draw(new PoseStack(), buffers, camera.getPosition());
        if (!renderOutline) return;
        var lines = WorkshopTarget.renderLines();
        workshop$replaceOutline = !lines.isEmpty() || WorkshopTarget.suppressVanillaOutline();
        if (lines.isEmpty()) return;
        var pose = new PoseStack().last();
        var faces = WorkshopTarget.faces(camera.getPosition());
        if (!faces.isEmpty()) WorkshopOutline.fill(faces, camera.getPosition(), pose,
                buffers.getBuffer(net.minecraft.client.renderer.RenderType.text(
                        net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)));
        if (WorkshopOutline.SHADERS.getAsBoolean()) {
            WorkshopOutline.shaderPreview(lines, camera.getPosition(), camera.rotation(), projection.m11(), pose,
                    buffers.getBuffer(net.minecraft.client.renderer.RenderType.text(
                            net.minecraft.resources.Identifier.fromNamespaceAndPath("block_and_brush","textures/preview.png"))));
        } else WorkshopOutline.draw(lines, camera.getPosition(), pose, buffers.getBuffer(net.minecraft.client.renderer.RenderType.lines()));
    }

    @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
    private void workshop$skipVanilla(CallbackInfo ci) {
        if (workshop$replaceOutline) ci.cancel();
    }
    *///?}
}
