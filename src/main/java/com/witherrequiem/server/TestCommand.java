package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.death.DeathCategory;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.net.Net;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Op-only test helpers:
 * /lastman, /bannertest, /cdtest victory|gameover|phase [n]|chat
 */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class TestCommand {
    private TestCommand() {}

    private static DeathInfo fakeWither(ServerPlayer p, UUID victim, String name) {
        return new DeathInfo(victim, name, "minecraft:mob_attack", DeathCategory.WITHER,
                new ResourceLocation("minecraft", "wither_skeleton"), EntityType.WITHER_SKELETON.getDescription(), false, null,
                Component.translatable("death.attack.mob", name, EntityType.WITHER_SKELETON.getDescription()), 0);
    }

    private static int sendPhase(CommandSourceStack src, int n) {
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.PhaseMsg(n, Storms.maxPhase()));
        src.sendSuccess(() -> Component.literal("Fase " + n + " enviada a todos los jugadores."), false);
        return Command.SINGLE_SUCCESS;
    }

    /** Plays your own microphone back through the ghost / radio filter so one player can test the voice path. */
    private static int voice(CommandSourceStack src, String mode) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        Voice.setLoopback(p.getUUID(), mode);
        src.sendSuccess(() -> Component.literal(mode == null ? "Prueba de voz desactivada." : "Prueba de voz '" + mode + "': habla y te oirás con el filtro."), false);
        return Command.SINGLE_SUCCESS;
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        var d = e.getDispatcher();
        d.register(Commands.literal("lastman").requires(s -> s.hasPermission(2)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.LastManMsg(p.getUUID(), p.getGameProfile().getName()));
            return Command.SINGLE_SUCCESS;
        }));
        d.register(Commands.literal("bannertest").requires(s -> s.hasPermission(2)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.AnnounceMsg(fakeWither(p, UUID.randomUUID(), "Cryptic")));
            return Command.SINGLE_SUCCESS;
        }));
        d.register(Commands.literal("cdtest").requires(s -> s.hasPermission(2))
                .then(Commands.literal("victory").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.VictoryMsg(List.of(new Net.Named(p.getUUID(), p.getGameProfile().getName()))));
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("gameover").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.GameOverMsg(
                            new Net.StormStat(true, 3, Storms.maxPhase(), 62, 754),
                            List.of(new Net.PlayerStat(p.getUUID(), p.getGameProfile().getName(), 1840, 612, true, "fue masticado por la Tormenta Wither"),
                                    new Net.PlayerStat(UUID.randomUUID(), "Cryptic", 920, 480, true, "se marchitó"))));
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("phase")
                        .executes(ctx -> sendPhase(ctx.getSource(), 1))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 12))
                                .executes(ctx -> sendPhase(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "n")))))
                .then(Commands.literal("voice")
                        .then(Commands.literal("ghost").executes(ctx -> voice(ctx.getSource(), "ghost")))
                        .then(Commands.literal("radio").executes(ctx -> voice(ctx.getSource(), "radio")))
                        .then(Commands.literal("off").executes(ctx -> voice(ctx.getSource(), null)))
                        .then(Commands.literal("status").executes(ctx -> {
                            for (String line : Voice.status(ctx.getSource().getServer()))
                                ctx.getSource().sendSuccess(() -> Component.literal("§7" + line), false);
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("plugin").executes(ctx -> {
                            Voice.setEnabled(!Voice.enabled());
                            ctx.getSource().sendSuccess(() -> Component.literal("Plugin de voz: " + (Voice.enabled() ? "ACTIVO" : "DESACTIVADO (voz normal de Simple Voice Chat)")), false);
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("debug").executes(ctx -> {
                            Voice.setDebug(!Voice.debug());
                            ctx.getSource().sendSuccess(() -> Component.literal("Depuración de voz: " + (Voice.debug() ? "ON (mira logs/latest.log)" : "OFF")), false);
                            return Command.SINGLE_SUCCESS;
                        })))
                .then(Commands.literal("chat").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    UUID fake = UUID.randomUUID();
                    Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.AnnounceMsg(fakeWither(p, fake, "Cryptic")));
                    ctx.getSource().getServer().getPlayerList().broadcastSystemMessage(
                            Component.translatable("death.attack.mob", "Cryptic", EntityType.WITHER_SKELETON.getDescription()), false);
                    ctx.getSource().getServer().getPlayerList().broadcastSystemMessage(
                            Component.translatable("death.attack.mob", "Pepe", EntityType.ZOMBIE.getDescription()), false);
                    return Command.SINGLE_SUCCESS;
                })));
    }
}
