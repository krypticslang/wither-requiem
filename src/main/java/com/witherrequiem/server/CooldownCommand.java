package com.witherrequiem.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.witherrequiem.GhostPerk;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

final class CooldownCommand {
    private static final List<GhostPerk> ALL = List.of(GhostPerk.values());

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        var reset = Commands.literal("reset").executes(ctx ->
                change(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), ALL, 0));
        var set = Commands.literal("set");
        addScope(reset, set, "all", ALL);
        for (GhostPerk perk : ALL) addScope(reset, set, perk.id, List.of(perk));

        var status = Commands.literal("status");
        forPlayers(status, (ctx, players) -> status(ctx.getSource(), players));
        return Commands.literal("cooldown").then(reset).then(set).then(status);
    }

    private static void addScope(LiteralArgumentBuilder<CommandSourceStack> reset, LiteralArgumentBuilder<CommandSourceStack> set,
                                 String name, List<GhostPerk> perks) {
        var resetScope = Commands.literal(name);
        forPlayers(resetScope, (ctx, players) -> change(ctx.getSource(), players, perks, 0));
        reset.then(resetScope);

        var seconds = Commands.argument("seconds", IntegerArgumentType.integer(0));
        forPlayers(seconds, (ctx, players) -> change(ctx.getSource(), players, perks, IntegerArgumentType.getInteger(ctx, "seconds")));
        set.then(Commands.literal(name).then(seconds));
    }

    private static void forPlayers(ArgumentBuilder<CommandSourceStack, ?> node,
                                   BiFunction<CommandContext<CommandSourceStack>, Collection<ServerPlayer>, Integer> action) {
        node.executes(ctx -> action.apply(ctx, List.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("players", EntityArgument.players())
                        .executes(ctx -> action.apply(ctx, EntityArgument.getPlayers(ctx, "players"))));
    }

    private static int change(CommandSourceStack source, Collection<ServerPlayer> players, List<GhostPerk> perks, int seconds) {
        for (ServerPlayer player : players) GhostPerks.setCooldown(player, perks, seconds);
        Component scope = perks.size() == 1 ? name(perks.get(0)) : Component.translatable("witherrequiem.test.cooldown.all");
        Component who = players.size() == 1 ? players.iterator().next().getDisplayName()
                : Component.translatable("witherrequiem.test.cooldown.players", players.size());
        source.sendSuccess(() -> Component.translatable("witherrequiem.test.cooldown.changed", who, scope, time(seconds)), false);
        return players.size();
    }

    private static int status(CommandSourceStack source, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            var line = player.getDisplayName().copy();
            int[] remaining = GhostPerks.remainingSeconds(player);
            for (GhostPerk perk : ALL) {
                line.append("  •  ").append(name(perk)).append(" ").append(time(remaining[perk.ordinal()]));
            }
            source.sendSuccess(() -> line, false);
        }
        return players.size();
    }

    private static Component time(int seconds) {
        return seconds == 0 ? Component.translatable("witherrequiem.test.cooldown.ready")
                : Component.literal(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
    }

    private static Component name(GhostPerk perk) { return Component.translatable("witherrequiem.ability." + perk.id); }

    private CooldownCommand() {}
}
