package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.death.DeathInfoFactory;
import com.witherrequiem.net.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Detects deaths, Last Man Standing, total wipe and Wither Storm victory. All decisions live here. */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class ServerEvents {
    private static final Set<UUID> DEAD = ConcurrentHashMap.newKeySet(); // read by the voice thread too
    private static boolean lastManFired = false, wipeFired = false;

    private ServerEvents() {}

    public static boolean isDead(UUID id) { return DEAD.contains(id); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (Storms.isStorm(e.getEntity())) { onStormDeath(e); return; }
        if (!(e.getEntity() instanceof ServerPlayer victim) || victim.getClass() != ServerPlayer.class) return;
        DeathInfo info = DeathInfoFactory.create(victim, e.getSource());
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> victim), new Net.DeathMsg(info));
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.AnnounceMsg(info));
        DEAD.add(victim.getUUID());
        RoundStats.died(victim.getUUID(), info.vanillaMessage);
        checkLastMan(victim);
    }

    private static void onStormDeath(LivingDeathEvent e) {
        var server = e.getEntity().getServer();
        if (server == null) return;
        var heroes = RoundStats.heroes(server, id -> !DEAD.contains(id));
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.VictoryMsg(heroes));
        Finale.stormFell();
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (Storms.isStorm(e.getEntity()) && e.getSource().getEntity() instanceof ServerPlayer p)
            RoundStats.damage(p.getUUID(), e.getAmount());
    }

    /** A ghost inside an animal walks around in adventure mode, but it is still dead. */
    static boolean living(ServerPlayer p) { return !DEAD.contains(p.getUUID()) && !p.isSpectator() && !Possession.active(p); }

    private static void checkLastMan(ServerPlayer victim) {
        var server = victim.getServer();
        if (server == null) return;
        List<ServerPlayer> alive = server.getPlayerList().getPlayers().stream()
                .filter(ServerEvents::living).toList();
        if (alive.size() > 1) { lastManFired = false; wipeFired = false; return; }
        if (alive.size() == 1 && server.getPlayerCount() >= 2 && !lastManFired) {
            lastManFired = true;
            ServerPlayer last = alive.get(0);
            Voice.silence(last.getUUID(), 18);
            Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.LastManMsg(last.getUUID(), last.getGameProfile().getName()));
        } else if (alive.isEmpty() && !wipeFired) {
            wipeFired = true;
            Net.CHANNEL.send(PacketDistributor.ALL.noArg(), RoundStats.build(server));
            Finale.wiped(server);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        int tick = e.getServer().getTickCount();
        if (tick % 20 == 0) ServerSpectate.broadcastTargets(e.getServer());
        if (tick % 10 == 0) Voice.refreshRadios(e.getServer());
        if (tick % 4 == 0) updateRadioGlow(e.getServer());
    }

    /** The held radio glows (and clicks) while its holder is transmitting. */
    private static void updateRadioGlow(net.minecraft.server.MinecraftServer server) {
        var radio = com.witherrequiem.ModContent.RADIO.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            net.minecraft.world.item.ItemStack s = p.getMainHandItem().is(radio) ? p.getMainHandItem()
                    : p.getOffhandItem().is(radio) ? p.getOffhandItem() : net.minecraft.world.item.ItemStack.EMPTY;
            sendSpeakers(server, p);
            if (s.isEmpty() || !com.witherrequiem.item.RadioItem.isOn(s)) continue;
            boolean speaking = Voice.recentlyReceived(p.getUUID(), 350);
            if (speaking == com.witherrequiem.item.RadioItem.isSpeaking(s)) continue;
            s.getOrCreateTag().putBoolean("Speaking", speaking);
            if (speaking) p.level().playSound(null, p.blockPosition(), com.witherrequiem.ModContent.RADIO_PRESS.get(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1f);
        }
    }

    private static final java.util.Map<UUID, java.util.List<UUID>> LAST_SPEAKERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Tells a radio holder who is coming through the radio right now (only when the list changes). */
    private static void sendSpeakers(net.minecraft.server.MinecraftServer server, ServerPlayer p) {
        java.util.List<UUID> now = Voice.hasRadio(p) ? Voice.heardNow(p.getUUID(), 400) : java.util.List.of();
        java.util.List<UUID> old = LAST_SPEAKERS.getOrDefault(p.getUUID(), java.util.List.of());
        if (now.size() == old.size() && now.containsAll(old)) return;
        LAST_SPEAKERS.put(p.getUUID(), now);
        java.util.List<String> names = new java.util.ArrayList<>();
        for (UUID id : now) { ServerPlayer o = server.getPlayerList().getPlayer(id); names.add(o == null ? "?" : o.getGameProfile().getName()); }
        Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Net.SpeakersMsg(now, names));
    }

    private static void clearState(UUID id) {
        DEAD.remove(id); RoundStats.revived(id); lastManFired = false; wipeFired = false;
    }

    static void rearm() { lastManFired = false; wipeFired = false; }

    static void revive(UUID id) { clearState(id); }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) { clearState(e.getEntity().getUUID()); }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) { DEAD.remove(e.getEntity().getUUID()); ServerSpectate.forget(e.getEntity().getUUID()); lastManFired = false; }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) RoundStats.join(p);
        DEAD.remove(e.getEntity().getUUID()); lastManFired = false;
    }

    @SubscribeEvent
    public static void onServerStop(net.minecraftforge.event.server.ServerStoppedEvent e) {
        DEAD.clear(); RoundStats.reset(); Storms.reset(); Voice.clearRadios(); lastManFired = false; wipeFired = false;
    }
}
