package gtnhqol.holoinventory.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** The corners of a flat picture one wide and 1/16 thick: two faces and four edges, like a flat item. */
final class FluidBox {

    interface Corner {
        void at(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    private static final float H = 0.5f;
    private static final float T = 0.03125f;

    private FluidBox() {
    }

    static void emit(TextureAtlasSprite sprite, Corner c) {
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        float pu = (u1 - u0) / 16, pv = (v1 - v0) / 16;
        // front and back
        c.at(-H, -H, T, u0, v1, 0, 0, 1);
        c.at(H, -H, T, u1, v1, 0, 0, 1);
        c.at(H, H, T, u1, v0, 0, 0, 1);
        c.at(-H, H, T, u0, v0, 0, 0, 1);
        c.at(H, -H, -T, u1, v1, 0, 0, -1);
        c.at(-H, -H, -T, u0, v1, 0, 0, -1);
        c.at(-H, H, -T, u0, v0, 0, 0, -1);
        c.at(H, H, -T, u1, v0, 0, 0, -1);
        // left, right, top and bottom take the picture's outer pixels
        c.at(-H, -H, -T, u0, v1, -1, 0, 0);
        c.at(-H, -H, T, u0 + pu, v1, -1, 0, 0);
        c.at(-H, H, T, u0 + pu, v0, -1, 0, 0);
        c.at(-H, H, -T, u0, v0, -1, 0, 0);
        c.at(H, -H, T, u1 - pu, v1, 1, 0, 0);
        c.at(H, -H, -T, u1, v1, 1, 0, 0);
        c.at(H, H, -T, u1, v0, 1, 0, 0);
        c.at(H, H, T, u1 - pu, v0, 1, 0, 0);
        c.at(-H, H, T, u0, v0 + pv, 0, 1, 0);
        c.at(H, H, T, u1, v0 + pv, 0, 1, 0);
        c.at(H, H, -T, u1, v0, 0, 1, 0);
        c.at(-H, H, -T, u0, v0, 0, 1, 0);
        c.at(-H, -H, -T, u0, v1, 0, -1, 0);
        c.at(H, -H, -T, u1, v1, 0, -1, 0);
        c.at(H, -H, T, u1, v1 - pv, 0, -1, 0);
        c.at(-H, -H, T, u0, v1 - pv, 0, -1, 0);
    }
}
