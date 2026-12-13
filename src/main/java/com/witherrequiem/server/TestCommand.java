package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.death.DeathCategory;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.net.Net;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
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
        src.sendSuccess(() -> Component.translatable("witherrequiem.test.phase", n), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int preview(CommandSourceStack src, boolean good) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), Finale.message(src.getServer(), good));
        return Command.SINGLE_SUCCESS;
    }

    /** Plays your own microphone back through the ghost / radio filter so one player can test the voice path. */
    private static int voice(CommandSourceStack src, String mode) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        Voice.setLoopback(p.getUUID(), mode);
        src.sendSuccess(() -> mode == null ? Component.translatable("witherrequiem.test.voice.off")
                : Component.translatable("witherrequiem.test.voice.on", mode), false);
        return Command.SINGLE_SUCCESS;
    }

    /** Spawns your own decoy three blocks in front of you, so one player can see what the others would see. */
    private static int fxDecoy(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        var copy = com.witherrequiem.SpiritContent.DECOY.get().create(p.serverLevel());
        if (copy == null) return 0;
        copy.copyPlayer(p);
        var look = p.getLookAngle(); double len = Math.max(.001, Math.hypot(look.x, look.z));
        copy.moveTo(p.getX() + look.x / len * 3, p.getY(), p.getZ() + look.z / len * 3, p.getYRot() + 180, 0);
        copy.setYHeadRot(p.getYRot() + 180);
        p.serverLevel().addFreshEntity(copy);
        PerkFx.decoy(copy);
        src.sendSuccess(() -> Component.translatable("witherrequiem.test.fx.decoy"), false);
        return Command.SINGLE_SUCCESS;
    }
    private static int fxToxin(CommandSourceStack src, java.util.Collection<? extends net.minecraft.world.entity.Entity> targets) {
        int n = 0;
        for (var t : targets) if (t instanceof net.minecraft.world.entity.LivingEntity living) { SpiritCombat.infect(living); n++; }
        int count = n;
        src.sendSuccess(() -> Component.translatable("witherrequiem.test.fx.toxin", count), false);
        return n;
    }
    private static int fxShield(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        SpiritCombat.shields(p); PerkFx.shield(p);
        src.sendSuccess(() -> Component.translatable("witherrequiem.test.fx.shield"), false);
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
        d.register(Commands.literal("reabrir").requires(s -> s.hasPermission(3)).executes(ctx -> {
            Finale.reopen(ctx.getSource().getServer());
            ServerEvents.rearm();
            ctx.getSource().sendSuccess(() -> Component.translatable("witherrequiem.finale.reopened"), true);
            return Command.SINGLE_SUCCESS;
        }));
        d.register(Commands.literal("bannertest").requires(s -> s.hasPermission(2)).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.AnnounceMsg(fakeWither(p, UUID.randomUUID(), "Cryptic")));
            return Command.SINGLE_SUCCESS;
        }));
        d.register(Commands.literal("cdtest").requires(s -> s.hasPermission(2))
                .then(CooldownCommand.build())
                .then(Commands.literal("fx")
                        .then(Commands.literal("decoy").executes(ctx -> fxDecoy(ctx.getSource())))
                        .then(Commands.literal("shield").executes(ctx -> fxShield(ctx.getSource())))
                        .then(Commands.literal("toxin")
                                .executes(ctx -> fxToxin(ctx.getSource(), List.of(ctx.getSource().getEntityOrException())))
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(ctx -> fxToxin(ctx.getSource(), EntityArgument.getEntities(ctx, "targets"))))))
                .then(Commands.literal("victory").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.VictoryMsg(List.of(new Net.Named(p.getUUID(), p.getGameProfile().getName()))));
                    return Command.SINGLE_SUCCESS;
                }))
                // A look at either ending: nobody is put out and nothing is locked.
                .then(Commands.literal("final")
                        .then(Commands.literal("bueno").executes(ctx -> preview(ctx.getSource(), true)))
                        .then(Commands.literal("malo").executes(ctx -> preview(ctx.getSource(), false))))
                .then(Commands.literal("gameover").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.GameOverMsg(
                            new Net.StormStat(true, 3, Storms.maxPhase(), 62, 754),
                            List.of(new Net.PlayerStat(p.getUUID(), p.getGameProfile().getName(), 1840, 612, true,
                                            Component.translatable("witherrequiem.test.storm_death", p.getDisplayName())),
                                    new Net.PlayerStat(UUID.randomUUID(), "Cryptic", 920, 480, true,
                                            Component.translatable("death.attack.wither", "Cryptic")))));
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
                            for (Component line : Voice.status(ctx.getSource().getServer()))
                                ctx.getSource().sendSuccess(() -> line.copy().withStyle(net.minecraft.ChatFormatting.GRAY), false);
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("plugin").executes(ctx -> {
                            Voice.setEnabled(!Voice.enabled());
                            ctx.getSource().sendSuccess(Voice::pluginStatus, false);
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("debug").executes(ctx -> {
                            Voice.setDebug(!Voice.debug());
                            ctx.getSource().sendSuccess(() -> Component.translatable(Voice.debug()
                                    ? "witherrequiem.voice.debug_on" : "witherrequiem.voice.debug_off"), false);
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
