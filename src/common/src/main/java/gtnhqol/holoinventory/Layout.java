package gtnhqol.holoinventory;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * The numbers of the hologram: grid size, scale, positions and count texts, as GTNH HoloInventory computes them.
 * Plain Java, so it can be checked without the game. In the hologram's own space +x points to the left of the screen.
 */
public final class Layout {

    private Layout() {
    }

    /** One grid of entries (the items, or the fluids above or below them). */
    public static final class Group {
        public int columns;
        /** Number of rows minus one. */
        public int rows;
        public float scale;
        public float spacing;
        public float width;
        public float height;
        public float offset;

        /** The distance used for the half width, the half height and the gap between the two groups. */
        public float step() {
            return scale * (spacing + 0.1f) * 0.4f;
        }

        public float x(int column) {
            return width - ((column + 0.2f) * scale * spacing);
        }

        public float y(int row) {
            return height - ((row + 0.05f) * scale * spacing) + offset;
        }

        private Group size(float spacing) {
            this.spacing = spacing;
            width = columns * step();
            height = rows * step();
            return this;
        }
    }

    public static int columns(int total) {
        if (total < 9) return total;
        if (total <= 27) return 9;
        if (total <= 54) return 11;
        if (total <= 90) return 14;
        if (total <= 109) return 18;
        return 21;
    }

    private static float scale(int columns, float distanceTerm) {
        float base = columns > 9 ? 0.2f - columns * 0.005f : 0.2f + (9 - columns) * 0.05f;
        return base + distanceTerm;
    }

    /** A grid of {@code total} entries; {@code large}: one of the counts is 1000 or more and counts are drawn. */
    public static Group group(int total, double distance, boolean large) {
        Group g = new Group();
        if (total <= 0) return g;
        g.columns = columns(total);
        g.rows = total % g.columns == 0 ? total / g.columns - 1 : total / g.columns;
        g.scale = scale(g.columns, (float) (0.05f * distance));
        return g.size(large ? 0.8f : 0.6f);
    }

    /** A villager's trades: three columns, one row per trade. */
    public static Group merchant(int trades, double distance) {
        Group g = new Group();
        g.columns = 3;
        g.rows = trades - 1;
        g.scale = scale(3, (float) (0.1f * distance));
        return g.size(0.6f);
    }

    /** The background rectangle around the groups: {left (+x), right (-x), top, bottom}. */
    public static float[] background(List<Group> groups) {
        float x0 = -Float.MAX_VALUE, x1 = Float.MAX_VALUE, y0 = -Float.MAX_VALUE, y1 = Float.MAX_VALUE;
        for (Group g : groups) {
            x0 = Math.max(x0, g.width + g.scale / 3);
            x1 = Math.min(x1, -g.width - g.scale / 3);
            y0 = Math.max(y0, g.scale / 3 + g.height + g.offset);
            y1 = Math.min(y1, -g.scale / 3 - g.height);
        }
        return new float[] { x0, x1, y0, y1 };
    }

    /** Where the name's top edge is. */
    public static float nameY(Group... groups) {
        float sum = 0;
        for (Group g : groups) sum += g.height + g.scale / 1.25f;
        return sum;
    }

    /** How many cubes show a block item of this count. */
    public static int blockCopies(long count) {
        if (count > 40) return 5;
        if (count > 20) return 4;
        if (count > 5) return 3;
        return count > 1 ? 2 : 1;
    }

    /** How many layers show a flat item of this count. */
    public static int flatLayers(long count) {
        if (count < 2) return 1;
        if (count < 16) return 2;
        return count < 32 ? 3 : 4;
    }

    private static final String[] SUFFIX = { "", "K", "M", "G" };
    private static final String GRAY = "\u00a77";

    public static String suffix(String s, boolean darkened) {
        return darkened && !s.isEmpty() ? GRAY + s : s;
    }

    /** 999, 1000, 1.00K, 10.0K, 100K, 1000K, 1.00M, with the letter in grey when {@code darkened}. */
    public static String count(long i, boolean darkened) {
        int level = 0;
        while (i > 1000 && level < SUFFIX.length - 1) {
            level++;
            if (i >= 100_000) {
                i /= 1000;
            } else if (i >= 10_000) {
                return new DecimalFormat("##.0").format(i / 1000.0d) + suffix(SUFFIX[level], darkened);
            } else {
                return new DecimalFormat("#.00").format(i / 1000.0d) + suffix(SUFFIX[level], darkened);
            }
        }
        return i + suffix(SUFFIX[level], darkened);
    }

    /**
     * Which entries are shown: mode 0 all in order, 1 all sorted by count, 2 to 6 the 1, 3, 5, 7 or 9 largest; then
     * with {@code cycle} above 0, one of them at a time, changing every {@code cycle} ticks.
     */
    public static <T> List<T> select(List<T> entries, ToLongFunction<T> count, int mode, int cycle, long time) {
        List<T> list = entries;
        if (mode != 0) {
            list = new ArrayList<>(entries);
            list.sort((a, b) -> Long.compare(count.applyAsLong(b), count.applyAsLong(a)));
            int wanted = mode >= 2 && mode <= 6 ? mode * 2 - 3 : list.size();
            if (list.size() > wanted) list = list.subList(0, wanted);
        }
        if (cycle > 0 && !list.isEmpty()) {
            list = Collections.singletonList(list.get((int) ((time / cycle) % list.size())));
        }
        return list;
    }
}
