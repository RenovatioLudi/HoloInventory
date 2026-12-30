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
        // plain words, as the original took them: the subcommand in any case, and anything else shows the help
        dispatcher.register(Commands.literal(NAME)
                .executes(HoloCommand::help)
                .then(Commands.argument("words", text())
                        .suggests(suggestions())
                        .executes(HoloCommand::run)));
    }

    private static int run(CommandContext<CommandSourceStack> c) {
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

    private static SuggestionProvider<CommandSourceStack> suggestions() {
        //#if >=26.4
        return ((ServerOnlyCustomSuggestion) (server, c, builder) -> {
            // suggestions are asked for with their own kind of source, not the one commands run with
            boolean op = server.isSingleplayer()
                    || CommandPermissionLevels.LEVEL_GAMEMASTERS.check(c.getSource().permissions());
            return suggest(op, builder).buildFuture();
        }).toBrigadier();
        //#else
        return (c, builder) -> suggest(isOp(c.getSource()), builder).buildFuture();
        //#endif
    }

    /** What Tab offers: the subcommands the player may use, then the banned things after {@code unban}. */
    private static SuggestionsBuilder suggest(boolean op, SuggestionsBuilder builder) {
        String typed = builder.getRemaining();
        int space = typed.indexOf(' ');
        if (space < 0) {
            matching(builder, op ? List.of("reset", "reload", "overrideName", "ban", "unban")
                    : List.of("reset", "overrideName"));
        } else if (op && typed.substring(0, space).equalsIgnoreCase("unban") && typed.indexOf(' ', space + 1) < 0) {
            builder = builder.createOffset(builder.getStart() + space + 1);
            matching(builder, bans());
        }
        return builder;
    }

    private static void matching(SuggestionsBuilder builder, List<String> from) {
        String typed = builder.getRemaining();
        for (String word : from) {
            if (word.regionMatches(true, 0, typed, 0, typed.length())) builder.suggest(word);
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
