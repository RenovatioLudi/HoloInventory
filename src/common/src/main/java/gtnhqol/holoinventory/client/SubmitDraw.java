package gtnhqol.holoinventory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import gtnhqol.holoinventory.HoloInventory;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * 26.x: everything is submitted and drawn in two goes, the background first and the rest on top of it, because the game
 * sorts what is submitted together by kind and not by order.
 */
public final class SubmitDraw implements HoloDraw {

    private static final int LIGHT = 0xF000F0;
    private static final int TEXT_COLOR = 0xFFFFFFFF; // GTNH drew with blending off, so its text is solid
    /** The colour of a water bucket. GTNH's water texture was blue to begin with, whatever the biome. */
    private static final int WATER = 0x3F76E4;

    private final PoseStack pose = new PoseStack();
    private final SubmitNodeCollector collector;
    private final Runnable draw;
    private final Map<ItemStack, ItemStackRenderState> states = new IdentityHashMap<>();
    private boolean pending;

    /** @param draw renders what has been submitted to {@code collector} so far. */
    public SubmitDraw(SubmitNodeCollector collector, Runnable draw) {
        this.collector = collector;
        this.draw = draw;
    }

    public void finish() {
        if (pending) draw.run();
        pending = false;
    }

    @Override
    public PoseStack pose() {
        return pose;
    }

    private ItemStackRenderState state(ItemStack stack) {
        return states.computeIfAbsent(stack, s -> {
            Minecraft mc = Minecraft.getInstance();
            ItemStackRenderState state = new ItemStackRenderState();
            mc.getItemModelResolver().updateForTopItem(state, s, ItemDisplayContext.FIXED, mc.level, null, 0);
            return state;
        });
    }

    @Override
    public boolean isBlockModel(ItemStack stack) {
        return state(stack).usesBlockLight();
    }

    @Override
    public void background(float x0, float x1, float y0, float y1, int red, int green, int blue, int alpha) {
        //#if >=26.3
        RenderType seeThrough = RenderTypes.textSeeThrough(HoloInventory.id("textures/white.png"));
        //#else
        RenderType seeThrough = RenderTypes.textBackgroundSeeThrough();
        //#endif
        collector.submitCustomGeometry(pose, seeThrough, (last, out) -> {
            float[][] corners = { { x0, y1 }, { x1, y1 }, { x1, y0 }, { x0, y0 } };
            // both windings: only the one facing the camera survives culling
            for (int i = 0; i < 8; i++) {
                float[] c = corners[i < 4 ? i : 7 - i];
                //#if >=26.3
                out.addVertex(last, c[0], c[1], 0).setColor(red, green, blue, alpha).setUv(0, 0).setLight(LIGHT);
                //#else
                out.addVertex(last, c[0], c[1], 0).setColor(red, green, blue, alpha).setLight(LIGHT);
                //#endif
            }
        });
        draw.run();
    }

    @Override
    public void item(ItemStack stack) {
        state(stack).submit(pose, collector, LIGHT, OverlayTexture.NO_OVERLAY, 0);
        pending = true;
    }

    @Override
    public void fluid(Fluid fluid) {
        if (fluid == Fluids.EMPTY) return;
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet()
                .get(fluid.defaultFluidState());
        BlockState block = fluid.defaultFluidState().createLegacyBlock();
        int color = fluid == Fluids.WATER ? WATER
                : model.tintSource() == null ? 0xFFFFFF : model.tintSource().color(block);
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS),
                (last, out) -> FluidBox.emit(model.stillMaterial().sprite(), (x, y, z, u, v, nx, ny, nz) ->
                        out.addVertex(last, x, y, z).setColor(r, g, b, 255).setUv(u, v)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(last, nx, ny, nz)));
        pending = true;
    }

    @Override
    public int textWidth(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    @Override
    public void text(String text, float x, float y) {
        collector.order(1).submitText(pose, x, y, Component.literal(text).getVisualOrderText(), true,
                Font.DisplayMode.SEE_THROUGH, LIGHT, TEXT_COLOR, 0, 0);
        pending = true;
    }
}
