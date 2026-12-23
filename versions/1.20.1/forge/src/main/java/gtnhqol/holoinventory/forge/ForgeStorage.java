package gtnhqol.holoinventory.forge;

import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.Packets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

/** Item storage and tanks behind Forge's capabilities. */
final class ForgeStorage implements HoloInventory.Storage {

    /** The handler for the whole block if it has one, else the first side's. */
    private static <T> T find(BlockEntity be, Capability<T> capability) {
        T handler = be.getCapability(capability, null).orElse(null);
        for (Direction side : Direction.values()) {
            if (handler != null) break;
            handler = be.getCapability(capability, side).orElse(null);
        }
        return handler;
    }

    @Override
    public List<Packets.Entry> items(ServerLevel level, BlockPos pos, BlockEntity be) {
        IItemHandler handler = find(be, ForgeCapabilities.ITEM_HANDLER);
        if (handler == null) return null;
        List<Packets.Entry> items = new ArrayList<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) items.add(new Packets.Entry(stack.copy(), stack.getCount()));
        }
        return items;
    }

    @Override
    public List<Packets.Tank> fluids(ServerLevel level, BlockPos pos, BlockEntity be) {
        List<Packets.Tank> tanks = new ArrayList<>();
        IFluidHandler handler = find(be, ForgeCapabilities.FLUID_HANDLER);
        if (handler != null) {
            for (int i = 0; i < handler.getTanks(); i++) {
                FluidStack stack = handler.getFluidInTank(i);
                if (!stack.isEmpty()) {
                    tanks.add(new Packets.Tank(BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString(),
                            stack.getAmount()));
                }
            }
        }
        return tanks;
    }
}
