package gtnhqol.holoinventory;

import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The machines of HBM's Nuclear Tech Mod are built from parts that hold nothing: the contents are in the
 * core. This asks NTM where the core is, through the class that NTM Continuum and NTM NEXT both have.
 */
public final class NtmCompat {

    private static final String SURFACE = "com.hbm.blocks.multiblock.MultiblockSurface";

    private static boolean looked;
    private static Method isPart;
    private static Method coreOf;

    private NtmCompat() {}

    /** Where to read the block at {@code pos}: the core of the NTM machine it is a part of, else itself. */
    public static BlockPos core(Level level, BlockPos pos) {
        if (!looked) look();
        if (coreOf == null) return pos;
        try {
            if (!(Boolean) isPart.invoke(null, level.getBlockState(pos))) return pos;
            BlockPos core = (BlockPos) coreOf.invoke(null, level, pos);
            return core == null ? pos : core;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            coreOf = null;
            HoloInventory.LOGGER.warn("Could not ask NTM for a machine's core. Its parts will show nothing.", e);
            return pos;
        }
    }

    private static synchronized void look() {
        if (looked) return;
        try {
            Class<?> surface = Class.forName(SURFACE);
            isPart = surface.getMethod("isFoldedCell", BlockState.class);
            coreOf = coreMethod(surface);
        } catch (ClassNotFoundException e) {
            // NTM is not installed
        } catch (ReflectiveOperationException | LinkageError e) {
            HoloInventory.LOGGER.warn("This version of NTM is not supported: its machine parts will show nothing.", e);
        }
        looked = true;
    }

    /** NTM NEXT takes a Level, NTM Continuum a BlockGetter. */
    private static Method coreMethod(Class<?> surface) throws NoSuchMethodException {
        try {
            return surface.getMethod("coreOfAny", Level.class, BlockPos.class);
        } catch (NoSuchMethodException e) {
            return surface.getMethod("coreOfAny", BlockGetter.class, BlockPos.class);
        }
    }
}
