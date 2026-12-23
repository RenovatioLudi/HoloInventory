package gtnhqol.holoinventory.neoforge;

import gtnhqol.holoinventory.HoloCommand;
import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.HoloServer;
import gtnhqol.holoinventory.Packets;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The entry point on both sides. The packets are optional: a client or a server without the mod can still connect,
 * and nothing is sent to a side that lacks them.
 */
@Mod(HoloInventory.MODID)
public final class NeoForgeEntry {

    public NeoForgeEntry(IEventBus modBus) {
        HoloInventory.init(FMLPaths.CONFIGDIR.get());
        HoloInventory.storage = new NeoForgeStorage();
        HoloInventory.hasMod = player ->
                //#if >=26.1.2
                player.connection.hasChannel(Packets.Message.TYPE);
                //#else
                player.connection.hasChannel(Packets.Message.TYPE.id());
                //#endif
        HoloInventory.toPlayer = (player, message) -> {
            if (HoloInventory.hasMod.test(player)) PacketDistributor.sendToPlayer(player, message);
        };
        modBus.addListener(NeoForgeEntry::registerPayloads);

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> HoloServer.tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> HoloServer.stop());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> HoloCommand.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (HoloServer.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getPos())) e.setCanceled(true);
        });
            //#if <=1.21.1
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteractSpecific e) -> {
            if (HoloServer.useEntity(e.getEntity(), e.getLevel(), e.getHand(), e.getTarget())) e.setCanceled(true);
        });
            //#endif
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (HoloServer.useEntity(e.getEntity(), e.getLevel(), e.getHand(), e.getTarget())) e.setCanceled(true);
        });
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(Packets.Message.TYPE, Packets.Message.CODEC,
                (message, context) -> ClientHandlers.receive(message));
        registrar.playToServer(Packets.Request.TYPE, Packets.Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) HoloServer.request(player, request.entity());
        });
    }
}
