package com.witherrequiem.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The group's heads raining onto the loading screen while an event is on: the further the loading, the higher the heap,
 * until nothing else shows. When it ends the floor gives way.
 */
public final class Heap {
    /** Seconds of plain loading first, then how long the heads take to fill the screen. */
    private static final float CALM = 1.8F, FILL = 7, DROP = .6F;
    private static float age;
    private static boolean over;
    private static long[] landed = new long[0];
    private static int shown;
    private static long last = -10_000; // the game's clock starts at zero when the game does

    /** True while this run still has its show to give: the first loading screen of an event, once. */
    public static boolean pending() { return !over && Schedule.live(); }

    /** The heap has reached the top and the last head has settled. */
    public static boolean full() { return landed.length > 0 && shown == landed.length && Util.getMillis() - landed[shown - 1] > 900; }

    public static void done() { over = true; }

    /** `fading` is seconds since the floor gave way, negative while the heap is still growing. */
    public static void draw(GuiGraphics g, float fading) {
        if (!pending()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float size = w / 15F;
        int across = 16, up = (int) Math.ceil(h / (size * .9F)) + 1, total = across * up;
        long now = Util.getMillis();
        if (landed.length != total) { // the first frame, or the window changed size
            landed = new long[total];
            shown = 0;
            Skins.names().forEach(Skins::fetch);
        }
        // Loading stalls for long stretches: the rain pauses with it rather than jumping to the end.
        age += Math.max(0, Math.min(.05F, (now - last) / 1000F));
        last = now;
        // A few at first, then faster and faster.
        int wanted = (int) Math.ceil(total * Math.pow(Math.max(0, Math.min(1, (age - CALM) / FILL)), 1.6));
        while (shown < wanted) landed[shown++] = now;

        var names = Skins.names();
        var random = new java.util.Random(31);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, 0, 600);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        int[] order = new int[across];
        for (int row = 0; row < up; row++) { // bottom row first, each row in no particular order
            for (int i = 0; i < across; i++) order[i] = i;
            for (int i = across - 1; i > 0; i--) { int j = random.nextInt(i + 1), t = order[i]; order[i] = order[j]; order[j] = t; }
            for (int i = 0; i < across; i++) {
                int index = row * across + i, column = order[i];
                float x = (column + .5F) * size + (random.nextFloat() - .5F) * size * .3F - size / 2;
                float y = h - (row + .4F) * size * .9F + (random.nextFloat() - .5F) * size * .2F;
                float tilt = (random.nextFloat() - .5F) * .7F, turn = (random.nextFloat() - .5F) * .9F, nod = -.15F - random.nextFloat() * .25F;
                String name = names.get(random.nextInt(names.size()));
                float grow = 1.12F + random.nextFloat() * .15F, lag = random.nextFloat() * .35F;
                if (index >= shown) continue;
                float t = Math.min(1, (now - landed[index]) / (DROP * 1000));
                float fallen = y + size;
                float at = y - (1 - t * t) * fallen;
                float bounce = t >= 1 ? (float) Math.max(0, Math.sin(Math.min(1, (now - landed[index] - DROP * 1000) / 220F) * Math.PI)) : 0;
                at -= bounce * size * .18F;
                if (fading > 0) { // the lower ones go first
                    float gone = Math.max(0, fading - row * .04F - lag);
                    at += gone * gone * h * 1.6F;
                    if (at - size > h) continue;
                }
                var skin = Skins.skin(name);
                pose.pushPose();
                pose.translate(x, at, row);
                pose.mulPose(Axis.XP.rotation(nod));
                pose.mulPose(Axis.YP.rotation(turn + (1 - t) * 3));
                pose.mulPose(Axis.ZP.rotation(tilt * (2 - t)));
                float unit = size * grow / 8;
                pose.scale(unit, unit, unit);
                Skins.box(g, skin, 0, 0, 8, 8, 8, 0, 1);
                if (!skin.old()) Skins.box(g, skin, 32, 0, 8, 8, 8, .4F, 1);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private Heap() {}
}
