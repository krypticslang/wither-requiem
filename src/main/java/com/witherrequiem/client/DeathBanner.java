package com.witherrequiem.client;

import net.minecraft.client.resources.language.I18n;
import com.witherrequiem.death.DeathInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.Locale;

/** Small top-center announcement for other players' deaths, queued so they never overlap. */
public final class DeathBanner {
    private static final float DURATION = 5f, IN = .5f, OUT = .6f;
    private static final int MAX_QUEUE = 5;
    private static final ArrayDeque<DeathInfo> QUEUE = new ArrayDeque<>();
    private static DeathInfo current;
    private static long start;

    private DeathBanner() {}

    public static void offer(DeathInfo info) {
        if (QUEUE.size() >= MAX_QUEUE) QUEUE.pollFirst();
        QUEUE.addLast(info);
    }

    public static void clear() { QUEUE.clear(); current = null; }

    public static void render(GuiGraphics g, int w, int h) {
        if (current == null) {
            current = QUEUE.pollFirst();
            if (current == null) return;
            start = System.nanoTime();
            // soft, non-intrusive notification chime
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 0.35f));
        }
        float t = (System.nanoTime() - start) / 1e9f;
        if (t > DURATION) { current = null; return; }
        var f = Minecraft.getInstance().font;
        float unit = h / 240f;
        float pw = Math.min(w * .92f, 215 * unit), ph = 34 * unit;
        float in = Fx.outCubic(Fx.prog(t, 0, IN)), out = Fx.prog(t, DURATION - OUT, OUT);
        float alpha = 1 - out, y = 6 * unit - (1 - in) * (ph + 10 * unit) - out * 6 * unit;
        int x0 = (int) (w / 2f - pw / 2), x1 = (int) (w / 2f + pw / 2), y0 = (int) y, y1 = (int) (y + ph);

        g.fill(x0, y0, x1, y1, Fx.argb(0x0A0212, .85f * alpha));
        g.fillGradient(x0, y0, x1, y0 + (int) (ph * .55f), Fx.argb(0x6A1B9A, .28f * alpha), Fx.argb(0x6A1B9A, 0));
        g.fill(x0, y0, x1, y0 + 1, Fx.argb(0xC77DFF, .9f * alpha));
        g.fill(x0, y0, x0 + 2, y1, Fx.argb(0xE04BFF, alpha));
        // time-remaining bar
        g.fill(x0, y1 - 1, x1, y1, Fx.argb(0x3A1B52, alpha));
        g.fill(x0, y1 - 1, x0 + (int) ((x1 - x0) * (1 - t / DURATION)), y1, Fx.argb(0xE04BFF, alpha));

        int hs = (int) (ph * .68f * Fx.outBack(Fx.prog(t, .15f, .5f)));
        int hx = x0 + (int) (5 * unit), hy = (int) (y + ph / 2f - hs / 2f);
        Fx.head(g, info().victimId, info().victimName, hx, hy, hs, alpha);

        float tx0 = x0 + ph * .95f, tx1 = x1 - 5 * unit, tc = (tx0 + tx1) / 2f, room = tx1 - tx0;
        float slide = (1 - Fx.outCubic(Fx.prog(t, .25f, .5f))) * 10 * unit;
        float glitch = t < .9f ? 1f : 0f;
        Fx.textFit(g, f, I18n.get("witherrequiem.death.fallen"), tc + slide, y + ph * .17f, .75f * unit, 0xA894C0, alpha * Fx.prog(t, .2f, .4f), false, room);
        Fx.glitchText(g, f, info().victimName.toUpperCase(Locale.ROOT), tc, y + ph * .42f, Math.min(1.15f * unit, room / Math.max(1, f.width(info().victimName)) * .95f), 0xF1E4FF, alpha * Fx.prog(t, .2f, .3f), t, glitch);
        Fx.textFit(g, f, info().vanillaMessage.getString(), tc - slide, y + ph * .72f, .8f * unit, 0xD9C7EE, alpha * Fx.prog(t, .5f, .5f), false, room);
    }

    private static DeathInfo info() { return current; }
}
