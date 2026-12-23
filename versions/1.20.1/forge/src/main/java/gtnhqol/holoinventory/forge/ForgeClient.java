package gtnhqol.holoinventory.forge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.holoinventory.client.FluidLook;
import gtnhqol.holoinventory.client.HoloClient;
import gtnhqol.holoinventory.client.ImmediateDraw;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/** The client half of the entry point; only {@link ForgeEntry} calls it, and only on the client. */
final class ForgeClient {

    private ForgeClient() {
    }

    static void init(IEventBus modBus) {
        HoloClient.key = new KeyMapping("HoloGlasses", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
                InputConstants.KEY_NUMPAD5, "key.categories.holoinventory");
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(HoloClient.key));
        HoloClient.toServer = ForgeNet::sendToServer;

        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) HoloClient.tick();
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> HoloClient.clear());
        bus.addListener((RenderLevelStageEvent e) -> {
            // AFTER_LEVEL hands over the projection where the camera's matrix should be, so take an earlier stage
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                ImmediateDraw.capture(e.getPoseStack().last().pose(), e.getProjectionMatrix());
            }
        });
        bus.addListener((RenderGuiEvent.Pre e) -> ImmediateDraw.beforeHud(e.getPartialTick()));
        ImmediateDraw.fluidLook = fluid -> {
            IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid);
            return look.getStillTexture() == null ? null : new FluidLook(Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture()), look.getTintColor());
        };
    }
}
