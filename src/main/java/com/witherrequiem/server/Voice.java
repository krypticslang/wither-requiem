package com.witherrequiem.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Voice-related game state shared with the optional Simple Voice Chat plugin (no voicechat classes here). */
public final class Voice {
    private static final Map<UUID, Long> SILENCED_UNTIL = new ConcurrentHashMap<>();

    private Voice() {}

    /** Dead or spectating players form the "ghost" channel. */
    public static boolean isGhost(ServerPlayer p) {
        return p.isSpectator() || Possession.isPossessing(p) || ServerEvents.isDead(p.getUUID());
    }

    /** How a player carries a switched-on radio: 0 none, 1 in the inventory, 2 in hand, 3 lying on the ground nearby. */
    public record RadioState(int tier, float gain) {
        static final RadioState NONE = new RadioState(0, 0f);
    }
    private static final Map<UUID, RadioState> RADIOS = new ConcurrentHashMap<>();
    public static final double GROUND_RANGE = 6.0;

    /** Voice packets arrive 50 times a second per speaker: never scan inventories there. Refreshed every 10 ticks. */
    public static RadioState radioState(UUID id) { return RADIOS.getOrDefault(id, RadioState.NONE); }
    /** Anyone able to hear the radio (hand, pocket or dropped). */
    public static boolean hasRadio(ServerPlayer p) { return radioState(p.getUUID()).tier() > 0; }
    /** Only a radio the player actually carries lets them transmit to the dead. */
    public static boolean canTransmit(ServerPlayer p) { int t = radioState(p.getUUID()).tier(); return t == 1 || t == 2; }

    public static void refreshRadios(net.minecraft.server.MinecraftServer server) {
        var radio = com.witherrequiem.ModContent.RADIO.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            var inv = p.getInventory();
            boolean hand = false, pocket = false;
            for (var st : inv.items) if (st.is(radio) && com.witherrequiem.item.RadioItem.isOn(st)) pocket = true;
            for (var st : inv.offhand) if (st.is(radio) && com.witherrequiem.item.RadioItem.isOn(st)) pocket = true;
            for (var st : new net.minecraft.world.item.ItemStack[]{p.getMainHandItem(), p.getOffhandItem()})
                if (st.is(radio) && com.witherrequiem.item.RadioItem.isOn(st)) hand = true;
            RadioState state;
            if (hand) state = new RadioState(2, 1f);
            else if (pocket) state = new RadioState(1, 0.5f);
            else {
                double best = Double.MAX_VALUE;
                for (var it : p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        p.getBoundingBox().inflate(GROUND_RANGE),
                        e -> e.getItem().is(radio) && com.witherrequiem.item.RadioItem.isOn(e.getItem())))
                    best = Math.min(best, it.distanceTo(p));
                state = best <= GROUND_RANGE ? new RadioState(3, (float) (0.05 + 0.3 * (1 - best / GROUND_RANGE))) : RadioState.NONE;
            }
            if (state.tier() == 0) RADIOS.remove(p.getUUID()); else RADIOS.put(p.getUUID(), state);
        }
    }

    private static final Map<UUID, String> LOOPBACK = new ConcurrentHashMap<>();

    /** Self-test: while set ("ghost" or "radio"), the player's own mic is played back through that filter. */
    public static void setLoopback(UUID id, String mode) { if (mode == null) LOOPBACK.remove(id); else LOOPBACK.put(id, mode); }
    public static String loopback(UUID id) { return LOOPBACK.get(id); }

    private static volatile boolean debug;
    public static boolean debug() { return debug; }
    public static void setDebug(boolean on) { debug = on; }

    private static final Map<UUID, Long> MIC_SEEN = new ConcurrentHashMap<>();
    private static volatile boolean enabled = true;

    public static void markMic(UUID id) { MIC_SEEN.put(id, System.nanoTime()); }
    private static final Map<UUID, Long> RX_SEEN = new ConcurrentHashMap<>();
    public static void markRx(UUID id) { RX_SEEN.put(id, System.nanoTime()); }

    /** receiver -> (speaker -> last time heard through the receiver's radio) */
    private static final Map<UUID, Map<UUID, Long>> HEARD = new ConcurrentHashMap<>();
    public static void markHeard(UUID receiver, UUID speaker) {
        HEARD.computeIfAbsent(receiver, k -> new ConcurrentHashMap<>()).put(speaker, System.nanoTime());
    }
    public static java.util.List<UUID> heardNow(UUID receiver, long millis) {
        Map<UUID, Long> m = HEARD.get(receiver);
        java.util.List<UUID> out = new java.util.ArrayList<>();
        if (m == null) return out;
        long now = System.nanoTime();
        m.entrySet().removeIf(e -> now - e.getValue() > 5_000_000_000L);
        for (var e : m.entrySet()) if (now - e.getValue() < millis * 1_000_000L) out.add(e.getKey());
        return out;
    }
    public static boolean recentlyReceived(UUID id, long millis) {
        Long t = RX_SEEN.get(id);
        return t != null && System.nanoTime() - t < millis * 1_000_000L;
    }

    public static boolean recentlySpoke(UUID id, long millis) {
        Long t = MIC_SEEN.get(id);
        return t != null && System.nanoTime() - t < millis * 1_000_000L;
    }
    public static boolean enabled() { return enabled; }
    public static void setEnabled(boolean on) { enabled = on; }

    /** One line per online player: proves whether the server receives their microphone and what state we think they are in. */
    public static java.util.List<Component> status(net.minecraft.server.MinecraftServer server) {
        java.util.List<Component> out = new java.util.ArrayList<>();
        long now = System.nanoTime();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Long t = MIC_SEEN.get(p.getUUID());
            Component mic = t == null ? Component.translatable("witherrequiem.voice.never")
                    : Component.translatable("witherrequiem.voice.ago", String.format(java.util.Locale.ROOT, "%.1f", (now - t) / 1e9));
            out.add(Component.translatable("witherrequiem.voice.status", p.getGameProfile().getName(), isGhost(p),
                    ServerEvents.isDead(p.getUUID()), p.isSpectator(), hasRadio(p), mic));
        }
        out.add(pluginStatus());
        return out;
    }

    static Component pluginStatus() {
        return Component.translatable(enabled ? "witherrequiem.voice.active" : "witherrequiem.voice.disabled");
    }

    public static void clearRadios() { RADIOS.clear(); }

    /** The last survivor hears nothing from the dead for a while: oppressive silence. */
    public static void silence(UUID id, int seconds) {
        SILENCED_UNTIL.put(id, System.nanoTime() + seconds * 1_000_000_000L);
    }

    public static boolean isSilenced(UUID id) {
        Long until = SILENCED_UNTIL.get(id);
        if (until == null) return false;
        if (System.nanoTime() > until) { SILENCED_UNTIL.remove(id); return false; }
        return true;
    }
}
