package gtnhqol.holoinventory.forge;

import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.HoloServer;
import gtnhqol.holoinventory.Packets;
import gtnhqol.holoinventory.client.HoloClient;
import io.netty.buffer.Unpooled;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ICustomPacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;
import org.apache.commons.lang3.tuple.Pair;

/**
 * The two packets on Forge 1.20.1: one event channel each, named as on Fabric. Every channel accepts any remote
 * version and a missing channel too; nothing is sent to a side that lacks the channel.
 */
final class ForgeNet {

    private static EventNetworkChannel data;
    private static EventNetworkChannel request;

    private ForgeNet() {
    }

    private static EventNetworkChannel channel(ResourceLocation id) {
        return NetworkRegistry.newEventChannel(id, () -> "1", v -> true, v -> true);
    }

    static void register() {
        data = channel(Packets.DATA);
        request = channel(Packets.REQUEST);
        request.addListener((NetworkEvent.ClientCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            ServerPlayer player = context.getSender();
            if (player == null) return;
            // read now: the buffer is released after this call
            Packets.Request packet = Packets.Request.read(event.getPayload());
            context.enqueueWork(() -> HoloServer.request(player, packet.entity()));
        });
        data.addListener((NetworkEvent.ServerCustomPayloadEvent event) -> {
            NetworkEvent.Context context = event.getSource().get();
            context.setPacketHandled(true);
            Packets.Message message = Packets.Message.read(event.getPayload());
            context.enqueueWork(() -> HoloClient.receive(message));
        });

        HoloInventory.hasMod = player -> data.isRemotePresent(player.connection.connection);
        HoloInventory.toPlayer = (player, message) -> {
            if (HoloInventory.hasMod.test(player)) {
                player.connection.send(build(NetworkDirection.PLAY_TO_CLIENT, Packets.DATA, message::write));
            }
        };
    }

    private static Packet<?> build(NetworkDirection direction, ResourceLocation id, Consumer<FriendlyByteBuf> writer) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        writer.accept(buf);
        ICustomPacket<Packet<?>> custom = direction.buildPacket(Pair.of(buf, 0), id);
        return custom.getThis();
    }

    /** Client only. */
    static void sendToServer(Packets.Request packet) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !request.isRemotePresent(connection.getConnection())) return;
        connection.send(build(NetworkDirection.PLAY_TO_SERVER, Packets.REQUEST, packet::write));
    }
}
