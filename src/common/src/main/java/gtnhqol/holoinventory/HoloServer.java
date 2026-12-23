package gtnhqol.holoinventory;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Nameable;
//#if >=1.21.1
import net.minecraft.world.RandomizableContainer;
import net.minecraft.network.RegistryFriendlyByteBuf;
//#else
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
//#endif
//#if <=1.21.1
import net.minecraft.world.LockCode;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The server half: every tick it reads the block each player looks at and sends it when it changed, and it answers
 * requests for entities. It never reads a container the player could not open: one whose loot is not rolled yet (reading
 * it would roll it) or one locked against the player.
 */
public final class HoloServer {

    private static final int MAX_REQUESTS_PER_TICK = 4; // a client asks once per entity every few seconds
    private static final int MAX_REMEMBERED = 1024;
    private static final int MAX_BYTES = 900_000;

    /** What one player has been sent, so a block is only sent again when it changed. */
    private static final class Viewer {
        ServerPlayer player;
        Level level;
        int requests;
        final Map<BlockPos, Packets.Message> sent = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<BlockPos, Packets.Message> eldest) {
                return size() > MAX_REMEMBERED;
            }
        };
    }

    private static final Map<UUID, Viewer> VIEWERS = new HashMap<>();
    /** Players whose next right click bans, or renames, what they click. */
    static final Set<UUID> banUsers = new HashSet<>();
    static final Map<UUID, String> overrideUsers = new HashMap<>();
    /** The entity click that was used up: the client sends a second packet for the same click. */
    private static final Map<UUID, long[]> USED_CLICK = new HashMap<>();
    private static boolean loggedError;

    /** Lock (and on 1.20.1 loot) state of a block entity, where reading it means saving the whole block entity. */
    private static final Map<BlockEntity, Access> ACCESS = new WeakHashMap<>();
    private static final int ACCESS_TICKS = 20;
    private static int ticks;

    private static final class Access {
        int read;
        //#if <=1.20.1
        boolean loot;
        //#endif
        //#if <=1.21.1
        LockCode lock;
        //#endif
    }

    private HoloServer() {
    }

    /** Forgets everything, when the server stops. */
    public static void stop() {
        VIEWERS.clear();
        banUsers.clear();
        overrideUsers.clear();
        USED_CLICK.clear();
        ACCESS.clear();
    }

    private static Viewer viewer(ServerPlayer player) {
        Viewer v = VIEWERS.computeIfAbsent(player.getUUID(), id -> new Viewer());
        if (v.player != player || v.level != player.level()) {
            v.player = player;
            v.level = player.level();
            v.sent.clear();
        }
        return v;
    }

    /** Sends everything again next time, after a client cleared its cache. */
    static void resend(ServerPlayer player) {
        viewer(player).sent.clear();
    }

    /** Called at the end of every server tick. */
    public static void tick(MinecraftServer server) {
        ticks = server.getTickCount();
        if (server.getTickCount() % 200 == 0) {
            VIEWERS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!HoloInventory.hasMod.test(player)) continue;
            try {
                look(player, viewer(player));
            } catch (RuntimeException | LinkageError e) {
                logOnce(e);
            }
        }
    }

    private static void logOnce(Throwable e) {
        if (loggedError) return;
        loggedError = true;
        HoloInventory.LOGGER.warn("Could not read an inventory for a hologram. Further errors are not logged.", e);
    }

    private static void look(ServerPlayer player, Viewer viewer) {
        viewer.requests = 0;
        double reach = Math.max(5.0, HoloInventory.reach.applyAsDouble(player));
        HitResult hit = player.pick(reach, 1.0f, false);
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = ((BlockHitResult) hit).getBlockPos().immutable();
        ServerLevel level = (ServerLevel) player.level();
        BlockPos core = NtmCompat.core(level, pos);
        BlockEntity be = level.getBlockEntity(core);
        Packets.Message message = be == null ? null : describe(player, level, core, be, pos);
        if (message == null) {
            // the client also drops its copy when the block is gone, so always forget and tell it
            if (viewer.sent.remove(pos) != null) HoloInventory.toPlayer.accept(player, Packets.Message.remove(pos));
        } else if (!same(message, viewer.sent.get(pos))) {
            viewer.sent.put(pos, message);
            HoloInventory.toPlayer.accept(player, fit(level, message));
        }
    }

    /** What the hologram shows on {@code lookedAt} for the block at {@code pos}, or null for nothing. */
    private static Packets.Message describe(ServerPlayer player, ServerLevel level, BlockPos pos, BlockEntity be,
            BlockPos lookedAt) {
        String type = typeOf(be);
        if (HoloConfig.bannedTiles.contains(type) || !mayOpen(player, be)) return null;
        List<Packets.Entry> items = null;
        String name = "";
        if (be instanceof EnderChestBlockEntity) {
            items = read(player.getEnderChestInventory());
            name = "container.enderchest";
        } else if (be instanceof ChestBlockEntity && level.getBlockState(pos).getBlock() instanceof ChestBlock chest) {
            BlockState state = level.getBlockState(pos);
            ChestType half = state.getValue(ChestBlock.TYPE);
            BlockEntity other = null;
            if (half != ChestType.SINGLE) {
                other = level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state)));
                if (other != null && !mayOpen(player, other)) return null;
            }
            // true: show a chest that something is sitting on, as GTNH does
            Container both = ChestBlock.getContainer(chest, state, level, pos, true);
            items = read(both != null ? both : (Container) be);
            name = nameOf(level, pos, be);
        } else if (be instanceof JukeboxBlockEntity && be instanceof Container jukebox) {
            items = read(jukebox);
            name = "Jukebox";
        } else if (be instanceof Container container) {
            items = read(container);
            name = nameOf(level, pos, be);
        } else if (HoloInventory.storage != null) {
            items = HoloInventory.storage.items(level, pos, be);
            if (items != null) name = nameOf(level, pos, be);
        }
        List<Packets.Tank> tanks = HoloInventory.storage == null ? List.of()
                : HoloInventory.storage.fluids(level, pos, be);
        if (items == null && tanks.isEmpty()) return null;
        if (items != null && items.isEmpty() && tanks.isEmpty()) name = "";
        return new Packets.Message(Packets.BLOCK, lookedAt, 0, type, name, items, tanks);
    }

    /** False for loot that is not rolled yet and for a lock the player has no key for. Has no side effects. */
    private static boolean mayOpen(ServerPlayer player, BlockEntity be) {
        //#if >=1.21.1
        // asked every time: reading a container that has just been given a loot table would roll it
        if (be instanceof RandomizableContainer loot && loot.getLootTable() != null) return false;
        Access access = access(player, be);
        //#else
        Access access = access(player, be);
        if (access.loot) return false;
        //#endif
        if (!(be instanceof BaseContainerBlockEntity container)) return true;
        //#if >=26.1.2
        return container.canOpen(player);
        //#else
        // canOpen would show "locked" and play a sound, so test the key itself
        return player.isSpectator() || access.lock.unlocksWith(player.getMainHandItem());
        //#endif
    }

    private static Access access(ServerPlayer player, BlockEntity be) {
        Access access = ACCESS.get(be);
        if (access != null && ticks - access.read < ACCESS_TICKS && ticks >= access.read) return access;
        access = new Access();
        access.read = ticks;
        //#if >=26.1.2
        // nothing to read: the game answers for the lock itself
        //#elif >=1.21.1
        if (be instanceof BaseContainerBlockEntity) {
            access.lock = LockCode.fromTag(be.saveWithoutMetadata(player.level().registryAccess()));
        }
        //#else
        CompoundTag saved = be.saveWithoutMetadata();
        access.loot = saved.contains("LootTable");
        if (be instanceof BaseContainerBlockEntity) access.lock = LockCode.fromTag(saved);
        //#endif
        ACCESS.put(be, access);
        return access;
    }

    private static List<Packets.Entry> read(Container container) {
        List<Packets.Entry> items = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) items.add(new Packets.Entry(stack.copy(), stack.getCount()));
        }
        return items;
    }

    private static String typeOf(BlockEntity be) {
        return String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()));
    }

    private static String typeOf(Entity entity) {
        return String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    /** A translation key when the name is one (the client translates it), else the name itself. */
    private static String nameKey(Component name) {
        if (name.getContents() instanceof TranslatableContents t && t.getArgs().length == 0
                && name.getSiblings().isEmpty()) {
            return t.getKey();
        }
        return name.getString();
    }

    /** The name the hologram of this block carries: a translation key, or a custom name. */
    private static String nameOf(ServerLevel level, BlockPos pos, BlockEntity be) {
        if (be instanceof EnderChestBlockEntity) return "container.enderchest";
        if (be instanceof JukeboxBlockEntity) return "Jukebox";
        if (be instanceof ChestBlockEntity chest) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                    && level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state)))
                            instanceof ChestBlockEntity second) {
                // the right half comes first, as in the chest's own screen
                boolean isRight = state.getValue(ChestBlock.TYPE) == ChestType.RIGHT;
                ChestBlockEntity right = isRight ? chest : second;
                ChestBlockEntity left = isRight ? second : chest;
                if (right.hasCustomName()) return nameKey(right.getDisplayName());
                if (left.hasCustomName()) return nameKey(left.getDisplayName());
                return "container.chestDouble";
            }
        }
        if (be instanceof Nameable named) return nameKey(named.getDisplayName());
        return level.getBlockState(pos).getBlock().getDescriptionId();
    }

    private static boolean same(Packets.Message a, Packets.Message b) {
        if (b == null || !a.kindName().equals(b.kindName()) || !a.name().equals(b.name()) || !a.tanks().equals(b.tanks())) {
            return false;
        }
        if (a.items() == null || b.items() == null) return a.items() == b.items();
        if (a.items().size() != b.items().size()) return false;
        for (int i = 0; i < a.items().size(); i++) {
            Packets.Entry x = a.items().get(i);
            Packets.Entry y = b.items().get(i);
            //#if >=1.21.1
            if (x.count() != y.count() || !ItemStack.isSameItemSameComponents(x.stack(), y.stack())) return false;
            //#else
            if (x.count() != y.count() || !ItemStack.isSameItemSameTags(x.stack(), y.stack())) return false;
            //#endif
        }
        return true;
    }

    /**
     * A custom packet over about a megabyte disconnects the player. A container that large (boxes of written books, say)
     * is sent without the stacks' data, and cut short if even that is too much.
     */
    private static Packets.Message fit(ServerLevel level, Packets.Message message) {
        if (message.items() == null || size(level, message) <= MAX_BYTES) return message;
        List<Packets.Entry> plain = new ArrayList<>(message.items().size());
        for (Packets.Entry e : message.items()) plain.add(new Packets.Entry(new ItemStack(e.stack().getItem()), e.count()));
        Packets.Message smaller = new Packets.Message(message.kind(), message.pos(), message.entity(), message.kindName(),
                message.name(), plain, message.tanks());
        while (size(level, smaller) > MAX_BYTES && !plain.isEmpty()) {
            plain.subList(plain.size() / 2, plain.size()).clear();
        }
        return smaller;
    }

    private static int size(ServerLevel level, Packets.Message message) {
        //#if >=1.21.1
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        //#else
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        //#endif
        try {
            message.write(buf);
            return buf.readableBytes();
        } finally {
            buf.release();
        }
    }

    /** A client looks at an entity. */
    public static void request(ServerPlayer player, int id) {
        try {
            answer(player, id);
        } catch (RuntimeException | LinkageError e) {
            logOnce(e);
        }
    }

    private static void answer(ServerPlayer player, int id) {
        Viewer viewer = viewer(player);
        if (++viewer.requests > MAX_REQUESTS_PER_TICK || !player.isAlive()) return;
        ServerLevel level = (ServerLevel) player.level();
        Entity entity = level.getEntity(id);
        if (entity == null || entity.isRemoved() || !(entity instanceof Container || entity instanceof Merchant)) return;
        // the client traces the entity's box, so a wide entity can be in reach while its centre is not
        double reach = Math.max(5.0, HoloInventory.reach.applyAsDouble(player)) + 1;
        if (distanceSq(player.getEyePosition(), entity.getBoundingBox()) > reach * reach) return;
        String type = typeOf(entity);
        if (HoloConfig.bannedEntities.contains(type)
                || entity instanceof ContainerEntity loot
                //#if >=26.1.2
                && loot.getContainerLootTable() != null) {
                //#else
                && loot.getLootTable() != null) {
                //#endif
            HoloInventory.toPlayer.accept(player, Packets.Message.removeEntity(id));
            return;
        }
        if (entity instanceof Container container) {
            HoloInventory.toPlayer.accept(player, fit(level, new Packets.Message(Packets.ENTITY, BlockPos.ZERO, id, type,
                    nameKey(entity.getName()), read(container), List.of())));
        } else {
            List<Packets.Entry> items = new ArrayList<>();
            for (MerchantOffer offer : ((Merchant) entity).getOffers()) {
                items.add(entry(offer.getCostA()));
                items.add(entry(offer.getCostB()));
                items.add(entry(offer.getResult()));
            }
            HoloInventory.toPlayer.accept(player, fit(level, new Packets.Message(Packets.MERCHANT, BlockPos.ZERO, id,
                    type, nameKey(entity.getName()), items, List.of())));
        }
    }

    private static Packets.Entry entry(ItemStack stack) {
        return new Packets.Entry(stack.copy(), stack.getCount());
    }

    private static double distanceSq(Vec3 eye, AABB box) {
        double dx = Math.max(Math.max(box.minX - eye.x, eye.x - box.maxX), 0);
        double dy = Math.max(Math.max(box.minY - eye.y, eye.y - box.maxY), 0);
        double dz = Math.max(Math.max(box.minZ - eye.z, eye.z - box.maxZ), 0);
        return dx * dx + dy * dy + dz * dz;
    }

    private static void say(Player player, String text, ChatFormatting... style) {
        Component message = Component.literal(text).withStyle(style);
        //#if >=26.1.2
        player.sendSystemMessage(message);
        //#else
        player.displayClientMessage(message, false);
        //#endif
    }

    private static boolean holdsSomething(Level level, BlockPos pos, BlockEntity be) {
        if (be == null) return false;
        if (be instanceof Container || be instanceof EnderChestBlockEntity) return true;
        if (HoloInventory.storage == null || !(level instanceof ServerLevel server)) return false;
        return HoloInventory.storage.items(server, pos, be) != null
                || !HoloInventory.storage.fluids(server, pos, be).isEmpty();
    }

    /** A right click on a block. True when the click was used to ban or rename, and must do nothing else. */
    public static boolean useBlock(Player player, Level level, InteractionHand hand, BlockPos pos) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) {
            return false;
        }
        UUID id = player.getUUID();
        boolean ban = banUsers.remove(id);
        String override = ban ? null : overrideUsers.remove(id);
        if (!ban && override == null) return false;
        BlockPos core = NtmCompat.core(level, pos);
        BlockEntity be = level.getBlockEntity(core);
        if (!holdsSomething(level, core, be)) {
            say(player, "That is no inventory. Try again.");
        } else if (ban) {
            String type = typeOf(be);
            if (!HoloConfig.bannedTiles.contains(type)) HoloConfig.bannedTiles.add(type);
            HoloConfig.save();
            say(player, type + " will no longer display a hologram.");
        } else {
            String name = nameOf((ServerLevel) level, core, be);
            HoloInventory.toPlayer.accept(server, Packets.Message.rename(name, override));
            say(player, typeOf(be) + " will now be named " + override);
        }
        return true;
    }

    /** A right click on an entity: applies a pending ban or rename. */
    public static boolean useEntity(Player player, Level level, InteractionHand hand, Entity entity) {
        if (level.isClientSide() || level.getServer() == null || !(player instanceof ServerPlayer server)) return false;
        long now = level.getServer().getTickCount();
        long[] used = USED_CLICK.get(player.getUUID());
        if (used != null && used[0] == entity.getId() && now - used[1] <= 1) return true;
        if (hand != InteractionHand.MAIN_HAND) return false;
        boolean ban = banUsers.remove(player.getUUID());
        String override = ban ? null : overrideUsers.remove(player.getUUID());
        if (!ban && override == null) return false;
        USED_CLICK.put(player.getUUID(), new long[] { entity.getId(), now });
        if (!(entity instanceof Container || entity instanceof Merchant)) {
            say(player, "That is no inventory. Try again.");
            return true;
        }
        String type = typeOf(entity);
        if (ban) {
            if (!HoloConfig.bannedEntities.contains(type)) HoloConfig.bannedEntities.add(type);
            HoloConfig.save();
            say(player, type + " will no longer display a hologram.");
        } else {
            HoloInventory.toPlayer.accept(server, Packets.Message.rename(nameKey(entity.getName()), override));
            say(player, type + " will now be named " + override);
        }
        return true;
    }
}
