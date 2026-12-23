package gtnhqol.holoinventory.client;

import codechicken.nei.api.API;
import gtnhqol.holoinventory.HoloInventory;
import gtnhqol.holoinventory.Packets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

/**
 * The only class that names NEI, which is optional. Without NEI, or with one too old for these calls, the first call
 * fails to link and the filter stays off.
 */
final class NeiCompat {
    private static boolean missing;
    private static boolean logged;
    private static String text;
    private static Predicate<ItemStack> filter;

    private NeiCompat() {
    }

    /** While NEI's inventory search is on, only the stacks that match what is typed, as in GTNH. */
    static List<Packets.Entry> search(List<Packets.Entry> items) {
        if (missing) return items;
        try {
            if (!API.isInventorySearch()) return items;
            String now = API.getSearchText();
            if (!now.equals(text)) {
                filter = API.searchFilter();
                text = now;
            }
            List<Packets.Entry> matching = new ArrayList<>(items.size());
            for (Packets.Entry e : items) {
                if (filter.test(e.stack())) matching.add(e);
            }
            return matching;
        } catch (LinkageError e) {
            missing = true;
        } catch (RuntimeException e) {
            if (!logged) {
                logged = true;
                HoloInventory.LOGGER.warn("Could not filter the hologram by the NEI search. Further errors are not logged.",
                        e);
            }
        }
        return items;
    }
}
