package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * One place decides what may be on screen, so cinematics never stack on top of each other.
 * Priority: wipe / death screens  >  victory and Last Man Standing  >  banners (phase, deaths).
 */
public final class Overlays {
    private Overlays() {}

    /** The player is looking at one of our own full-screen death UIs. */
    public static boolean onDeathUi() {
        var s = Minecraft.getInstance().screen;
        return s instanceof CinematicDeathScreen || s instanceof GameOverScreen;
    }

    public static void render(GuiGraphics g, int w, int h) {
        if (onDeathUi()) return; // nothing may be drawn over the death / wipe screens
        LastManRenderer.render(g, w, h);
        VictoryRenderer.render(g, w, h);
        if (LastManRenderer.active() || VictoryRenderer.active()) return; // banners wait their turn
        SpeakerHud.render(g, w, h);
        PhaseBanner.render(g, w, h);
        DeathBanner.render(g, w, h);
    }
}
