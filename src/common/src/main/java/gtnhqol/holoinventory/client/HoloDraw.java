package gtnhqol.holoinventory.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * What the hologram needs from the game's renderer. The pose stack starts at the camera, in world directions.
 * Implemented once for immediate drawing (up to 1.21.1) and once for submitted drawing (26.x).
 */
public interface HoloDraw {

    PoseStack pose();

    /** True when the item is drawn as a solid model, like a block, and not as a flat picture. */
    boolean isBlockModel(ItemStack stack);

    /** A rectangle in the pose's z = 0 plane, behind everything else and through walls. */
    void background(float x0, float x1, float y0, float y1, int red, int green, int blue, int alpha);

    /** The item as in an item frame (the "fixed" display transform), centred on the pose, at full brightness. */
    void item(ItemStack stack);

    /** The fluid's still texture as a flat picture one wide and 1/16 thick, centred on the pose. */
    void fluid(Fluid fluid);

    int textWidth(String text);

    /** Text with a shadow, translucent white, over everything already drawn. */
    void text(String text, float x, float y);
}
