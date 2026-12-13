package com.witherrequiem.client;

import com.witherrequiem.death.DeathCategory;
import com.witherrequiem.death.DeathInfo;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Entry points for packets (client side only). */
public final class ClientHooks {
    public static DeathInfo pendingDeath;
    public static long pendingNanos;
    /** Victims of Wither-category deaths, used to restyle only their chat message. */
    private static final Map<String, Long> WITHER_VICTIMS = new HashMap<>();
    static Net.GameOverMsg gameOver;
    static long gameOverAt;
    /** True when the data in flight answers a manual stats request (calm page) instead of a wipe. */
    public static boolean statsRequested;


    /** True while any of our cinematics owns the soundscape; vanilla background music is held back. */
    public static boolean cinematicActive() {
        var screen = Minecraft.getInstance().screen;
        return screen instanceof CinematicDeathScreen || screen instanceof GameOverScreen || screen instanceof FinaleScreen
                || LastManRenderer.active() || VictoryRenderer.active() || PhaseBanner.active();
    }

    private static void noteWither(DeathInfo info) {
        if (info.category == DeathCategory.WITHER) WITHER_VICTIMS.put(info.victimName, System.nanoTime());
    }

    public static boolean isRecentWitherDeath(String chatText) {
        long now = System.nanoTime();
        WITHER_VICTIMS.values().removeIf(t -> now - t > 8_000_000_000L);
        for (String n : WITHER_VICTIMS.keySet()) if (chatText.contains(n)) return true;
        return false;
    }

    public static void onDeath(DeathInfo info) {
        noteWither(info);
        if (Minecraft.getInstance().screen instanceof CinematicDeathScreen s) { s.setInfo(info); return; }
        pendingDeath = info;
        pendingNanos = System.nanoTime();
    }

    public static void onAnnounce(DeathInfo info) {
        noteWither(info);
        var p = Minecraft.getInstance().player;
        if (p != null && p.getUUID().equals(info.victimId)) return; // victim has their own screen
        DeathBanner.offer(info);
    }

    public static void onLastMan(UUID id, String name) {
        if (Overlays.onDeathUi()) return; // the dead already have their own screen: no music or cinematic on top of it
        LastManRenderer.start(id, name);
        Minecraft mc = Minecraft.getInstance();
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WITHER_SPAWN, 0.5f, 0.6f));
        LastManRenderer.music = new FadingMusic(Sounds.LAST_MAN, 0.9f, 3f, 2.5f);
        mc.getSoundManager().play(LastManRenderer.music);
    }

    public static void onPhase(int phase, int max) { PhaseBanner.offer(phase, max); }

    public static void onVictory(List<Net.Named> heroes) { VictoryRenderer.start(heroes); }

    /** Shown a few seconds later so it lands after the individual death screen has appeared. */
    public static void onGameOver(Net.GameOverMsg msg) {
        Minecraft mc = Minecraft.getInstance();
        if (statsRequested) { // calm statistics page, immediately
            statsRequested = false;
            if (mc.screen instanceof CinematicDeathScreen) CinematicDeathScreen.keepAlive = true;
            mc.setScreen(new GameOverScreen(msg, mc.screen, false));
            return;
        }
        gameOver = msg;
        wiped = true;
        gameOverAt = System.nanoTime() + 3_500_000_000L;
    }

    /** Everyone died: where there was a choice to spectate, there is the one to see the credits. */
    static boolean wiped;

    static void askCredits() { Net.CHANNEL.sendToServer(new Net.CreditsMsg()); }

    public static void onFinale(Net.FinaleMsg msg) {
        reset();
        Finales.begin(msg);
    }

    public static void onTargets(Net.TargetsMsg msg) { SpectatorUi.setTargets(msg); }

    public static void onFeedback(net.minecraft.network.chat.Component text) { GhostHud.feedback(text); }
    public static void perks(Net.PerkState state) { GhostHud.state(state); }
    public static void visual(Net.SpiritVisual msg) { if (msg.kind() == 3) ParrotDance.set(msg.entity(), msg.ticks() > 0); else if (msg.kind() == 4) ShapeActions.play(msg.entity()); else if (msg.kind() == 5) ShapeActions.swing(msg.entity()); else SpiritVisuals.add(msg); }
    public static void zone(Net.ToxinZone msg) { SpiritVisuals.addZone(msg); }
    public static void dragon(boolean active) { DragonScene.set(active); }

    public static void reset() {
        ShapeActions.reset();
        wiped = false;
        pendingDeath = null;
        gameOver = null;
        WITHER_VICTIMS.clear();
        LastManRenderer.stop();
        DeathBanner.clear();
        PhaseBanner.clear();
        VictoryRenderer.stop();
        SpectatorUi.reset(); GhostHud.reset(); SpiritVisuals.reset(); DragonScene.set(false);
    }
}
