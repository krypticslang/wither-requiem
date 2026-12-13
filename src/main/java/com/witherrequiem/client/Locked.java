package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Outside an event the group's address does not work by hand. Nothing says so: it takes a while and fails with the
 * game's own words, the way any server that is switched off does.
 */
public final class Locked {
    private static final long GIVES_UP_AFTER = 4_000;

    private static String host(String address) {
        return ServerAddress.parseString(address.trim()).getHost().replaceAll("\\.+$", "").toLowerCase(java.util.Locale.ROOT);
    }

    /** Asked as a connection starts; true if it must not happen. The connecting screen stays up until the "failure". */
    public static boolean refuse(String address) {
        if (Schedule.live() || Home.address() == null || !host(address).equals(host(Home.address()))) return false;
        var mc = Minecraft.getInstance();
        mc.tell(() -> {
            var waiting = mc.screen;
            CompletableFuture.delayedExecutor(GIVES_UP_AFTER, TimeUnit.MILLISECONDS).execute(() -> mc.execute(() -> {
                if (mc.screen != waiting) return; // they pressed Cancel
                mc.setScreen(new DisconnectedScreen(new JoinMultiplayerScreen(new TitleScreen()), CommonComponents.CONNECT_FAILED,
                        Component.translatable("disconnect.genericReason", "Connection timed out: no further information")));
            }));
        });
        return true;
    }
    private Locked() {}
}
