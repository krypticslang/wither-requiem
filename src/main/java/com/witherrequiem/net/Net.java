package com.witherrequiem.net;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.client.ClientHooks;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.server.ServerSpectate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.witherrequiem.client.SpeakerHud;
import java.util.function.Supplier;

/** Channel: the server decides everything; the only client-to-server packet is a validated spectate request. */
public final class Net {
    private static final String VERSION = "3";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(WitherRequiem.MOD_ID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() {}

    public static void init() {
        var toClient = Optional.of(NetworkDirection.PLAY_TO_CLIENT);
        CHANNEL.registerMessage(0, DeathMsg.class, DeathMsg::encode, DeathMsg::decode, DeathMsg::handle, toClient);
        CHANNEL.registerMessage(1, LastManMsg.class, LastManMsg::encode, LastManMsg::decode, LastManMsg::handle, toClient);
        CHANNEL.registerMessage(2, AnnounceMsg.class, AnnounceMsg::encode, AnnounceMsg::decode, AnnounceMsg::handle, toClient);
        CHANNEL.registerMessage(3, PhaseMsg.class, PhaseMsg::encode, PhaseMsg::decode, PhaseMsg::handle, toClient);
        CHANNEL.registerMessage(4, VictoryMsg.class, VictoryMsg::encode, VictoryMsg::decode, VictoryMsg::handle, toClient);
        CHANNEL.registerMessage(5, GameOverMsg.class, GameOverMsg::encode, GameOverMsg::decode, GameOverMsg::handle, toClient);
        CHANNEL.registerMessage(6, TargetsMsg.class, TargetsMsg::encode, TargetsMsg::decode, TargetsMsg::handle, toClient);
        CHANNEL.registerMessage(9, SpeakersMsg.class, SpeakersMsg::encode, SpeakersMsg::decode, SpeakersMsg::handle, toClient);
        CHANNEL.registerMessage(8, StatsRequestMsg.class, StatsRequestMsg::encode, StatsRequestMsg::decode, StatsRequestMsg::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(7, SpectateMsg.class, SpectateMsg::encode, SpectateMsg::decode, SpectateMsg::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void client(Supplier<NetworkEvent.Context> c, Runnable r) {
        c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> r));
        c.get().setPacketHandled(true);
    }

    public record DeathMsg(DeathInfo info) {
        void encode(FriendlyByteBuf b) { info.write(b); }
        static DeathMsg decode(FriendlyByteBuf b) { return new DeathMsg(DeathInfo.read(b)); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onDeath(info)); }
    }

    public record SpeakersMsg(java.util.List<UUID> ids, java.util.List<String> names) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(ids.size());
            for (int i = 0; i < ids.size(); i++) { b.writeUUID(ids.get(i)); b.writeUtf(names.get(i), 32); }
        }
        static SpeakersMsg decode(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 8);
            java.util.List<UUID> ids = new java.util.ArrayList<>(); java.util.List<String> names = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) { ids.add(b.readUUID()); names.add(b.readUtf(32)); }
            return new SpeakersMsg(ids, names);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> SpeakerHud.set(ids, names)); }
    }

    public record LastManMsg(UUID id, String name) {
        void encode(FriendlyByteBuf b) { b.writeUUID(id); b.writeUtf(name, 64); }
        static LastManMsg decode(FriendlyByteBuf b) { return new LastManMsg(b.readUUID(), b.readUtf(64)); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onLastMan(id, name)); }
    }

    public record AnnounceMsg(DeathInfo info) {
        void encode(FriendlyByteBuf b) { info.write(b); }
        static AnnounceMsg decode(FriendlyByteBuf b) { return new AnnounceMsg(DeathInfo.read(b)); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onAnnounce(info)); }
    }

    public record PhaseMsg(int phase, int max) {
        void encode(FriendlyByteBuf b) { b.writeVarInt(phase); b.writeVarInt(max); }
        static PhaseMsg decode(FriendlyByteBuf b) { return new PhaseMsg(b.readVarInt(), b.readVarInt()); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onPhase(phase, max)); }
    }

    public record Named(UUID id, String name) {}

    public record VictoryMsg(List<Named> heroes) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(heroes.size());
            for (Named n : heroes) { b.writeUUID(n.id()); b.writeUtf(n.name(), 64); }
        }
        static VictoryMsg decode(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 32);
            List<Named> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new Named(b.readUUID(), b.readUtf(64)));
            return new VictoryMsg(l);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onVictory(heroes)); }
    }

    public record StormStat(boolean present, int phase, int maxPhase, int hpPercent, int fightSeconds) {}
    public record PlayerStat(UUID id, String name, int damage, int aliveSeconds, boolean dead, String cause) {}

    public record GameOverMsg(StormStat storm, List<PlayerStat> players) {
        void encode(FriendlyByteBuf b) {
            b.writeBoolean(storm.present()); b.writeVarInt(storm.phase()); b.writeVarInt(storm.maxPhase());
            b.writeVarInt(storm.hpPercent()); b.writeVarInt(storm.fightSeconds());
            b.writeVarInt(players.size());
            for (PlayerStat p : players) {
                b.writeUUID(p.id()); b.writeUtf(p.name(), 64); b.writeVarInt(p.damage()); b.writeVarInt(p.aliveSeconds());
                b.writeBoolean(p.dead()); b.writeUtf(p.cause(), 256);
            }
        }
        static GameOverMsg decode(FriendlyByteBuf b) {
            StormStat s = new StormStat(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
            int n = Math.min(b.readVarInt(), 32);
            List<PlayerStat> l = new ArrayList<>();
            for (int i = 0; i < n; i++)
                l.add(new PlayerStat(b.readUUID(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readUtf(256)));
            return new GameOverMsg(s, l);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onGameOver(this)); }
    }

    /** kind: 0 = player, 1 = Wither Storm. */
    public record Target(int entityId, UUID id, String name, int kind, int hp, int stormDist) {}

    public record TargetsMsg(List<Target> targets) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(targets.size());
            for (Target t : targets) { b.writeVarInt(t.entityId()); b.writeUUID(t.id()); b.writeUtf(t.name(), 64); b.writeByte(t.kind()); b.writeVarInt(t.hp()); b.writeVarInt(t.stormDist() + 1); }
        }
        static TargetsMsg decode(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 64);
            List<Target> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new Target(b.readVarInt(), b.readUUID(), b.readUtf(64), b.readByte(), b.readVarInt(), b.readVarInt() - 1));
            return new TargetsMsg(l);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onTargets(targets)); }
    }

    public record SpectateMsg(int entityId) {
        void encode(FriendlyByteBuf b) { b.writeVarInt(entityId); }
        static SpectateMsg decode(FriendlyByteBuf b) { return new SpectateMsg(b.readVarInt()); }
        void handle(Supplier<NetworkEvent.Context> c) {
            var ctx = c.get();
            ctx.enqueueWork(() -> { if (ctx.getSender() != null) ServerSpectate.handle(ctx.getSender(), entityId); });
            ctx.setPacketHandled(true);
        }
    }

    /** Player asked to see the statistics page (only ever answered with data for that sender). */
    public record StatsRequestMsg() {
        void encode(FriendlyByteBuf b) {}
        static StatsRequestMsg decode(FriendlyByteBuf b) { return new StatsRequestMsg(); }
        void handle(Supplier<NetworkEvent.Context> c) {
            var ctx = c.get();
            ctx.enqueueWork(() -> {
                var p = ctx.getSender();
                if (p != null) CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                        com.witherrequiem.server.RoundStats.build(p.server));
            });
            ctx.setPacketHandled(true);
        }
    }
}
