package com.witherrequiem.client;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SoundInstance;

import java.util.Locale;
import java.util.UUID;

/** Last Man Standing: letterboxed cinematic that leaves the world visible in the middle band. */
public final class LastManRenderer {
    private static final float DURATION = 16f, OUT = 2.5f;
    static FadingMusic music;
    private static long start = -1;
    private static String name = "";
    private static UUID id;

    private LastManRenderer() {}

    public static void start(UUID uuid, String n) { if (Overlays.onDeathUi()) return; id = uuid; name = n; start = System.nanoTime(); }

    public static boolean active() { return start >= 0; }

    public static void stop() {
        if (music != null) music.fadeOut();
        music = null; start = -1;
    }

    public static void render(GuiGraphics g, int w, int h) {
        if (start < 0) return;
        float t = (System.nanoTime() - start) / 1e9f;
        if (t > DURATION - OUT && music != null) music.fadeOut();
        if (t > DURATION) { stop(); return; }
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        float unit = h / 240f;
        float master = 1 - Fx.prog(t, DURATION - OUT, OUT);
        boolean me = mc.player != null && mc.player.getUUID().equals(id);

        // cinematic bars slide in; the picture between them is only dimmed and desaturated by tint
        int bar = (int) (h * .15f * Fx.inOut(Fx.prog(t, 0, 1.6f)) * master);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        g.fill(0, bar, w, h - bar, Fx.argb(0x0A0014, Fx.inOut(Fx.prog(t, 0, 3f)) * .42f * master));
        Fx.logo(g, w, h, 0xB48CE0, .06f * Fx.prog(t, 1f, 3f) * master, t);
        float beat = (float) Math.pow(Math.max(0, Math.sin(t * 2.2f)), 8);
        Fx.vignette(g, w, h, 0x5A0A7A, (.5f + beat * .6f) * master * Fx.prog(t, .5f, 2));
        Fx.ash(g, w, h, t, 45, .5f * master * Fx.prog(t, 1, 3), 0x9A7BB5);

        float cy = h * .5f;
        // heartbeat shake of the content band
        g.pose().pushPose();
        float shake = beat * .9f * unit * master;
        g.pose().translate((Fx.rnd((int) (t * 30)) - .5f) * shake, (Fx.rnd((int) (t * 30) + 9) - .5f) * shake, 0);

        // survivor head with a pulsing aura
        float hp = Fx.outBack(Fx.prog(t, 2.6f, 1f));
        int hs = (int) (26 * unit * hp);
        int hx = (int) (w / 2f - hs / 2f), hy = (int) (cy - 66 * unit);
        for (int k = 4; k >= 1; k--) {
            int r = (int) (k * 4 * unit * (1 + beat * .35f));
            g.fill(hx - r, hy - r, hx + hs + r, hy + hs + r, Fx.argb(0x8E3BC0, .05f * Fx.prog(t, 3f, 1f) * master * (5 - k) / 4f));
        }
        Fx.head(g, id, name, hx, hy, hs, master * Fx.prog(t, 2.6f, .5f));

        float lineW = w * .34f * Fx.outCubic(Fx.prog(t, 3f, 1.6f));
        g.fillGradient((int) (w / 2 - lineW / 2), (int) (cy - 22 * unit), (int) (w / 2), (int) (cy - 22 * unit) + 1, Fx.argb(0xB06BE8, 0), Fx.argb(0xB06BE8, master * .8f));
        g.fillGradient((int) (w / 2), (int) (cy - 22 * unit), (int) (w / 2 + lineW / 2), (int) (cy - 22 * unit) + 1, Fx.argb(0xB06BE8, master * .8f), Fx.argb(0xB06BE8, 0));

        Fx.textFit(g, f, I18n.get("witherrequiem.last.title"), w / 2f, cy - 30 * unit, 1.2f * unit, 0xC77DFF, Fx.prog(t, 3.2f, 1.2f) * master, true, w * .85f);

        String shown = name.toUpperCase(Locale.ROOT);
        float nameStart = 4.4f;
        boolean done = t > nameStart + shown.length() * .12f + .5f;
        float glitch = (done && Fx.rnd((int) (t * 3)) > .72f) ? 1.2f : (t < nameStart + 1.2f ? .8f : 0f);
        Fx.staggerText(g, f, shown, w / 2f, cy, 3.2f * unit, 0xE6D8F5, master, t, nameStart, .12f, 10 * unit, w * .85f, glitch);
        if (t > nameStart && t < nameStart + .35f) g.fill(0, bar, w, h - bar, Fx.argb(0xE6D8FF, (1 - (t - nameStart) / .35f) * .18f * master));

        Fx.textFit(g, f, me ? I18n.get("witherrequiem.last.you") : I18n.get("witherrequiem.last.other", name), w / 2f, cy + 24 * unit, 1.4f * unit, 0xB8A8C8, Fx.prog(t, 8f, 1.5f) * master, true, w * .85f);
        Fx.textFit(g, f, I18n.get("witherrequiem.last.help"), w / 2f, cy + 38 * unit, 1.1f * unit, 0x8A7A9B, Fx.prog(t, 10.5f, 1.5f) * master, true, w * .85f);
        Fx.textFit(g, f, I18n.get("witherrequiem.last.lost"), w / 2f, cy + 52 * unit, 1.1f * unit, 0x8E3BC0, Fx.prog(t, 13f, 1.2f) * master, true, w * .85f);
        g.pose().popPose();

        if (t > 12.5f && Fx.rnd((int) (t * 14)) > .93f) g.fill(0, bar, w, h - bar, Fx.argb(0x000000, .3f * master));
    }
}
