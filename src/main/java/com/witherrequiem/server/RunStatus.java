package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


/** A dedicated server puts the day and who is left in its description, which is all a menu can read before joining. */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class RunStatus {
    static String describe(MinecraftServer server) {
        long day = server.overworld().getDayTime() / 24_000 + 1;
        var players = server.getPlayerList().getPlayers();
        String line = "Witherfall|D" + day; // read by the menu, which words it in each player's language
        if (!players.isEmpty()) line += "|" + players.stream().filter(ServerEvents::living).count() + "/" + players.size();
        return line;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !e.getServer().isDedicatedServer() || e.getServer().getTickCount() % 100 != 1) return;
        e.getServer().setMotd(describe(e.getServer()));
    }
}
