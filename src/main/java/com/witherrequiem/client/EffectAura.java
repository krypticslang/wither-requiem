package com.witherrequiem.client;

import com.witherrequiem.SpiritContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;

/** A very faint glow along the screen edges while an ability is on you, in that ability's colour. It fades in and out. */
final class EffectAura {
    private static final float[] level = new float[3];
    private static long last;
    private static final int[] COLOR = {0x93EB65, 0xFFAE50, 0xA8BDF5}; // toxin, fortified, hiding

    static void reset() { java.util.Arrays.fill(level, 0); last = 0; }
    static void render(GuiGraphics g, int w, int h) {
        var player = Minecraft.getInstance().player;
        if (player == null || Minecraft.getInstance().options.hideGui) return;
        long now = System.nanoTime(); float step = last == 0 ? 0 : Math.min(.1F, (now - last) / 1e9F) / .7F; last = now;
        MobEffect[] effects = {SpiritContent.NEURAL.get(), SpiritContent.FORTIFIED.get(), SpiritContent.HIDDEN.get()};
        for (int i = 0; i < 3; i++) {
            level[i] += Mth.clamp((player.hasEffect(effects[i]) ? 1 : 0) - level[i], -step, step);
            float e = level[i] * level[i] * (3 - 2 * level[i]);
            if (e > .01F) GhostHud.aura(g, w, h, COLOR[i], .5F * e);
        }
    }
    private EffectAura() {}
}
