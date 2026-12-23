package gtnhqol.holoinventory.fabric;

import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.Packets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Item storage and tanks behind Fabric's transfer API. */
final class FabricStorage implements HoloInventory.Storage {

    /** Droplets in a millibucket. */
    private static final long MILLIBUCKET = 81;

    /** The storage for the whole block if it has one, else the first side's. */
    private static <T> T find(BlockApiLookup<T, Direction> lookup, ServerLevel level, BlockPos pos, BlockEntity be) {
        BlockState state = level.getBlockState(pos);
        T storage = lookup.find(level, pos, state, be, null);
        for (Direction side : Direction.values()) {
            if (storage != null) break;
            storage = lookup.find(level, pos, state, be, side);
        }
        return storage;
    }

    @Override
    public List<Packets.Entry> items(ServerLevel level, BlockPos pos, BlockEntity be) {
        Storage<ItemVariant> storage = find(ItemStorage.SIDED, level, pos, be);
        if (storage == null) return null;
        List<Packets.Entry> items = new ArrayList<>();
        for (StorageView<ItemVariant> view : storage) {
            if (!view.isResourceBlank() && view.getAmount() > 0) {
                items.add(new Packets.Entry(view.getResource().toStack(1), view.getAmount()));
            }
        }
        return items;
    }

    @Override
    public List<Packets.Tank> fluids(ServerLevel level, BlockPos pos, BlockEntity be) {
        List<Packets.Tank> tanks = new ArrayList<>();
        Storage<FluidVariant> storage = find(FluidStorage.SIDED, level, pos, be);
        if (storage != null) {
            for (StorageView<FluidVariant> view : storage) {
                if (!view.isResourceBlank() && view.getAmount() > 0) {
                    tanks.add(new Packets.Tank(
                            BuiltInRegistries.FLUID.getKey(view.getResource().getFluid()).toString(),
                            view.getAmount() / MILLIBUCKET));
                }
            }
        }
        return tanks;
    }
}
