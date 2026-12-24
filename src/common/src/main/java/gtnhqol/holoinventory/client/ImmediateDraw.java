package gtnhqol.holoinventory.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
//#if <=1.20.1
import org.joml.Matrix3f;
//#else
import org.joml.Matrix4fStack;
//#endif
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Up to 1.21.1: drawn right away, in the HUD pass before the HUD (where GTNH drew it: over the world and the hand, under
 * the HUD), with the matrices the world was drawn with.
 */
public final class ImmediateDraw implements HoloDraw {

    /** The still texture and tint of a fluid, from the loader's fluid API. Set by the loader code. */
    public static Function<Fluid, FluidLook> fluidLook = fluid -> null;

    private static final int LIGHT = 0xF000F0;
    private static final int TEXT_COLOR = 0xAAFFFFFF; // GTNH's colour; see-through there, as its Angelica renderer blends text

    /** Quads in the order they were made. */
    private static final VertexSorting AS_DRAWN = points -> {
        int[] order = new int[points.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        return order;
    };

    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static boolean captured;

    private record Line(Matrix4f pose, String text, float x, float y) {
    }

    private final PoseStack pose = new PoseStack();
    private final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
    private final List<Line> lines = new ArrayList<>();

    private ImmediateDraw() {
    }

    /** Called while the world is drawn: remembers the camera's matrices for the HUD pass of the same frame. */
    public static void capture(Matrix4f view, Matrix4f projection) {
        VIEW.set(view);
        PROJECTION.set(projection);
        captured = true;
    }

    /** Called just before the HUD is drawn. */
    public static void beforeHud(float partialTick) {
        if (!captured) return;
        captured = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(PROJECTION, VertexSorting.DISTANCE_TO_ORIGIN);
        ImmediateDraw draw = new ImmediateDraw();
        //#if <=1.20.1
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        RenderSystem.applyModelViewMatrix();
        draw.pose.last().pose().mul(VIEW);
        draw.pose.last().normal().mul(new Matrix3f(VIEW));
        // the normals are in the hologram's own space (see face), so the lights are not turned into the view
        Lighting.setupLevel(new Matrix4f());
        //#else
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        modelView.mul(VIEW);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupLevel();
        //#endif
        try {
            HoloClient.render(draw, mc.gameRenderer.getMainCamera(), partialTick);
            draw.finish();
        } finally {
            //#if <=1.20.1
            modelView.popPose();
            //#else
            modelView.popMatrix();
            //#endif
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            Lighting.setupFor3DItems();
        }
    }

    private void finish() {
        buffers.endBatch();
        // sorted by distance, as the game does it, a shadow can land on top of its own letter
        RenderSystem.setProjectionMatrix(PROJECTION, AS_DRAWN);
        Font font = Minecraft.getInstance().font;
        for (Line line : lines) {
            font.drawInBatch(line.text(), line.x(), line.y(), TEXT_COLOR, true, line.pose(), buffers,
                    Font.DisplayMode.SEE_THROUGH, 0, LIGHT);
        }
        buffers.endBatch();
        lines.clear();
    }

    @Override
    public PoseStack pose() {
        return pose;
    }

    @Override
    public void face(double x, double y, double z, Quaternionf yaw, Quaternionf pitch) {
        pose.translate(x, y, z);
        pose.mulPose(yaw);
        pose.mulPose(pitch);
        // normals stay in the hologram's own space, so the lights turn with it
        pose.last().normal().identity();
    }

    @Override
    public boolean isBlockModel(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        // these two swap to a flat model when shown like this, which the model lookup does not tell
        if (stack.is(Items.TRIDENT) || stack.is(Items.SPYGLASS)) return false;
        return mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0).isGui3d();
    }

    @Override
    public void background(float x0, float x1, float y0, float y1, int red, int green, int blue, int alpha) {
        RenderType type = RenderType.textBackgroundSeeThrough();
        VertexConsumer out = buffers.getBuffer(type);
        float[][] corners = { { x0, y1 }, { x1, y1 }, { x1, y0 }, { x0, y0 } };
        // both windings: only the one facing the camera survives culling
        for (int i = 0; i < 8; i++) {
            float[] c = corners[i < 4 ? i : 7 - i];
            //#if <=1.20.1
            out.vertex(pose.last().pose(), c[0], c[1], 0).color(red, green, blue, alpha).uv2(LIGHT).endVertex();
            //#else
            out.addVertex(pose.last().pose(), c[0], c[1], 0).setColor(red, green, blue, alpha).setLight(LIGHT);
            //#endif
        }
        buffers.endBatch(type);
    }

    @Override
    public void item(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        // with Fabulous graphics, translucent items go to a layer the game has already put on screen by now
        MultiBufferSource onScreen = type -> buffers.getBuffer(
                type == Sheets.translucentItemSheet() ? Sheets.translucentCullBlockSheet()
                        : type == RenderType.glintTranslucent() ? RenderType.glint() : type);
        // with the player, so clocks and compasses show what they would in hand
        mc.getItemRenderer().renderStatic(mc.player, stack, ItemDisplayContext.FIXED, false, pose, onScreen, mc.level,
                LIGHT, OverlayTexture.NO_OVERLAY, 0);
    }

    @Override
    public void fluid(Fluid fluid) {
        FluidLook look = fluidLook.apply(fluid);
        if (look == null || look.sprite() == null) return;
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        int r = look.color() >> 16 & 255, g = look.color() >> 8 & 255, b = look.color() & 255;
        PoseStack.Pose last = pose.last();
        FluidBox.emit(look.sprite(), (x, y, z, u, v, nx, ny, nz) -> {
            //#if <=1.20.1
            out.vertex(last.pose(), x, y, z).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LIGHT).normal(last.normal(), nx, ny, nz).endVertex();
            //#else
            out.addVertex(last, x, y, z).setColor(r, g, b, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(LIGHT).setNormal(last, nx, ny, nz);
            //#endif
        });
    }

    @Override
    public int textWidth(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public void text(String text, float x, float y) {
        lines.add(new Line(new Matrix4f(pose.last().pose()), text, x, y));
    }
}
