package gtnhqol.holoinventory.fabric;

import com.mojang.blaze3d.platform.InputConstants;
//#if <=1.21.1
import gtnhqol.holoinventory.client.FluidLook;
import gtnhqol.holoinventory.client.ImmediateDraw;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
//#else
import gtnhqol.holoinventory.HoloInventory;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//#endif
import gtnhqol.holoinventory.Packets;
import gtnhqol.holoinventory.client.HoloClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//#if <=1.20.1
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#endif
import net.minecraft.client.KeyMapping;

/** The Fabric client entry point. */
public final class FabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        //#if <=1.21.1
        HoloClient.key = KeyBindingHelper.registerKeyBinding(new KeyMapping("HoloGlasses", InputConstants.Type.KEYSYM,
                InputConstants.KEY_NUMPAD5, "key.categories.holoinventory"));
        //#elif <=26.2
        KeyMapping.Category category = KeyMapping.Category.register(HoloInventory.id("main"));
        HoloClient.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("HoloGlasses", InputConstants.Type.KEYSYM,
                InputConstants.KEY_NUMPAD5, category));
        //#else
        KeyMapping.Category category = KeyMapping.Category.register(HoloInventory.id("main"));
        HoloClient.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("HoloGlasses",
                InputConstants.Type.KEYBOARD, InputConstants.KEY_NUMPAD5, category));
        //#endif

        //#if >=1.21.1
        ClientPlayNetworking.registerGlobalReceiver(Packets.Message.TYPE,
                (message, context) -> HoloClient.receive(message));
        HoloClient.toServer = request -> {
            if (ClientPlayNetworking.canSend(Packets.Request.TYPE)) ClientPlayNetworking.send(request);
        };
        //#else
        ClientPlayNetworking.registerGlobalReceiver(Packets.DATA, (mc, handler, buf, sender) -> {
            Packets.Message message = Packets.Message.read(buf); // read now: the buffer is released after this call
            mc.execute(() -> HoloClient.receive(message));
        });
        HoloClient.toServer = request -> {
            if (!ClientPlayNetworking.canSend(Packets.REQUEST)) return;
            FriendlyByteBuf buf = PacketByteBufs.create();
            request.write(buf);
            ClientPlayNetworking.send(Packets.REQUEST, buf);
        };
        //#endif

        ClientTickEvents.END_CLIENT_TICK.register(mc -> HoloClient.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(HoloClient::clear));

        //#if <=1.20.1
        WorldRenderEvents.END.register(context ->
                ImmediateDraw.capture(context.matrixStack().last().pose(), context.projectionMatrix()));
        //#elif <=1.21.1
        WorldRenderEvents.END.register(context ->
                ImmediateDraw.capture(context.positionMatrix(), context.projectionMatrix()));
        //#endif
        //#if <=1.21.1
        ImmediateDraw.fluidLook = fluid -> {
            FluidVariant variant = FluidVariant.of(fluid);
            var sprite = FluidVariantRendering.getSprite(variant);
            return sprite == null ? null : new FluidLook(sprite, FluidVariantRendering.getColor(variant));
        };
        //#endif
    }
}
