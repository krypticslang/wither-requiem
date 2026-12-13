package com.witherrequiem.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The group raining onto the game's first loading screen as rag dolls, until the screen is full of them. They can be
 * grabbed, thrown and swept with the mouse. When it ends the floor gives way.
 */
public final class Heap {
    /** Seconds of plain loading first, then how long they take to fill the screen. */
    private static final float CALM = 1.8F, FILL = 8, STEP = 1 / 60F;
    /** Once full it waits for this long without the mouse, and never longer than the second number. */
    private static final float PATIENCE = 4, AT_MOST = 40;

    // A doll is seven points: what is joined to what, how far apart, and how thick each one is (in skin pixels).
    private static final int HEAD = 0, NECK = 1, HIP = 2, HAND_R = 3, HAND_L = 4, FOOT_R = 5, FOOT_L = 6, POINTS = 7;
    private static final float[] THICK = {5.6F, 4.2F, 4.4F, 2.8F, 2.8F, 2.8F, 2.8F};
    private static final float[][] START = {{0, -10}, {0, -6}, {0, 6}, {-7, 2}, {7, 2}, {-3, 17}, {3, 17}};
    private static final float[][] BONES = {{HEAD, NECK, 4}, {NECK, HIP, 12}, {HEAD, HIP, 16},
            {NECK, HAND_R, 10}, {NECK, HAND_L, 10}, {HIP, FOOT_R, 11}, {HIP, FOOT_L, 11}};
    /** Kept at least this far, so that limbs do not fold into one another. */
    private static final float[][] APART = {{FOOT_R, FOOT_L, 4}, {HAND_R, HIP, 6}, {HAND_L, HIP, 6}, {HAND_R, HEAD, 6},
            {HAND_L, HEAD, 6}, {FOOT_R, NECK, 13}, {FOOT_L, NECK, 13}};

    private static final class Doll {
        final float[] x = new float[POINTS], y = new float[POINTS], px = new float[POINTS], py = new float[POINTS];
        float turn;
    }

    private static final List<Doll> dolls = new ArrayList<>();
    private static final java.util.Random random = new java.util.Random(31);
    private static float age, owed, full, idle;
    private static boolean over, pressed;
    private static int width, height, total, heldPoint;
    private static Doll held;
    private static float mouseX, mouseY;
    private static long last = -10_000; // the game's clock starts at zero when the game does

    /** True while this run still has its show to give: the first loading screen, once. */
    public static boolean pending() { return !over; }

    /** The screen is full and nobody is playing with them any more. */
    public static boolean full() { return full > 2.5F && idle > PATIENCE || full > AT_MOST; }

    public static void done() {
        over = true;
        dolls.clear();
        held = null;
    }

    /** `fading` is seconds since the floor gave way, negative while the heap is still growing. */
    public static void draw(GuiGraphics g, int atX, int atY, float fading) {
        if (!pending()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float unit = h / 108F;
        if (w != width || h != height) { // the first frame, or the window changed size
            width = w;
            height = h;
            total = Math.min(130, (int) Math.ceil(w * h * .95F / (200 * unit * unit)));
            dolls.clear();
            held = null;
            full = idle = owed = 0;
        }
        Skins.names().forEach(Skins::fetch); // every frame: the board may arrive after the first one; each name is asked once
        long now = Util.getMillis();
        // Loading stalls for long stretches: the rain pauses with it rather than jumping to the end.
        float dt = Math.max(0, Math.min(.05F, (now - last) / 1000F));
        last = now;
        age += dt;
        boolean down = GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean moved = Math.abs(atX - mouseX) + Math.abs(atY - mouseY) > 1;
        mouseX = atX;
        mouseY = atY;
        if (down && !pressed) grab(unit);
        if (!down) held = null;
        pressed = down;

        // A few at first, then faster and faster.
        int wanted = (int) Math.ceil(total * Math.pow(Math.max(0, Math.min(1, (age - CALM) / FILL)), 1.6));
        while (dolls.size() < wanted) spawn(unit);
        if (dolls.size() >= total) {
            full += dt;
            idle = down || moved ? 0 : idle + dt;
        }
        for (owed += dt; owed >= STEP; owed -= STEP) step(unit, fading < 0, down);
        paint(g, unit);
    }

    private static void spawn(float unit) {
        var doll = new Doll();
        float x = (.04F + .92F * random.nextFloat()) * width, y = -20 * unit - random.nextFloat() * 20 * unit;
        float angle = (random.nextFloat() - .5F) * 3, drift = (random.nextFloat() - .5F) * 1.6F * unit;
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        for (int i = 0; i < POINTS; i++) {
            doll.x[i] = x + (START[i][0] * cos - START[i][1] * sin) * unit;
            doll.y[i] = y + (START[i][0] * sin + START[i][1] * cos) * unit;
            doll.px[i] = doll.x[i] - drift + (random.nextFloat() - .5F) * unit;
            doll.py[i] = doll.y[i] - unit;
        }
        doll.turn = (random.nextFloat() - .5F) * .7F;
        dolls.add(doll);
    }

    private static void grab(float unit) {
        float best = 10 * unit;
        for (var doll : dolls)
            for (int i = 0; i < POINTS; i++) {
                float away = (float) Math.hypot(doll.x[i] - mouseX, doll.y[i] - mouseY);
                if (away <= best) { // the later ones are drawn on top, so they win a tie
                    best = away;
                    held = doll;
                    heldPoint = i;
                }
            }
    }

    private static void step(float unit, boolean floor, boolean down) {
        float fall = 420 * unit * STEP * STEP;
        for (var d : dolls)
            for (int i = 0; i < POINTS; i++) {
                float vx = (d.x[i] - d.px[i]) * .985F, vy = (d.y[i] - d.py[i]) * .985F, top = 7 * unit, speed = (float) Math.hypot(vx, vy);
                if (speed > top) { vx *= top / speed; vy *= top / speed; }
                d.px[i] = d.x[i];
                d.py[i] = d.y[i];
                d.x[i] += vx;
                d.y[i] += vy + fall;
            }
        // Each against each: the cursor, when nothing is held, shoves whatever it passes through.
        for (int a = 0; a < dolls.size(); a++) {
            var one = dolls.get(a);
            for (int i = 0; i < POINTS; i++) {
                if (held == null) shove(one, i, mouseX, mouseY, (THICK[i] + (down ? 9 : 2)) * unit, down ? .5F : .25F);
                for (int b = a + 1; b < dolls.size(); b++) {
                    var two = dolls.get(b);
                    if (Math.abs(two.x[NECK] - one.x[i]) > 36 * unit || Math.abs(two.y[NECK] - one.y[i]) > 36 * unit) continue; // nowhere near
                    for (int j = 0; j < POINTS; j++) {
                        float dx = two.x[j] - one.x[i], dy = two.y[j] - one.y[i], reach = (THICK[i] + THICK[j]) * unit;
                        float squared = dx * dx + dy * dy;
                        if (squared >= reach * reach || squared < .0001F) continue;
                        float away = (float) Math.sqrt(squared), push = (reach - away) / away * .22F;
                        one.x[i] -= dx * push;
                        one.y[i] -= dy * push;
                        two.x[j] += dx * push;
                        two.y[j] += dy * push;
                    }
                }
            }
        }
        for (var d : dolls) {
            for (int round = 0; round < 4; round++) {
                for (var bone : BONES) link(d, (int) bone[0], (int) bone[1], bone[2] * unit, false);
                for (var gap : APART) link(d, (int) gap[0], (int) gap[1], gap[2] * unit, true);
                if (d == held) {
                    d.x[heldPoint] = mouseX;
                    d.y[heldPoint] = mouseY;
                }
            }
            for (int i = 0; i < POINTS; i++) {
                float r = THICK[i] * unit;
                if (d.x[i] < r) d.x[i] = r;
                if (d.x[i] > width - r) d.x[i] = width - r;
                if (floor && d.y[i] > height - r) {
                    d.y[i] = height - r;
                    d.px[i] += (d.x[i] - d.px[i]) * .5F; // the floor grips
                }
            }
        }
    }

    private static void shove(Doll d, int i, float x, float y, float reach, float part) {
        float dx = d.x[i] - x, dy = d.y[i] - y, away = (float) Math.hypot(dx, dy);
        if (away >= reach || away < .01F) return;
        float push = (reach - away) / away * part;
        d.x[i] += dx * push;
        d.y[i] += dy * push;
    }

    private static void link(Doll d, int a, int b, float length, boolean onlyApart) {
        float dx = d.x[b] - d.x[a], dy = d.y[b] - d.y[a], away = (float) Math.hypot(dx, dy);
        if (away < .01F || onlyApart && away >= length) return;
        float push = (away - length) / away * (onlyApart ? .2F : .5F);
        d.x[a] += dx * push;
        d.y[a] += dy * push;
        d.x[b] -= dx * push;
        d.y[b] -= dy * push;
    }

    private static void paint(GuiGraphics g, float unit) {
        var names = Skins.names();
        var pose = g.pose();
        g.flush();
        pose.pushPose();
        pose.translate(0, 0, 600);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        for (int n = 0; n < dolls.size(); n++) {
            var d = dolls.get(n);
            var skin = Skins.skin(names.get(n % names.size()));
            RenderSystem.clear(256, Minecraft.ON_OSX); // each one on top of the last, never through it
            boolean old = skin.old();
            int arm = skin.arm();
            limb(g, skin, d, HIP, FOOT_R, unit, -2, 4, 12, 0, 16, 0, 32, -.5F);
            limb(g, skin, d, HIP, FOOT_L, unit, 2, 4, 12, old ? 0 : 16, old ? 16 : 48, 0, 48, -.4F);
            limb(g, skin, d, NECK, HIP, unit, 0, 8, 12, 16, 16, 16, 32, 0);
            limb(g, skin, d, NECK, HAND_R, unit, -(4 + arm / 2F), arm, 12, 40, 16, 40, 32, 3);
            limb(g, skin, d, NECK, HAND_L, unit, 4 + arm / 2F, arm, 12, old ? 40 : 32, old ? 16 : 48, 48, 48, 3.1F);
            float tilt = (float) Math.atan2(d.y[HEAD] - d.y[NECK], d.x[HEAD] - d.x[NECK]) + (float) Math.PI / 2;
            pose.pushPose();
            pose.translate(d.x[HEAD], d.y[HEAD], 6 * unit);
            pose.mulPose(Axis.ZP.rotation(tilt));
            pose.mulPose(Axis.XP.rotation(-.15F));
            pose.mulPose(Axis.YP.rotation(d.turn));
            pose.scale(unit, unit, unit);
            Skins.box(g, skin, 0, 0, 8, 8, 8, 0, 1);
            if (!old) Skins.box(g, skin, 32, 0, 8, 8, 8, .4F, 1);
            pose.popPose();
        }
        pose.popPose();
    }

    /** One box of the skin lying from one point towards another; `side` sets it out from the joint, as at the shoulders. */
    private static void limb(GuiGraphics g, Skins.Skin skin, Doll d, int from, int to, float unit, float side,
                             int wide, int tall, int u, int v, int outerU, int outerV, float depth) {
        float dx = d.x[to] - d.x[from], dy = d.y[to] - d.y[from];
        var pose = g.pose();
        pose.pushPose();
        pose.translate(d.x[from], d.y[from], depth * unit);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(-dx, dy)));
        pose.translate(side * unit, tall / 2F * unit, 0);
        pose.mulPose(Axis.YP.rotation(d.turn * .5F));
        pose.scale(unit, unit, unit);
        Skins.box(g, skin, u, v, wide, tall, 4, 0, 1);
        if (!skin.old()) Skins.box(g, skin, outerU, outerV, wide, tall, 4, .25F, 1);
        pose.popPose();
    }

    private Heap() {}
}
