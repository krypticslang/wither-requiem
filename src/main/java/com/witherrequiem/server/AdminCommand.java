package com.witherrequiem.server;

import com.mojang.brigadier.context.CommandContext;
import com.witherrequiem.WitherRequiem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** To put a run right from the server's console or as an operator: /requiem estado | revivir | reabrir | reiniciar | limpiar. */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class AdminCommand {
    private AdminCommand() {}

    private static void say(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), true);
    }

    @SubscribeEvent public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("requiem").requires(s -> s.hasPermission(2))
                .then(Commands.literal("estado").executes(AdminCommand::state))
                .then(Commands.literal("revivir").then(Commands.argument("jugadores", EntityArgument.players()).executes(AdminCommand::revive)))
                .then(Commands.literal("reabrir").requires(s -> s.hasPermission(3)).executes(ctx -> {
                    Finale.reopen(ctx.getSource().getServer());
                    ServerEvents.rearm();
                    say(ctx, "Servidor reabierto: se puede volver a entrar.");
                    return 1;
                }))
                // For after the rehearsals: the run is counted again from nothing.
                .then(Commands.literal("reiniciar").requires(s -> s.hasPermission(3)).executes(ctx -> {
                    var server = ctx.getSource().getServer();
                    Finale.reopen(server);
                    ServerEvents.rearm();
                    RoundStats.reset();
                    Storms.reset();
                    server.getPlayerList().getPlayers().forEach(RoundStats::join);
                    say(ctx, "Partida reiniciada: servidor abierto y estadisticas de la partida en cero (las del mundo no se borran).");
                    return 1;
                }))
                .then(Commands.literal("limpiar").executes(ctx -> {
                    int gone = 0;
                    for (var level : ctx.getSource().getServer().getAllLevels()) {
                        var loose = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                        for (var entity : level.getAllEntities())
                            if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) loose.add(entity);
                        loose.forEach(net.minecraft.world.entity.Entity::discard);
                        gone += loose.size();
                    }
                    say(ctx, "Borrados " + gone + " objetos y orbes tirados en el suelo.");
                    return gone;
                })));
    }

    private static int state(CommandContext<CommandSourceStack> ctx) {
        var server = ctx.getSource().getServer();
        var storm = Storms.find(server);
        say(ctx, "Servidor: " + (Finale.shut(server) ? "CERRADO (todos murieron; usa /requiem reabrir)" : "abierto"));
        say(ctx, "Tormenta: " + (storm == null ? "no esta cargada" : "fase " + Storms.phaseOf(storm) + ", vida " + Math.round(storm.getHealth()) + "/" + Math.round(storm.getMaxHealth())));
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            say(ctx, p.getGameProfile().getName() + ": " + (ServerEvents.living(p) ? "vivo" : "muerto") + ", "
                    + p.gameMode.getGameModeForPlayer().getName() + ", " + p.blockPosition().toShortString() + " en " + p.level().dimension().location().getPath());
        say(ctx, "Conectados: " + server.getPlayerCount() + " · rendimiento: " + String.format("%.1f", server.getAverageTickTime()) + " ms por tick (50 es el limite)");
        return 1;
    }

    private static int revive(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int done = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "jugadores")) {
            if (p.isDeadOrDying()) {
                say(ctx, p.getGameProfile().getName() + " sigue en la pantalla de muerte: que pulse Espectar y repite el comando.");
                continue;
            }
            Possession.release(p);
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(false);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            ServerEvents.revive(p.getUUID());
            say(ctx, p.getGameProfile().getName() + " revivido.");
            done++;
        }
        if (done > 0) Finale.reopen(ctx.getSource().getServer());
        return done;
    }
}
