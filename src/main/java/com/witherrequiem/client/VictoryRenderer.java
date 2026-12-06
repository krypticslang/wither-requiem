package com.witherrequiem.client;

import net.minecraft.client.resources.language.I18n;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.List;
import java.util.Locale;

/** The Wither Storm has fallen: letterboxed cinematic with a pale dawn rising behind the heroes. */
public final class VictoryRenderer {
    private static final float DURATION = 15f, OUT = 2.5f;
    private static long start = -1;
    private static List<Net.Named> heroes = List.of();

    private VictoryRenderer() {}

    public static void start(List<Net.Named> h) {
        if (Overlays.onDeathUi()) return; // never over the death / wipe screens
        heroes = h; start = System.nanoTime();
        var sm = Minecraft.getInstance().getSoundManager();
        sm.play(SimpleSoundInstance.forUI(Sounds.BOOM, 0.9f, 1f));
        sm.play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.6f));
    }

    public static boolean active() { return start >= 0; }

    public static void stop() { start = -1; }

    public static void render(GuiGraphics g, int w, int h) {
        if (start < 0) return;
        float t = (System.nanoTime() - start) / 1e9f;
        if (t > DURATION) { start = -1; return; }
        var f = Minecraft.getInstance().font;
        float unit = h / 240f, master = 1 - Fx.prog(t, DURATION - OUT, OUT);
        int bar = (int) (h * .14f * Fx.inOut(Fx.prog(t, 0, 1.4f)) * master);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);

        // dawn: violet dark at the top fading into a pale glow at the horizon
        float rise = Fx.inOut(Fx.prog(t, .5f, 5f));
        g.fillGradient(0, bar, w, h / 2, Fx.argb(0x1A0A2E, .35f * rise * master), Fx.argb(0xC9A6F0, .22f * rise * master));
        g.fillGradient(0, h / 2, w, h - bar, Fx.argb(0xC9A6F0, .22f * rise * master), Fx.argb(0xFFE9C9, .30f * rise * master));
        if (t < .5f) g.fill(0, 0, w, h, Fx.argb(0xFFFFFF, (1 - t / .5f) * .6f * master));
        Fx.logo(g, w, h, 0xE8D8FF, .05f * rise * master, t);
        Fx.ash(g, w, h, -t, 50, .6f * master * rise, 0xF1E4FF); // light motes rising instead of ash

        float cx = w / 2f, cy = h * .42f;
        Fx.textFit(g, f, I18n.get("witherrequiem.victory.impossible"), cx, cy - 28 * unit, 1.1f * unit, 0xE8D8FF, Fx.prog(t, 1.5f, 1f) * master, true, w * .85f);
        Fx.staggerText(g, f, I18n.get("witherrequiem.victory.title"), cx, cy, 3.0f * unit, 0xFFF4DC, master, t, 2.2f, .07f, 12 * unit, w * .9f, t > 5.5f && t < 6.2f ? 1f : 0f);
        float lw = w * .36f * Fx.outCubic(Fx.prog(t, 4f, 1.5f));
        g.fill((int) (cx - lw / 2), (int) (cy + 14 * unit), (int) (cx + lw / 2), (int) (cy + 14 * unit) + 1, Fx.argb(0xFFE9C9, master * .8f));
        Fx.textFit(g, f, I18n.get("witherrequiem.victory.heroes"), cx, cy + 25 * unit, 1.1f * unit, 0xD9C7EE, Fx.prog(t, 5.5f, 1f) * master, true, w * .85f);

        int n = Math.min(heroes.size(), 8);
        int hs = (int) (16 * unit), gap = (int) (10 * unit);
        int total = n * hs + (n - 1) * gap, x = (int) (cx - total / 2f);
        for (int i = 0; i < n; i++) {
            float p = Fx.prog(t, 6.5f + i * .35f, .6f);
            int hy = (int) (cy + 40 * unit + (1 - Fx.outBack(p)) * 12 * unit);
            Fx.head(g, heroes.get(i).id(), heroes.get(i).name(), x + i * (hs + gap), hy, hs, p * master);
            Fx.textFit(g, f, heroes.get(i).name().toUpperCase(Locale.ROOT), x + i * (hs + gap) + hs / 2f, hy + hs + 8 * unit,
                    .75f * unit, 0xEADCF7, p * master, false, hs + gap - 2);
        }
    }
}
