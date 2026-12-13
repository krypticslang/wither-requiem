package com.witherrequiem.server;

import com.witherrequiem.net.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
        String name; float damage; net.minecraft.stats.ServerStatsCounter counter; final long joined = System.nanoTime(); long died = -1; Component cause = Component.empty();
        P(String n) { name = n; }
    }

    private static final Map<UUID, P> PLAYERS = new LinkedHashMap<>();
    private static long stormSeen = -1;
    private static int maxPhase = 0;

    private RoundStats() {}

    public static void join(ServerPlayer p) {
        P entry = PLAYERS.computeIfAbsent(p.getUUID(), k -> new P(p.getGameProfile().getName()));
        entry.name = p.getGameProfile().getName();
        entry.counter = p.getStats(); // kept: it can still be read after they leave
    }

    /** The order of {@link #numbers}: each has a text key witherrequiem.finale.stat.N. */
    public static final int NUMBERS = 10;

    /** What the game itself counted for each player of the message, in its order. */
    public static List<long[]> numbers(Net.GameOverMsg message) {
        var out = new ArrayList<long[]>();
        for (var stat : message.players()) {
            var p = PLAYERS.get(stat.id());
            var n = new long[NUMBERS];
            if (p != null && p.counter != null) {
                var c = p.counter;
                for (var block : net.minecraftforge.registries.ForgeRegistries.BLOCKS) n[0] += c.getValue(net.minecraft.stats.Stats.BLOCK_MINED.get(block));
                for (var item : net.minecraftforge.registries.ForgeRegistries.ITEMS) {
                    if (item instanceof net.minecraft.world.item.BlockItem) n[1] += c.getValue(net.minecraft.stats.Stats.ITEM_USED.get(item));
                    n[8] += c.getValue(net.minecraft.stats.Stats.ITEM_CRAFTED.get(item));
                }
                for (var way : List.of(net.minecraft.stats.Stats.WALK_ONE_CM, net.minecraft.stats.Stats.SPRINT_ONE_CM, net.minecraft.stats.Stats.CROUCH_ONE_CM,
                        net.minecraft.stats.Stats.SWIM_ONE_CM, net.minecraft.stats.Stats.FLY_ONE_CM, net.minecraft.stats.Stats.AVIATE_ONE_CM))
                    n[2] += custom(c, way);
                n[2] /= 100;
                n[3] = custom(c, net.minecraft.stats.Stats.JUMP);
                n[4] = custom(c, net.minecraft.stats.Stats.MOB_KILLS);
                n[5] = custom(c, net.minecraft.stats.Stats.DEATHS);
                n[6] = custom(c, net.minecraft.stats.Stats.DAMAGE_DEALT) / 10;
                n[7] = custom(c, net.minecraft.stats.Stats.DAMAGE_TAKEN) / 10;
                n[9] = custom(c, net.minecraft.stats.Stats.PLAY_TIME) / 20 / 60;
            }
            out.add(n);
        }
        return out;
    }

    private static long custom(net.minecraft.stats.ServerStatsCounter c, ResourceLocation which) {
        return c.getValue(net.minecraft.stats.Stats.CUSTOM.get(which));
    }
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
