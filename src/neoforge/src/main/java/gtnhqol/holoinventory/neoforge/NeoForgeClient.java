package gtnhqol.holoinventory.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.Packets;
import gtnhqol.holoinventory.client.HoloClient;
//#if <=1.21.1
import gtnhqol.holoinventory.client.FluidLook;
import gtnhqol.holoinventory.client.ImmediateDraw;
//#endif
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//#if >=26.1.2
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//#else
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.network.PacketDistributor;
//#endif
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

/** The NeoForge client entry point. */
@Mod(value = HoloInventory.MODID, dist = Dist.CLIENT)
public final class NeoForgeClient {

    //#if >=26.1.2
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(HoloInventory.id("main"));
    //#else
    private static final String CATEGORY = "key.categories.holoinventory";
    //#endif

    public NeoForgeClient(IEventBus modBus) {
        //#if >=26.3
        HoloClient.key = new KeyMapping("HoloGlasses", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
                InputConstants.KEY_NUMPAD5, CATEGORY);
        //#else
        HoloClient.key = new KeyMapping("HoloGlasses", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
                InputConstants.KEY_NUMPAD5, CATEGORY);
        //#endif
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            //#if >=26.1.2
            e.registerCategory(CATEGORY);
            //#endif
            e.register(HoloClient.key);
        });

        HoloClient.toServer = request -> {
            var connection = Minecraft.getInstance().getConnection();
            //#if >=26.1.2
            if (connection != null && connection.hasChannel(Packets.Request.TYPE)) {
                ClientPacketDistributor.sendToServer(request);
            }
            //#else
            if (connection != null && connection.hasChannel(Packets.Request.TYPE.id())) {
                PacketDistributor.sendToServer(request);
            }
            //#endif
        };

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> HoloClient.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> HoloClient.clear());
        //#if <=1.21.1
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                ImmediateDraw.capture(e.getModelViewMatrix(), e.getProjectionMatrix());
            }
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre e) ->
                ImmediateDraw.beforeHud(e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        ImmediateDraw.fluidLook = fluid -> {
            IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid);
            return look.getStillTexture() == null ? null : new FluidLook(Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture()), look.getTintColor());
        };
        //#endif
    }
}
