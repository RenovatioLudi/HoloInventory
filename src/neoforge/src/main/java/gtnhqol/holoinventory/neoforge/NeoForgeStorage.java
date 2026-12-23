package gtnhqol.holoinventory.neoforge;

import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.Packets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
//#if >=26.1.2
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
//#else
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
//#endif

/** Item storage and tanks behind NeoForge's capabilities. */
final class NeoForgeStorage implements HoloInventory.Storage {

    /** The handler for the whole block if it has one, else the first side's: GTNH read a block's one inventory. */
    private static <T> T find(BlockCapability<T, Direction> capability, ServerLevel level, BlockPos pos,
            BlockEntity be) {
        BlockState state = level.getBlockState(pos);
        T handler = level.getCapability(capability, pos, state, be, null);
        for (Direction side : Direction.values()) {
            if (handler != null) break;
            handler = level.getCapability(capability, pos, state, be, side);
        }
        return handler;
    }

    private static String id(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid).toString();
    }

    @Override
    public List<Packets.Entry> items(ServerLevel level, BlockPos pos, BlockEntity be) {
        //#if >=26.1.2
        ResourceHandler<ItemResource> handler = find(Capabilities.Item.BLOCK, level, pos, be);
        if (handler == null) return null;
        List<Packets.Entry> items = new ArrayList<>();
        for (int i = 0; i < handler.size(); i++) {
            ItemResource resource = handler.getResource(i);
            long amount = handler.getAmountAsLong(i);
            if (!resource.isEmpty() && amount > 0) items.add(new Packets.Entry(resource.toStack(1), amount));
        }
        //#else
        IItemHandler handler = find(Capabilities.ItemHandler.BLOCK, level, pos, be);
        if (handler == null) return null;
        List<Packets.Entry> items = new ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) items.add(new Packets.Entry(stack.copy(), stack.getCount()));
        }
        //#endif
        return items;
    }

    @Override
    public List<Packets.Tank> fluids(ServerLevel level, BlockPos pos, BlockEntity be) {
        List<Packets.Tank> tanks = new ArrayList<>();
        //#if >=26.1.2
        ResourceHandler<FluidResource> handler = find(Capabilities.Fluid.BLOCK, level, pos, be);
        if (handler != null) {
            for (int i = 0; i < handler.size(); i++) {
                FluidResource resource = handler.getResource(i);
                long amount = handler.getAmountAsLong(i);
                if (!resource.isEmpty() && amount > 0) tanks.add(new Packets.Tank(id(resource.getFluid()), amount));
            }
        }
        //#else
        IFluidHandler handler = find(Capabilities.FluidHandler.BLOCK, level, pos, be);
        if (handler != null) {
            for (int i = 0; i < handler.getTanks(); i++) {
                FluidStack stack = handler.getFluidInTank(i);
                if (!stack.isEmpty()) tanks.add(new Packets.Tank(id(stack.getFluid()), stack.getAmount()));
            }
        }
        //#endif
        return tanks;
    }
}
