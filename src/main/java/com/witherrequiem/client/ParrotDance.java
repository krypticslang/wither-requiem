package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;
import java.util.HashSet;
import java.util.Set;

/** A possessed parrot dances like one beside a jukebox. The animal is only a picture on the client, so the dance is re-applied to it. */
@Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT)
final class ParrotDance {
    private static final Set<Integer> DANCERS = new HashSet<>();
    static void set(int entity, boolean on) {
        if (on) DANCERS.add(entity); else { DANCERS.remove(entity); apply(entity, false); }
    }
    static void reset() { DANCERS.clear(); }
    private static void apply(int entity, boolean on) {
        var level = Minecraft.getInstance().level;
        // The morph engine copies "a song is playing nearby" from the player to its animal every tick, so the flag goes on the player.
        if (level != null && level.getEntity(entity) instanceof Player p && PlayerShape.getCurrentShape(p) instanceof Parrot)
            p.setRecordPlayingNearby(p.blockPosition(), on);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || DANCERS.isEmpty()) return;
        for (int id : DANCERS) apply(id, true);
    }
    private ParrotDance() {}
}
