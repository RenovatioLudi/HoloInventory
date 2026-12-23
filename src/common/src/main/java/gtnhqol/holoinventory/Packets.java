package gtnhqol.holoinventory;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
//#if >=1.21.1
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#endif
import net.minecraft.world.item.ItemStack;

/**
 * Two packets: one message from the server (what is in a block, an entity or a villager's trades, or an order to forget
 * or rename), and one request from the client for the entity it looks at. Blocks need no request: the server sends what
 * the player is looking at when it changes.
 */
public final class Packets {

    private Packets() {
    }

    public static final byte BLOCK = 0;
    public static final byte ENTITY = 1;
    /** The items are the trades, three per trade: first price, second price (empty if none), result. */
    public static final byte MERCHANT = 2;
    public static final byte REMOVE_BLOCK = 3;
    public static final byte REMOVE_ENTITY = 4;
    /** name: the inventory name, kindName: the name to show instead. */
    public static final byte RENAME = 5;
    public static final byte RESET = 6;

    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_TANKS = 256;

    /** A stack and its count, which may be larger than a stack can hold. */
    public record Entry(ItemStack stack, long count) {
    }

    /** A tank's fluid (registry id) and amount in millibuckets. */
    public record Tank(String fluid, long amount) {
    }

    /** {@code items} is null when the block has tanks only. */
    public record Message(byte kind, BlockPos pos, int entity, String kindName, String name, List<Entry> items,
            List<Tank> tanks)
            //#if >=1.21.1
            implements CustomPacketPayload
            //#endif
    {
        public static Message reset() {
            return new Message(RESET, BlockPos.ZERO, 0, "", "", null, List.of());
        }

        public static Message remove(BlockPos pos) {
            return new Message(REMOVE_BLOCK, pos, 0, "", "", null, List.of());
        }

        public static Message removeEntity(int id) {
            return new Message(REMOVE_ENTITY, BlockPos.ZERO, id, "", "", null, List.of());
        }

        public static Message rename(String name, String shown) {
            return new Message(RENAME, BlockPos.ZERO, 0, shown, name, null, List.of());
        }

        //#if >=1.21.1
        public static final Type<Message> TYPE = new Type<>(HoloInventory.id("data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Message> CODEC =
                StreamCodec.of((buf, message) -> message.write(buf), Message::read);

        @Override
        public Type<Message> type() {
            return TYPE;
        }

        public void write(RegistryFriendlyByteBuf buf) {
        //#else
        public void write(FriendlyByteBuf buf) {
        //#endif
            buf.writeByte(kind);
            buf.writeBlockPos(pos);
            buf.writeVarInt(entity);
            buf.writeUtf(kindName, 32767);
            buf.writeUtf(name, 32767);
            buf.writeBoolean(items != null);
            if (items != null) {
                buf.writeVarInt(Math.min(items.size(), MAX_ENTRIES));
                for (int i = 0; i < items.size() && i < MAX_ENTRIES; i++) {
                    Entry e = items.get(i);
                    ItemStack one = e.stack().isEmpty() ? ItemStack.EMPTY : e.stack().copyWithCount(1);
                    //#if >=1.21.1
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, one);
                    //#else
                    buf.writeItem(one);
                    //#endif
                    buf.writeVarLong(e.count());
                }
            }
            buf.writeVarInt(Math.min(tanks.size(), MAX_TANKS));
            for (int i = 0; i < tanks.size() && i < MAX_TANKS; i++) {
                buf.writeUtf(tanks.get(i).fluid(), 32767);
                buf.writeVarLong(tanks.get(i).amount());
            }
        }

        //#if >=1.21.1
        public static Message read(RegistryFriendlyByteBuf buf) {
        //#else
        public static Message read(FriendlyByteBuf buf) {
        //#endif
            byte kind = buf.readByte();
            BlockPos pos = buf.readBlockPos();
            int entity = buf.readVarInt();
            String kindName = buf.readUtf(32767);
            String name = buf.readUtf(32767);
            List<Entry> items = null;
            if (buf.readBoolean()) {
                int n = buf.readVarInt();
                items = new ArrayList<>(Math.min(n, 512));
                for (int i = 0; i < n && i < MAX_ENTRIES; i++) {
                    //#if >=1.21.1
                    ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                    //#else
                    ItemStack stack = buf.readItem();
                    //#endif
                    items.add(new Entry(stack, buf.readVarLong()));
                }
            }
            int n = buf.readVarInt();
            List<Tank> tanks = new ArrayList<>(Math.min(n, 16));
            for (int i = 0; i < n && i < MAX_TANKS; i++) {
                tanks.add(new Tank(buf.readUtf(32767), buf.readVarLong()));
            }
            return new Message(kind, pos, entity, kindName, name, items, tanks);
        }
    }

    /** The client looks at this entity and wants its contents. */
    public record Request(int entity)
            //#if >=1.21.1
            implements CustomPacketPayload
            //#endif
    {
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
        }

        public static Request read(FriendlyByteBuf buf) {
            return new Request(buf.readVarInt());
        }

        //#if >=1.21.1
        public static final Type<Request> TYPE = new Type<>(HoloInventory.id("request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
                StreamCodec.of((buf, request) -> request.write(buf), Request::read);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
        //#endif
    }

    //#if <=1.20.1
    public static final net.minecraft.resources.ResourceLocation DATA = HoloInventory.id("data");
    public static final net.minecraft.resources.ResourceLocation REQUEST = HoloInventory.id("request");
    //#endif
}
