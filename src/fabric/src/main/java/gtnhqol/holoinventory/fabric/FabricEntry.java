package gtnhqol.holoinventory.fabric;

import gtnhqol.holoinventory.HoloCommand;
import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.HoloServer;
import gtnhqol.holoinventory.Packets;
import net.fabricmc.api.ModInitializer;
//#if <=1.20.1
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
//#else
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//#endif
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.InteractionResult;

/**
 * The entry point on both sides. The packets are optional: a server without the mod never gets a request and a
 * client without it gets nothing.
 */
public final class FabricEntry implements ModInitializer {

    @Override
    public void onInitialize() {
        HoloInventory.init(FabricLoader.getInstance().getConfigDir());
        HoloInventory.storage = new FabricStorage();

        //#if >=26.1.2
        PayloadTypeRegistry.clientboundPlay().register(Packets.Message.TYPE, Packets.Message.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Packets.Request.TYPE, Packets.Request.CODEC);
        //#elif >=1.21.1
        PayloadTypeRegistry.playS2C().register(Packets.Message.TYPE, Packets.Message.CODEC);
        PayloadTypeRegistry.playC2S().register(Packets.Request.TYPE, Packets.Request.CODEC);
        //#endif

        //#if >=1.21.1
        ServerPlayNetworking.registerGlobalReceiver(Packets.Request.TYPE,
                (request, context) -> HoloServer.request(context.player(), request.entity()));
        HoloInventory.hasMod = player -> ServerPlayNetworking.canSend(player, Packets.Message.TYPE);
        HoloInventory.toPlayer = (player, message) -> {
            if (HoloInventory.hasMod.test(player)) ServerPlayNetworking.send(player, message);
        };
        //#else
        ServerPlayNetworking.registerGlobalReceiver(Packets.REQUEST, (server, player, handler, buf, sender) -> {
            Packets.Request request = Packets.Request.read(buf); // read now: the buffer is released after this call
            server.execute(() -> HoloServer.request(player, request.entity()));
        });
        HoloInventory.hasMod = player -> ServerPlayNetworking.canSend(player, Packets.DATA);
        HoloInventory.toPlayer = (player, message) -> {
            if (!HoloInventory.hasMod.test(player)) return;
            FriendlyByteBuf buf = PacketByteBufs.create();
            message.write(buf);
            ServerPlayNetworking.send(player, Packets.DATA, buf);
        };
        //#endif

        ServerTickEvents.END_SERVER_TICK.register(HoloServer::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> HoloServer.stop());
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                HoloCommand.register(dispatcher));
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                HoloServer.useBlock(player, level, hand, hit.getBlockPos())
                        ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                HoloServer.useEntity(player, level, hand, entity) ? InteractionResult.FAIL : InteractionResult.PASS);
    }
}
