package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;

/** Battle phase announcements. Deliberately cryptic: what is gained and lost, never how to solve it. */
public final class PhaseBanner {
    private static final float DURATION = 8f;
    private static final String[][] TEXT = {
            {"Puedes respirar, por ahora.", "No puedes ignorar lo que crece bajo tus pies."},
            {"Puedes confiar en tus manos.", "No puedes confiar en lo que ya no ves."},
            {"Puedes correr.", "No puedes esconderte donde hay luz."},
            {"Puedes resistir un poco más.", "No puedes esperar ayuda del cielo."},
            {"Puedes encontrar fuerza en el miedo.", "No puedes huir de lo que te sigue."},
            {"Puedes terminar lo que empezaste.", "No puedes volver atrás."},
            {"Puedes mirar de frente al final.", "No puedes esperar un mañana."},
    };
    private static final ArrayDeque<int[]> QUEUE = new ArrayDeque<>();
    private static int[] current;
    private static long start;

    private PhaseBanner() {}

    public static void offer(int phase, int max) { QUEUE.addLast(new int[]{phase, max}); }
    public static boolean active() { return current != null; }
    public static void clear() { QUEUE.clear(); current = null; }

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    public static void render(GuiGraphics g, int w, int h) {
        if (current == null) {
            current = QUEUE.pollFirst();
            if (current == null) return;
            start = System.nanoTime();
            var sm = Minecraft.getInstance().getSoundManager();
            sm.play(SimpleSoundInstance.forUI(SoundEvents.WITHER_AMBIENT, 0.55f, 0.7f));
            sm.play(SimpleSoundInstance.forUI(Sounds.BOOM, 0.55f, 1.1f));
        }
        float t = (System.nanoTime() - start) / 1e9f;
        if (t > DURATION) { current = null; return; }
        var f = Minecraft.getInstance().font;
        float unit = h / 240f;
        float out = Fx.prog(t, DURATION - 1f, 1f), a = 1 - out;
        int phase = current[0];
        String[] lines = TEXT[Math.min(Math.max(phase, 1), TEXT.length) - 1];

        // dark band (solid core, feathered edges) sits under the death banner, so it reads over sky or cave
        float band = Fx.outCubic(Fx.prog(t, 0, .8f)) * a;
        float cy = h * .30f, half = 26 * unit;
        int y0 = (int) (cy - half), y1 = (int) (cy + half), ym = (int) cy;
        g.fillGradient(0, y0, w, ym, Fx.argb(0x0A0114, 0), Fx.argb(0x0A0114, .88f * band));
        g.fillGradient(0, ym, w, y1, Fx.argb(0x0A0114, .88f * band), Fx.argb(0x0A0114, 0));
        Fx.vignette(g, w, h, 0x4A0A6A, .4f * a * Fx.prog(t, 0, 1f));

        float cx = w / 2f;
        Fx.text(g, f, "F A S E", cx, cy - 17 * unit, .8f * unit, 0xA894C0, a * Fx.prog(t, .3f, .6f), false);
        String r = roman(phase);
        float rs = Math.min(2f * unit, w * .5f / Math.max(1, f.width(r)));
        Fx.glitchText(g, f, r, cx, cy - 6 * unit, rs, 0xE04BFF, a * Fx.prog(t, .5f, .5f), t, t < 1.4f ? 1.2f : 0);
        float ww = w * .22f * Fx.outCubic(Fx.prog(t, .9f, .8f));
        g.fill((int) (cx - ww / 2), (int) (cy + 3 * unit), (int) (cx + ww / 2), (int) (cy + 3 * unit) + 1, Fx.argb(0xB06BE8, a * .8f));
        Fx.textFit(g, f, lines[0], cx, cy + 11 * unit, .9f * unit, 0xE8DCF5, a * Fx.prog(t, 1.4f, .8f), true, w * .85f);
        Fx.textFit(g, f, lines[1], cx, cy + 20 * unit, .9f * unit, 0xA58BC8, a * Fx.prog(t, 2.2f, .8f), true, w * .85f);
    }
}
