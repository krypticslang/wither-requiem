package com.witherrequiem.net;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.client.ClientHooks;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.server.ServerSpectate;
import com.witherrequiem.GhostPerk;
import com.witherrequiem.server.GhostPerks;
import com.witherrequiem.server.Possession;
import net.minecraft.network.chat.Component;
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

/** Server-authoritative spectator actions and cinematic updates. */
public final class Net {
    private static final String VERSION = "11";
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
        CHANNEL.registerMessage(17, FinaleMsg.class, FinaleMsg::encode, FinaleMsg::decode, FinaleMsg::handle, toClient);
        CHANNEL.registerMessage(18, CreditsMsg.class, CreditsMsg::encode, CreditsMsg::decode, CreditsMsg::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(6, TargetsMsg.class, TargetsMsg::encode, TargetsMsg::decode, TargetsMsg::handle, toClient);
        CHANNEL.registerMessage(9, SpeakersMsg.class, SpeakersMsg::encode, SpeakersMsg::decode, SpeakersMsg::handle, toClient);
        CHANNEL.registerMessage(8, StatsRequestMsg.class, StatsRequestMsg::encode, StatsRequestMsg::decode, StatsRequestMsg::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(7, SpectateMsg.class, SpectateMsg::encode, SpectateMsg::decode, SpectateMsg::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        var toServer = Optional.of(NetworkDirection.PLAY_TO_SERVER);
        CHANNEL.registerMessage(10, PerkCast.class, PerkCast::encode, PerkCast::decode, PerkCast::handle, toServer);
        CHANNEL.registerMessage(11, PerkFeedback.class, PerkFeedback::encode, PerkFeedback::decode, PerkFeedback::handle, toClient);
        CHANNEL.registerMessage(12, PerkState.class, PerkState::encode, PerkState::decode, PerkState::handle, toClient);
        CHANNEL.registerMessage(13, PilotInput.class, PilotInput::encode, PilotInput::decode, PilotInput::handle, toServer);
        CHANNEL.registerMessage(14, SpiritVisual.class, SpiritVisual::encode, SpiritVisual::decode, SpiritVisual::handle, toClient);
        CHANNEL.registerMessage(15, DragonSong.class, DragonSong::encode, DragonSong::decode, DragonSong::handle, toClient);
        CHANNEL.registerMessage(16, ToxinZone.class, ToxinZone::encode, ToxinZone::decode, ToxinZone::handle, toClient);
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
    public record PlayerStat(UUID id, String name, int damage, int aliveSeconds, boolean dead, Component cause) {}

    public record GameOverMsg(StormStat storm, List<PlayerStat> players) {
        void encode(FriendlyByteBuf b) {
            b.writeBoolean(storm.present()); b.writeVarInt(storm.phase()); b.writeVarInt(storm.maxPhase());
            b.writeVarInt(storm.hpPercent()); b.writeVarInt(storm.fightSeconds());
            b.writeVarInt(players.size());
            for (PlayerStat p : players) {
                b.writeUUID(p.id()); b.writeUtf(p.name(), 64); b.writeVarInt(p.damage()); b.writeVarInt(p.aliveSeconds());
                b.writeBoolean(p.dead()); b.writeComponent(p.cause());
            }
        }
        static GameOverMsg decode(FriendlyByteBuf b) {
            StormStat s = new StormStat(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
            int n = Math.min(b.readVarInt(), 32);
            List<PlayerStat> l = new ArrayList<>();
            for (int i = 0; i < n; i++)
                l.add(new PlayerStat(b.readUUID(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readComponent()));
            return new GameOverMsg(s, l);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onGameOver(this)); }
    }

    /** The credits of a run that is over: won or lost, with everyone's numbers, the detailed ones in the same order. */
    public record FinaleMsg(boolean good, GameOverMsg stats, List<long[]> numbers) {
        void encode(FriendlyByteBuf b) {
            b.writeBoolean(good);
            stats.encode(b);
            b.writeVarInt(numbers.size());
            for (long[] n : numbers) b.writeLongArray(n);
        }
        static FinaleMsg decode(FriendlyByteBuf b) {
            boolean good = b.readBoolean();
            var stats = GameOverMsg.decode(b);
            var numbers = new ArrayList<long[]>();
            for (int i = Math.min(b.readVarInt(), 32); i > 0; i--) numbers.add(b.readLongArray());
            return new FinaleMsg(good, stats, numbers);
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onFinale(this)); }
    }

    /** From a dead player of a wiped run: roll the credits. */
    public record CreditsMsg() {
        void encode(FriendlyByteBuf b) {}
        static CreditsMsg decode(FriendlyByteBuf b) { return new CreditsMsg(); }
        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> com.witherrequiem.server.Finale.request(c.get().getSender()));
            c.get().setPacketHandled(true);
        }
    }

    /** kind: 0 = player, 1 = Wither Storm. */
    public record Target(int entityId, UUID id, String name, int kind, int hp, int stormDist, ResourceLocation dimension, int maxHp, int absorption) {}

    public record TargetsMsg(List<Target> targets) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(targets.size());
            for (Target t : targets) { b.writeVarInt(t.entityId()); b.writeUUID(t.id()); b.writeUtf(t.name(), 64); b.writeByte(t.kind()); b.writeVarInt(t.hp()); b.writeVarInt(t.stormDist() + 1);
                b.writeResourceLocation(t.dimension()); b.writeVarInt(t.maxHp()); b.writeVarInt(t.absorption()); }
        }
        static TargetsMsg decode(FriendlyByteBuf b) {
            return new TargetsMsg(b.readList(buf -> new Target(buf.readVarInt(), buf.readUUID(), buf.readUtf(64),
                    buf.readByte(), buf.readVarInt(), buf.readVarInt() - 1, buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt())));
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onTargets(this)); }
    }

    public record PerkCast(GhostPerk perk, int target, float yaw, float pitch) {
        public PerkCast(GhostPerk perk, int target) { this(perk, target, 0, 0); }
        void encode(FriendlyByteBuf b) { b.writeEnum(perk); b.writeVarInt(target); b.writeFloat(yaw); b.writeFloat(pitch); }
        static PerkCast decode(FriendlyByteBuf b) { return new PerkCast(b.readEnum(GhostPerk.class), b.readVarInt(), b.readFloat(), b.readFloat()); }
        void handle(Supplier<NetworkEvent.Context> c) {
            var ctx = c.get();
            ctx.enqueueWork(() -> { if (ctx.getSender() != null) GhostPerks.cast(ctx.getSender(), perk, target, yaw, pitch); });
            ctx.setPacketHandled(true);
        }
    }

    public record PilotInput(int keys, float yaw, float pitch) {
        void encode(FriendlyByteBuf b) { b.writeByte(keys); b.writeFloat(yaw); b.writeFloat(pitch); }
        static PilotInput decode(FriendlyByteBuf b) { return new PilotInput(b.readUnsignedByte(), b.readFloat(), b.readFloat()); }
        void handle(Supplier<NetworkEvent.Context> c) {
            var ctx = c.get();
            ctx.enqueueWork(() -> { if (ctx.getSender() != null) Possession.input(ctx.getSender(), keys, yaw, pitch); });
            ctx.setPacketHandled(true);
        }
    }

    public record PerkFeedback(Component text) {
        void encode(FriendlyByteBuf b) { b.writeComponent(text); }
        static PerkFeedback decode(FriendlyByteBuf b) { return new PerkFeedback(b.readComponent()); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.onFeedback(text)); }
    }

    public record PerkState(boolean eligible, int[] cooldowns, int pilotId, int pilotTicks, int powerTicks, int powerMax) {
        void encode(FriendlyByteBuf b) {
            b.writeBoolean(eligible);
            for (int seconds : cooldowns) b.writeVarInt(seconds);
            b.writeVarInt(pilotId); b.writeVarInt(pilotTicks); b.writeVarInt(powerTicks); b.writeVarInt(powerMax);
        }
        static PerkState decode(FriendlyByteBuf b) {
            boolean ok = b.readBoolean(); int[] seconds = new int[GhostPerk.values().length];
            for (int i = 0; i < seconds.length; i++) seconds[i] = b.readVarInt();
            return new PerkState(ok, seconds, b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
        }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.perks(this)); }
    }

    /** Where a toxin landed: the client draws a fading area marker of this radius for a few seconds. */
    public record ToxinZone(double x, double y, double z, float radius, int ticks) {
        void encode(FriendlyByteBuf b) { b.writeDouble(x); b.writeDouble(y); b.writeDouble(z); b.writeFloat(radius); b.writeVarInt(ticks); }
        static ToxinZone decode(FriendlyByteBuf b) { return new ToxinZone(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readVarInt()); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.zone(this)); }
    }

    public record SpiritVisual(int entity, int kind, int ticks) {
        void encode(FriendlyByteBuf b) { b.writeVarInt(entity); b.writeByte(kind); b.writeVarInt(ticks); }
        static SpiritVisual decode(FriendlyByteBuf b) { return new SpiritVisual(b.readVarInt(), b.readByte(), b.readVarInt()); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.visual(this)); }
    }

    public record DragonSong(boolean active) {
        void encode(FriendlyByteBuf b) { b.writeBoolean(active); }
        static DragonSong decode(FriendlyByteBuf b) { return new DragonSong(b.readBoolean()); }
        void handle(Supplier<NetworkEvent.Context> c) { client(c, () -> ClientHooks.dragon(active)); }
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
