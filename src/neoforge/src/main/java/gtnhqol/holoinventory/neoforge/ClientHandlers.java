package gtnhqol.holoinventory.neoforge;

import gtnhqol.holoinventory.Packets;
import gtnhqol.holoinventory.client.HoloClient;

/** Keeps the client classes out of the registration code a dedicated server runs. */
final class ClientHandlers {

    private ClientHandlers() {
    }

    static void receive(Packets.Message message) {
        HoloClient.receive(message);
    }
}
