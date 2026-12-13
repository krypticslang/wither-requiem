package com.witherrequiem.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;

/** Asks the group's server how the run is going, without joining it. */
final class Status {
    private static final ServerStatusPinger PINGER = new ServerStatusPinger();
    private static ServerData asked;
    private static long askedAt;

    static void tick() {
        PINGER.tick();
        if (Util.getMillis() - askedAt < 12_000) return;
        askedAt = Util.getMillis();
        var mc = Minecraft.getInstance();
        ServerData data = Home.target(mc);
        if (data == null) return;
        var probe = new ServerData(data.name, data.ip, false);
        probe.ping = -2;
        Util.backgroundExecutor().execute(() -> {
            try {
                PINGER.pingServer(probe, () -> {});
            } catch (Exception e) {
                probe.ping = -1;
            }
        });
        asked = probe;
    }

    /** The line under the menu's buttons. */
    static String line() {
        String motd = asked == null || asked.motd == null ? "" : asked.motd.getString();
        String attempt = "Intento #" + Schedule.attempt();
        int at = motd.indexOf("Día");
        if (at >= 0) return attempt + " · " + motd.substring(at).trim();
        // Nothing back after a while, a failed lookup, or the host's own "this server is off" note.
        boolean off = asked != null && (asked.ping == -1 || Util.getMillis() - askedAt > 8_000 && motd.isEmpty())
                || motd.toLowerCase(java.util.Locale.ROOT).contains("offline") || motd.startsWith("Can't");
        return attempt + " · " + (off ? "El mundo duerme" : motd.isEmpty() ? "Buscando el mundo…" : "El mundo está despierto");
    }
    private Status() {}
}
