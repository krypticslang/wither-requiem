package com.witherrequiem.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;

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

    private static final java.util.regex.Pattern RUN = java.util.regex.Pattern.compile("Witherfall\\|D(\\d+)(?:\\|(\\d+)/(\\d+))?");

    /** The line under the menu's buttons, in the player's own language. */
    static Component line() {
        String motd = asked == null || asked.motd == null ? "" : asked.motd.getString();
        var line = Component.translatable("witherrequiem.attempt", Schedule.attempt()).append(" · ");
        var run = RUN.matcher(motd);
        if (run.find()) {
            line.append(Component.translatable("witherrequiem.day", run.group(1)));
            if (run.group(2) != null) line.append(" · ").append(Component.translatable("witherrequiem.alive", run.group(2), run.group(3)));
            return line;
        }
        // Nothing back after a while, a failed lookup, or the host's own "this server is off" note.
        boolean off = asked != null && (asked.ping == -1 || Util.getMillis() - askedAt > 8_000 && motd.isEmpty())
                || motd.toLowerCase(java.util.Locale.ROOT).contains("offline") || motd.startsWith("Can't");
        return line.append(Component.translatable(off ? "witherrequiem.asleep" : motd.isEmpty() ? "witherrequiem.searching" : "witherrequiem.awake"));
    }
    private Status() {}
}
