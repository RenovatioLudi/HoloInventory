package gtnhqol.holoinventory.fabric.mixin;

import gtnhqol.holoinventory.client.ImmediateDraw;
//#if >=1.21.1
import net.minecraft.client.DeltaTracker;
//#endif
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the hologram just before the HUD, as Forge's and NeoForge's "before the HUD" events do. */
@Mixin(Gui.class)
public abstract class GuiMixin {

    @Inject(method = "render", at = @At("HEAD"))
    //#if <=1.20.1
    private void holoinventory$beforeHud(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        ImmediateDraw.beforeHud(partialTick);
    }
    //#else
    private void holoinventory$beforeHud(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        ImmediateDraw.beforeHud(delta.getGameTimeDeltaPartialTick(false));
    }
    //#endif
}
