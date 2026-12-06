package com.witherrequiem.server;

import com.witherrequiem.net.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Per-session statistics (the world resets after a wipe, so they live only in memory). Server thread only. */
public final class RoundStats {
    private static final class P {
        String name; float damage; final long joined = System.nanoTime(); long died = -1; Component cause = Component.empty();
        P(String n) { name = n; }
    }

    private static final Map<UUID, P> PLAYERS = new LinkedHashMap<>();
    private static long stormSeen = -1;
    private static int maxPhase = 0;

    private RoundStats() {}

    public static void join(ServerPlayer p) { PLAYERS.computeIfAbsent(p.getUUID(), k -> new P(p.getGameProfile().getName())).name = p.getGameProfile().getName(); }
    public static void damage(UUID id, float amount) { P p = PLAYERS.get(id); if (p != null) p.damage += amount; markStorm(); }
    public static void died(UUID id, Component cause) { P p = PLAYERS.get(id); if (p != null) { p.died = System.nanoTime(); p.cause = cause; } }
    public static void revived(UUID id) { P p = PLAYERS.get(id); if (p != null) { p.died = -1; p.cause = Component.empty(); } }
    public static void stormPhase(int phase) { markStorm(); maxPhase = Math.max(maxPhase, phase); }
    public static void markStorm() { if (stormSeen < 0) stormSeen = System.nanoTime(); }
    public static void reset() { PLAYERS.clear(); stormSeen = -1; maxPhase = 0; }

    private static int secs(long from, long to) { return (int) ((to - from) / 1_000_000_000L); }

    public static Net.GameOverMsg build(MinecraftServer server) {
        long now = System.nanoTime();
        LivingEntity storm = Storms.find(server);
        int phase = storm != null ? Math.max(maxPhase, Storms.phaseOf(storm)) : maxPhase;
        int hp = storm != null && storm.getMaxHealth() > 0 ? Math.round(storm.getHealth() / storm.getMaxHealth() * 100) : 0;
        var s = new Net.StormStat(storm != null || stormSeen >= 0, phase, Storms.maxPhase(), hp, stormSeen < 0 ? 0 : secs(stormSeen, now));
        List<Net.PlayerStat> list = new ArrayList<>();
        for (var e : PLAYERS.entrySet()) {
            P p = e.getValue();
            boolean dead = p.died >= 0;
            list.add(new Net.PlayerStat(e.getKey(), p.name, Math.round(p.damage), secs(p.joined, dead ? p.died : now), dead, p.cause));
        }
        return new Net.GameOverMsg(s, list);
    }

    /** Players that dealt damage to the Storm, plus anyone still alive: the "heroes". */
    public static List<Net.Named> heroes(MinecraftServer server, java.util.function.Predicate<UUID> alive) {
        List<Net.Named> l = new ArrayList<>();
        for (var e : PLAYERS.entrySet())
            if (e.getValue().damage > 0 || alive.test(e.getKey())) l.add(new Net.Named(e.getKey(), e.getValue().name));
        return l;
    }
}
