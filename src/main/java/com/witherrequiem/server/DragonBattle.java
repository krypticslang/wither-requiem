package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.net.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;

@Mod.EventBusSubscriber(modid=WitherRequiem.MOD_ID)
public final class DragonBattle {
    private static final Set<UUID> LISTENERS = new HashSet<>();
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 10 != 0) return;
        var end = e.getServer().getLevel(Level.END);
        boolean live = end != null && !end.players().isEmpty() && end.getDragons().stream().anyMatch(d -> d.isAlive() && d.getHealth() > 0);
        for (var p : e.getServer().getPlayerList().getPlayers()) {
            boolean hear = live && p.level() == end;
            if (hear ? LISTENERS.add(p.getUUID()) : LISTENERS.remove(p.getUUID()))
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.DragonSong(hear));
        }
    }
    @SubscribeEvent public static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer player && LISTENERS.remove(player.getUUID()))
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Net.DragonSong(false));
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { LISTENERS.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { LISTENERS.clear(); }
    private DragonBattle() {}
}
