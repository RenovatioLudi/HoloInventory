package gtnhqol.holoinventory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * config/holoinventory.properties, with the option names of GTNH HoloInventory. The defaults are the mod's, except
 * renderName and rotateItems, which follow the GTNH pack's config and are off. requireGlasses is left out, as the
 * glasses are.
 */
public final class HoloConfig {

    public static double renderScaling = 1.0;
    public static boolean colorEnable = false;
    public static int colorAlpha = 200;
    public static int colorRed = 14;
    public static int colorGreen = 157;
    public static int colorBlue = 196;
    /** 0 always shown, 1 the key toggles, 2 shown while the key is held, 3 hidden while it is held. */
    public static int keyMode = 1;
    public static boolean keyState = true;
    public static boolean renderName = false;
    public static boolean renderText = true;
    public static boolean renderSuffixDarkened = true;
    public static boolean renderThirdPerson = false;
    public static boolean renderMultiple = true;
    public static boolean enableEntities = true;
    public static int syncFreq = 2;
    public static boolean enableStacking = true;
    public static int mode = 0;
    public static int cycle = 0;
    public static boolean rotateItems = false;
    public static boolean debug = false;
    public static boolean filterItemsByNEI = true;

    /** Block entity type ids that get no hologram. */
    public static final List<String> bannedTiles = new ArrayList<>();
    /** Entity type ids that get no hologram. */
    public static final List<String> bannedEntities = new ArrayList<>();
    /** Inventory name (translation key or custom name) to the name shown instead. */
    public static final Map<String, String> nameOverrides = new LinkedHashMap<>();

    private static Path file;

    private HoloConfig() {
    }

    public static synchronized void load(Path configDir) {
        file = configDir.resolve("holoinventory.properties");
        reload();
    }

    public static synchronized void reload() {
        if (file == null) return;
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(in);
            } catch (IOException | IllegalArgumentException e) {
                return; // keep what is in memory and leave the broken file for its owner to fix
            }
        }
        renderScaling = number(p, "renderScaling", renderScaling);
        colorEnable = bool(p, "colorEnable", colorEnable);
        colorAlpha = integer(p, "colorAlpha", colorAlpha);
        colorRed = integer(p, "colorRed", colorRed);
        colorGreen = integer(p, "colorGreen", colorGreen);
        colorBlue = integer(p, "colorBlue", colorBlue);
        keyMode = integer(p, "keyMode", keyMode);
        keyState = bool(p, "keyState", keyState);
        renderName = bool(p, "renderName", renderName);
        renderText = bool(p, "renderText", renderText);
        renderSuffixDarkened = bool(p, "renderSuffixDarkened", renderSuffixDarkened);
        renderThirdPerson = bool(p, "renderThirdPerson", renderThirdPerson);
        renderMultiple = bool(p, "renderMultiple", renderMultiple);
        enableEntities = bool(p, "enableEntities", enableEntities);
        syncFreq = integer(p, "syncFreq", syncFreq);
        enableStacking = bool(p, "enableStacking", enableStacking);
        mode = integer(p, "mode", mode);
        cycle = integer(p, "cycle", cycle);
        rotateItems = bool(p, "rotateItems", rotateItems);
        debug = bool(p, "debug", debug);
        filterItemsByNEI = bool(p, "filterItemsByNEI", filterItemsByNEI);
        list(p, "bannedTiles", bannedTiles);
        list(p, "bannedEntities", bannedEntities);
        if (p.containsKey("overrideNameThings")) {
            nameOverrides.clear();
            for (String entry : p.getProperty("overrideNameThings").split(";")) {
                int hash = entry.indexOf('#');
                if (hash > 0) nameOverrides.put(decode(entry.substring(0, hash)), decode(entry.substring(hash + 1)));
            }
        }
        save();
    }

    public static synchronized void save() {
        if (file == null) return;
        List<String> overrides = new ArrayList<>();
        nameOverrides.forEach((name, shown) -> overrides.add(encode(name) + "#" + encode(shown)));
        String text = "# HoloInventory\n"
                + "# Visual scale factor\nrenderScaling=" + renderScaling + "\n"
                + "# A background colour behind the hologram, and its red, green, blue and alpha (0-255)\n"
                + "colorEnable=" + colorEnable + "\ncolorAlpha=" + colorAlpha + "\ncolorRed=" + colorRed
                + "\ncolorGreen=" + colorGreen + "\ncolorBlue=" + colorBlue + "\n"
                + "# 0: always shown. 1: the key toggles. 2: shown while the key is held. 3: hidden while it is held.\n"
                + "keyMode=" + keyMode + "\n# The last toggle state\nkeyState=" + keyState + "\n"
                + "# The inventory's name above the hologram\nrenderName=" + renderName + "\n"
                + "# Stack sizes on the items\nrenderText=" + renderText + "\n"
                + "# Grey letters after large stack sizes\nrenderSuffixDarkened=" + renderSuffixDarkened + "\n"
                + "renderThirdPerson=" + renderThirdPerson + "\n"
                + "# More than one model for larger stacks\nrenderMultiple=" + renderMultiple + "\n"
                + "# Minecarts, chest boats and villagers\nenableEntities=" + enableEntities + "\n"
                + "# Seconds between updates for entities\nsyncFreq=" + syncFreq + "\n"
                + "# Show equal stacks as one\nenableStacking=" + enableStacking + "\n"
                + "# 0: all. 1: sorted by count. 2-6: the 1, 3, 5, 7 or 9 largest stacks.\nmode=" + mode + "\n"
                + "# Above 0: show one stack at a time, for this many ticks each\ncycle=" + cycle + "\n"
                + "rotateItems=" + rotateItems + "\ndebug=" + debug + "\n"
                + "# While NEI's inventory search is on, show only the stacks that match it\n"
                + "filterItemsByNEI=" + filterItemsByNEI + "\n"
                + "# Block entities and entities with no hologram (ids, separated by ;). See /holoinventory ban\n"
                + "bannedTiles=" + escape(String.join(";", bannedTiles)) + "\n"
                + "bannedEntities=" + escape(String.join(";", bannedEntities)) + "\n"
                + "# name#shown name, separated by ;. See /holoinventory overrideName\n"
                + "overrideNameThings=" + escape(String.join(";", overrides)) + "\n";
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                out.write(text);
            }
        } catch (IOException e) {
            // the settings stay in memory; the next save tries again
        }
    }

    /** A name in overrideNameThings: its own # and ; would otherwise be read as separators. */
    private static String encode(String s) {
        return s.replace("%", "%25").replace("#", "%23").replace(";", "%3B").replace('\n', ' ').replace('\r', ' ');
    }

    private static String decode(String s) {
        return s.replace("%23", "#").replace("%3B", ";").replace("%25", "%");
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\n", " ").replace("\r", " ");
    }

    private static void list(Properties p, String key, List<String> into) {
        String value = p.getProperty(key);
        if (value == null) return;
        into.clear();
        Arrays.stream(value.split(";")).map(String::trim).filter(s -> !s.isEmpty()).forEach(into::add);
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        if (v == null) return fallback;
        v = v.trim();
        return v.equalsIgnoreCase("true") || !v.equalsIgnoreCase("false") && fallback;
    }

    private static int integer(Properties p, String key, int fallback) {
        try {
            return Integer.parseInt(p.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double number(Properties p, String key, double fallback) {
        try {
            double d = Double.parseDouble(p.getProperty(key, "").trim());
            return Double.isFinite(d) ? d : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
