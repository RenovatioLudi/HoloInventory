package gtnhqol.holoinventory;

import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
//#if >=26.1.2
import net.minecraft.resources.Identifier;
//#else
import net.minecraft.resources.ResourceLocation;
//#endif
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;

/**
 * The shared part of HoloInventory. Each loader module fills in the hooks below: where the config lives, how a message
 * reaches a player, and how modded storage behind the loader's API is read.
 */
public final class HoloInventory {

    public static final String MODID = "holoinventory";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Storage that is not a vanilla container, and fluid tanks. */
    public interface Storage {
        /** The stacks in a block's item storage, or null when it has none. */
        List<Packets.Entry> items(ServerLevel level, BlockPos pos, BlockEntity be);

        /** The fluids in a block's tanks, empty tanks left out. */
        List<Packets.Tank> fluids(ServerLevel level, BlockPos pos, BlockEntity be);
    }

    public static Storage storage;
    /** Sends to one player; does nothing when that player's game lacks the mod. */
    public static BiConsumer<ServerPlayer, Packets.Message> toPlayer = (player, message) -> {};
    /** True when the player's game has the mod, so reading inventories for them is worth it. */
    public static java.util.function.Predicate<ServerPlayer> hasMod = player -> false;
    /** How far the player can reach a block. */
    public static ToDoubleFunction<ServerPlayer> reach = player ->
            //#if >=1.21.1
            player.blockInteractionRange();
            //#else
            5.0;
            //#endif

    private HoloInventory() {
    }

    public static void init(Path configDir) {
        HoloConfig.load(configDir);
    }

    //#if >=26.1.2
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
    //#elif >=1.21.1
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
    //#else
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
    //#endif
}
