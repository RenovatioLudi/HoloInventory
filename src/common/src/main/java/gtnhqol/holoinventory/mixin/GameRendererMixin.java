package gtnhqol.holoinventory.mixin;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
//#if >=26.3
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
//#else
import com.mojang.blaze3d.buffers.GpuBufferSlice;
//#endif
//#if >=26.2
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.SubmitNodeStorage;
//#endif
//#if >=26.4
import net.minecraft.client.renderer.RenderPassLayouts;
//#elif >=26.3
import java.util.Optional;
import java.util.OptionalDouble;
//#endif
import com.mojang.blaze3d.systems.RenderSystem;
import gtnhqol.holoinventory.client.HoloClient;
import gtnhqol.holoinventory.client.SubmitDraw;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.GameRenderState;
import org.joml.Matrix4fStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the hologram after the world and the hand, with the world's own projection and a clear depth buffer, which puts
 * it over both and under the HUD, as in GTNH.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Shadow @Final private FeatureRenderDispatcher featureRenderDispatcher;
    @Shadow @Final private GameRenderState gameRenderState;
    @Shadow @Final private Camera mainCamera;
    //#if >=26.2
    @Shadow @Final private RenderTarget mainRenderTarget;
    @Shadow @Final private SubmitNodeStorage handAndScreenSubmitNodeStorage;
    //#endif

    @Unique private GpuBufferSlice holoinventory$projection;

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            //#if >=26.3
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/ProjectionType;)V"))
            //#else
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/ProjectionType;)V"))
            //#endif
    private void holoinventory$keepProjection(CallbackInfo ci) {
        holoinventory$projection = RenderSystem.getProjectionMatrixBuffer();
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void holoinventory$draw(CallbackInfo ci) {
        GpuBufferSlice projection = holoinventory$projection;
        holoinventory$projection = null;
        if (projection == null) return;
        Minecraft mc = Minecraft.getInstance();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        modelView.mul(gameRenderState.levelRenderState.cameraRenderState.viewRotationMatrix);
        try {
            //#if >=26.2
            RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(mainRenderTarget.getDepthTexture(), 0.0);
            mc.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
            SubmitDraw draw = new SubmitDraw(handAndScreenSubmitNodeStorage, this::holoinventory$flush);
            //#else
            RenderSystem.getDevice().createCommandEncoder()
                    .clearDepthTexture(mc.getMainRenderTarget().getDepthTexture(), 1.0);
            mc.gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
            SubmitDraw draw = new SubmitDraw(mc.gameRenderer.getSubmitNodeStorage(), this::holoinventory$flush);
            //#endif
            HoloClient.render(draw, mainCamera, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            draw.finish();
        } finally {
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    /** Renders what has been submitted so far. */
    @Unique
    private void holoinventory$flush() {
        //#if >=26.4
        try (FeatureRenderDispatcher.PreparedFrame frame =
                featureRenderDispatcher.prepareFrame(handAndScreenSubmitNodeStorage)) {
            if (frame.isEmpty()) return;
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HoloInventory",
                    RenderPassLayouts.COLOR_DEPTH, mainRenderTarget.getColorTextureView(),
                    mainRenderTarget.getDepthTextureView())) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        }
        //#elif >=26.3
        try (FeatureRenderDispatcher.PreparedFrame frame =
                featureRenderDispatcher.prepareFrame(handAndScreenSubmitNodeStorage)) {
            if (frame.isEmpty()) return;
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "HoloInventory",
                    mainRenderTarget.getColorTextureView(), Optional.empty(),
                    mainRenderTarget.getDepthTextureView(), OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        }
        //#elif >=26.2
        featureRenderDispatcher.renderAllFeatures(handAndScreenSubmitNodeStorage);
        //#else
        featureRenderDispatcher.renderAllFeatures();
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        //#endif
    }
}
