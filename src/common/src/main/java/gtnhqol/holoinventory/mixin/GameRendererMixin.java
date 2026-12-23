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
import net.minecraft.world.level.CardinalLighting;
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
    /** Set until the depth buffer has been cleared for this frame's hologram. */
    @Unique private boolean holoinventory$clearDepth;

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
            holoinventory$clearDepth = true;
            // GTNH lit items the same way in every dimension; the Nether's level lights differ, so swap them for this
            //#if >=26.2
            mc.gameRenderer.lighting().updateLevel(CardinalLighting.Type.DEFAULT);
            mc.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
            SubmitDraw draw = new SubmitDraw(handAndScreenSubmitNodeStorage, this::holoinventory$flush);
            //#else
            mc.gameRenderer.getLighting().updateLevel(CardinalLighting.Type.DEFAULT);
            mc.gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
            SubmitDraw draw = new SubmitDraw(mc.gameRenderer.getSubmitNodeStorage(), this::holoinventory$flush);
            //#endif
            HoloClient.render(draw, mainCamera, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            draw.finish();
        } finally {
            if (mc.level != null) {
                //#if >=26.2
                mc.gameRenderer.lighting().updateLevel(mc.level.dimensionType().cardinalLightType());
                //#else
                mc.gameRenderer.getLighting().updateLevel(mc.level.dimensionType().cardinalLightType());
                //#endif
            }
            modelView.popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    /** Renders what has been submitted so far. */
    @Unique
    private void holoinventory$flush() {
        // cleared only when there is something to draw, and only once, so the hologram lands over the world and hand
        if (holoinventory$clearDepth) {
            holoinventory$clearDepth = false;
            //#if >=26.2
            RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(mainRenderTarget.getDepthTexture(), 0.0);
            //#else
            RenderSystem.getDevice().createCommandEncoder()
                    .clearDepthTexture(Minecraft.getInstance().getMainRenderTarget().getDepthTexture(), 1.0);
            //#endif
        }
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
