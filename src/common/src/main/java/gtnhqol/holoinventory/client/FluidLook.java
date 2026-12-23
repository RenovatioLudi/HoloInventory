package gtnhqol.holoinventory.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** A fluid's still texture and its tint (0xRRGGBB). */
public record FluidLook(TextureAtlasSprite sprite, int color) {
}
