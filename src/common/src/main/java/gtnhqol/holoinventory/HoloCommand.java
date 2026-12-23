package gtnhqol.holoinventory;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
//#if >=26.4
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
//#endif
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/** /holoinventory, with the subcommands and messages of GTNH HoloInventory. */
public final class HoloCommand {

    private static final String NAME = "holoinventory";

    private HoloCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(NAME)
                .executes(HoloCommand::help)
                .then(Commands.literal("help").executes(HoloCommand::help))
                .then(Commands.literal("reset").executes(HoloCommand::reset))
                .then(Commands.literal("reload").executes(HoloCommand::reload))
                .then(Commands.literal("overrideName")
                        .executes(c -> overrideName(c, ""))
                        .then(Commands.argument("name", text())
                                .executes(c -> overrideName(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("ban").executes(HoloCommand::ban))
                .then(Commands.literal("unban")
                        .executes(HoloCommand::listBans)
                        .then(Commands.argument("thing", text())
                                .suggests(banSuggestions())
                                .executes(c -> unban(c, StringArgumentType.getString(c, "thing")))))
                // the original took its subcommands in any case and showed the help for anything else
                .then(Commands.argument("words", text()).executes(HoloCommand::anyCase)));
    }

    private static int anyCase(CommandContext<CommandSourceStack> c) {
        String[] words = StringArgumentType.getString(c, "words").trim().split("\\s+", 2);
        String rest = words.length > 1 ? words[1] : "";
        return switch (words[0].toLowerCase(Locale.ROOT)) {
            case "reset" -> reset(c);
            case "reload" -> reload(c);
            case "overridename" -> overrideName(c, rest);
            case "ban" -> ban(c);
            case "unban" -> rest.isEmpty() ? listBans(c) : unban(c, rest.split("\\s+")[0]);
            default -> help(c);
        };
    }

    /** The rest of the line. From 26.4 on the game only sends clients its own string arguments. */
    private static ArgumentType<String> text() {
        //#if >=26.4
        return StringArgument.greedyString();
        //#else
        return StringArgumentType.greedyString();
        //#endif
    }

    private static SuggestionProvider<CommandSourceStack> banSuggestions() {
        //#if >=26.4
        return ((ServerOnlyCustomSuggestion) (server, c, builder) -> {
            // suggestions are asked for with their own kind of source, not the one commands run with
            if (server.isSingleplayer() || CommandPermissionLevels.LEVEL_GAMEMASTERS.check(c.getSource().permissions())) {
                suggestBans(builder);
            }
            return builder.buildFuture();
        }).toBrigadier();
        //#else
        return (c, builder) -> {
            if (isOp(c.getSource())) suggestBans(builder);
            return builder.buildFuture();
        };
        //#endif
    }

    private static void suggestBans(SuggestionsBuilder builder) {
        for (String ban : bans()) {
            if (ban.startsWith(builder.getRemaining())) builder.suggest(ban);
        }
    }

    private static boolean isOp(CommandSourceStack source) {
        if (source.getServer().isSingleplayer()) return true;
        //#if >=26.4
        return CommandPermissionLevels.LEVEL_GAMEMASTERS.check(source.permissions());
        //#elif >=26.1.2
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions());
        //#else
        return source.hasPermission(2);
        //#endif
    }

    private static List<String> bans() {
        List<String> all = new ArrayList<>(HoloConfig.bannedEntities);
        all.addAll(HoloConfig.bannedTiles);
        return all;
    }

    private static void say(CommandContext<CommandSourceStack> c, Component message) {
        c.getSource().sendSuccess(() -> message, false);
    }

    private static void say(CommandContext<CommandSourceStack> c, String text, ChatFormatting color) {
        say(c, Component.literal(text).withStyle(color));
    }

    private static int help(CommandContext<CommandSourceStack> c) {
        Component rule = Component.literal("-----------------------------------------------------")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH);
        say(c, rule);
        say(c, "           HoloInventory By Dries007", ChatFormatting.GOLD);
        line(c, "reset ", " - Clears the client cache");
        line(c, "reload ", " - Reloads the server config");
        line(c, "overrideName <new Name> ", " - Give a holo name to the next inventory you right click");
        line(c, "ban ", " - Stops rendering hologram for the next inventory you right click");
        line(c, "unban <name> ", "  -> Unban an inventory");
        say(c, "Pro tip: Use tab completion!", ChatFormatting.GOLD);
        say(c, rule);
        return 1;
    }

    private static void line(CommandContext<CommandSourceStack> c, String command, String explanation) {
        MutableComponent line = Component.literal("/" + NAME + " " + command).withStyle(ChatFormatting.YELLOW);
        say(c, line.append(Component.literal(explanation).withStyle(ChatFormatting.GRAY)));
    }

    private static ServerPlayer player(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = c.getSource().getPlayer();
        if (player == null) say(c, "You can't use this as the server...", ChatFormatting.RED);
        return player;
    }

    private static void clearClient(ServerPlayer player) {
        HoloInventory.toPlayer.accept(player, Packets.Message.reset());
        HoloServer.resend(player);
    }

    private static int reset(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = player(c);
        if (player == null) return 0;
        clearClient(player);
        say(c, "Cleared client cache", ChatFormatting.GREEN);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = c.getSource().getPlayer();
        if (player != null) clearClient(player);
        if (isOp(c.getSource())) HoloConfig.reload();
        say(c, "Reloading request sent to server", ChatFormatting.GREEN);
        return 1;
    }

    private static int overrideName(CommandContext<CommandSourceStack> c, String given) {
        ServerPlayer player = player(c);
        if (player == null) return 0;
        String name = given.trim();
        if (name.isEmpty()) {
            say(c, "Give a name, can contain spaces.", ChatFormatting.RED);
            return 0;
        }
        say(c, Component.literal("Right click a block or entity to override the hologram name on that type to ")
                .withStyle(ChatFormatting.GREEN)
                .append(Component.literal(name).withStyle(ChatFormatting.GOLD)));
        HoloServer.overrideUsers.put(player.getUUID(), name);
        return 1;
    }

    private static int ban(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = player(c);
        if (player == null) return 0;
        if (!isOp(c.getSource())) {
            say(c, "You are not opped. Ban stuff in SSP to block it client side.", ChatFormatting.RED);
            return 0;
        }
        HoloServer.banUsers.add(player.getUUID());
        say(c, "Right click a block or entity to stop rendering the hologram on that type.", ChatFormatting.GREEN);
        return 1;
    }

    private static boolean mayUnban(CommandContext<CommandSourceStack> c) {
        if (isOp(c.getSource())) return true;
        say(c, "You are not opped. Unban stuff in SSP to unblock it client side.", ChatFormatting.RED);
        say(c, "If you think this ban is stupid, ask a server admin to remove it.", ChatFormatting.RED);
        return false;
    }

    private static int listBans(CommandContext<CommandSourceStack> c) {
        if (!mayUnban(c)) return 0;
        List<String> all = bans();
        if (all.isEmpty()) {
            say(c, "You didn't ban any inventories yet...", ChatFormatting.RED);
        } else {
            String last = all.remove(all.size() - 1);
            String joined = all.isEmpty() ? last : String.join(", ", all) + " and " + last;
            say(c, "A list of all banned inventories : " + joined, ChatFormatting.GREEN);
        }
        return 1;
    }

    private static int unban(CommandContext<CommandSourceStack> c, String given) {
        if (!mayUnban(c)) return 0;
        String thing = given.trim();
        if (!bans().contains(thing)) {
            say(c, "That thing is not on any banlist I know of...", ChatFormatting.RED);
            return 0;
        }
        HoloConfig.bannedEntities.remove(thing);
        HoloConfig.bannedTiles.remove(thing);
        HoloConfig.save();
        say(c, Component.literal("Successfully unbanned ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(thing).withStyle(ChatFormatting.GOLD)));
        return 1;
    }
}
