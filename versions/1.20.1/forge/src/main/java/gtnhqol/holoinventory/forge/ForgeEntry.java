package gtnhqol.holoinventory.forge;

import gtnhqol.holoinventory.HoloCommand;
import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.HoloServer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * The Forge 1.20.1 entry point on both sides. The packets are optional: a client or a server without the mod can
 * still connect, and nothing is sent to a side that lacks them.
 */
@Mod(HoloInventory.MODID)
public final class ForgeEntry {

    public ForgeEntry() {
        // a server without the mod does not turn the client away, and the other way round
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
                        (remote, isServer) -> true));

        HoloInventory.init(FMLPaths.CONFIGDIR.get());
        HoloInventory.storage = new ForgeStorage();
        HoloInventory.reach = player -> player.getBlockReach();
        ForgeNet.register();

        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) HoloServer.tick(e.getServer());
        });
        bus.addListener((ServerStoppedEvent e) -> HoloServer.stop());
        bus.addListener((RegisterCommandsEvent e) -> HoloCommand.register(e.getDispatcher()));
        bus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (HoloServer.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getPos())) e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.EntityInteractSpecific e) -> {
            if (HoloServer.useEntity(e.getEntity(), e.getLevel(), e.getHand(), e.getTarget())) e.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (HoloServer.useEntity(e.getEntity(), e.getLevel(), e.getHand(), e.getTarget())) e.setCanceled(true);
        });

        // the client half is a class of its own so a dedicated server never loads it
        if (FMLEnvironment.dist == Dist.CLIENT) ForgeClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
