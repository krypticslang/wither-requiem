package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.net.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The two endings of a run. On a wipe a dedicated server is shut at once, so leaving changes nothing; each player rolls the
 * credits when they ask (or on their own after a few minutes), has a while with the numbers and is put out. It opens again
 * from the console (/requiem reabrir). A fallen Storm rolls the credits for everyone, and nobody is put out.
 */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class Finale {
    /** Ticks: how long a wipe waits for the button, how long a lost run is left to watch, the wait after the Storm falls. */
    public static final int FORCED = 20 * 180, WATCH = 20 * 170, VICTORY_WAIT = 20 * 15, GOOD = 20 * 120;
    private static boolean over;
    private static int forced, victory, shelter;
    private static final java.util.Map<UUID, Integer> LEAVING = new java.util.HashMap<>();
    private static final List<UUID> SHELTERED = new ArrayList<>();

    private static final class Lock extends SavedData {
        boolean shut;
        static Lock load(CompoundTag tag) { var l = new Lock(); l.shut = tag.getBoolean("shut"); return l; }
        @Override public CompoundTag save(CompoundTag tag) { tag.putBoolean("shut", shut); return tag; }
    }

    private static Lock lock(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Lock::load, Lock::new, "witherrequiem_end");
    }

    static void wiped(MinecraftServer server) {
        if (over) return;
        over = true;
        forced = FORCED;
        LEAVING.clear();
        if (server.isDedicatedServer()) shut(server, true);
    }

    static void stormFell() {
        if (victory > 0 || shelter > 0) return; // a second head falling must not start it all over
        over = false;
        forced = 0;
        victory = VICTORY_WAIT;
    }

    static boolean shut(MinecraftServer server) { return lock(server).shut; }

    private static void shut(MinecraftServer server, boolean shut) {
        var l = lock(server);
        l.shut = shut;
        l.setDirty();
    }

    public static void reopen(MinecraftServer server) {
        shut(server, false);
        over = false;
        forced = 0;
        LEAVING.clear();
    }

    public static Net.FinaleMsg message(MinecraftServer server, boolean good) {
        var stats = RoundStats.build(server);
        return new Net.FinaleMsg(good, stats, RoundStats.numbers(stats));
    }

    /** A player of a lost run asks for the credits. */
    public static void request(ServerPlayer p) {
        if (p == null || !over || LEAVING.containsKey(p.getUUID())) return;
        LEAVING.put(p.getUUID(), WATCH);
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), message(p.server, false));
    }

    private static Component farewell() { return Component.translatable("witherrequiem.finale.kicked"); }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var server = e.getServer();
        if (forced > 0 && --forced == 0)
            for (ServerPlayer p : server.getPlayerList().getPlayers()) request(p);
        if (!LEAVING.isEmpty())
            for (var it = LEAVING.entrySet().iterator(); it.hasNext(); ) {
                var entry = it.next();
                entry.setValue(entry.getValue() - 1);
                if (entry.getValue() > 0) continue;
                var p = server.getPlayerList().getPlayer(entry.getKey());
                it.remove();
                if (p != null && server.isDedicatedServer()) p.connection.disconnect(farewell());
            }
        if (victory > 0 && --victory == 0) {
            var message = message(server, true);
            Net.CHANNEL.send(PacketDistributor.ALL.noArg(), message);
            // Nothing may hurt whoever is watching.
            for (ServerPlayer p : server.getPlayerList().getPlayers())
                if (!p.isInvulnerable()) { p.setInvulnerable(true); SHELTERED.add(p.getUUID()); }
            shelter = GOOD;
        }
        if (shelter > 0 && --shelter == 0) release(server);
    }

    private static void release(MinecraftServer server) {
        for (UUID id : SHELTERED) {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) p.setInvulnerable(false);
        }
        SHELTERED.clear();
        shelter = 0;
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && p.server.isDedicatedServer() && lock(p.server).shut)
            p.connection.disconnect(farewell());
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (SHELTERED.remove(e.getEntity().getUUID())) e.getEntity().setInvulnerable(false);
    }

    @SubscribeEvent public static void stopping(net.minecraftforge.event.server.ServerStoppingEvent e) {
        release(e.getServer());
        over = false;
        forced = victory = 0;
        LEAVING.clear();
    }

    private Finale() {}
}
