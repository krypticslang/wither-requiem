package com.witherrequiem.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Stateless, time-driven drawing helpers (no dependence on FPS). */
public final class Fx {
    private Fx() {}

    public static float clamp(float v) { return v < 0 ? 0 : Math.min(v, 1); }
    public static float prog(float t, float start, float dur) { return clamp((t - start) / dur); }
    public static float outCubic(float p) { float q = 1 - p; return 1 - q * q * q; }
    public static float outBack(float p) { float c = 1.70158f, q = p - 1; return 1 + (c + 1) * q * q * q + c * q * q; }
    public static float inOut(float p) { return p < .5f ? 2 * p * p : 1 - (float) Math.pow(-2 * p + 2, 2) / 2; }

    public static float rnd(int n) {
        n *= 0x9E3779B1; n ^= n >>> 15; n *= 0x85EBCA77; n ^= n >>> 13;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }

    public static int argb(int rgb, float alpha) { return ((int) (clamp(alpha) * 255) << 24) | (rgb & 0xFFFFFF); }

    public static void text(GuiGraphics g, Font f, String s, float cx, float cy, float scale, int rgb, float alpha, boolean shadow) {
        if (alpha * 255 < 8) return;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(f, s, -f.width(s) / 2, -4, argb(rgb, alpha), shadow);
        g.pose().popPose();
    }

    /** Text with chromatic-split glitch; intensity 0 draws plain text. */
    public static void glitchText(GuiGraphics g, Font f, String s, float cx, float cy, float scale, int rgb, float alpha, float t, float intensity) {
        if (intensity > 0.01f) {
            int step = (int) (t * 18);
            float dx = (rnd(step) - .5f) * 6 * intensity * scale;
            float dy = (rnd(step + 77) - .5f) * 2 * intensity * scale;
            text(g, f, s, cx - dx, cy + dy, scale, 0xFF2BD1, alpha * .6f, false);
            text(g, f, s, cx + dx, cy - dy, scale, 0x5B3BFF, alpha * .6f, false);
            if (rnd(step + 5) > .6f) cx += (rnd(step + 9) - .5f) * 8 * intensity;
        }
        text(g, f, s, cx, cy, scale, rgb, alpha, true);
    }

    public static void vignette(GuiGraphics g, int w, int h, int rgb, float strength) {
        int steps = 14;
        for (int i = 0; i < steps; i++) {
            float k = 1 - i / (float) steps;
            int c = argb(rgb, strength * k * k * .55f);
            int dx = (int) (w * .22f * i / steps), dy = (int) (h * .22f * i / steps);
            int bx = Math.max(1, (int) (w * .22f / steps)), by = Math.max(1, (int) (h * .22f / steps));
            g.fill(0, dy, w, dy + by, c);
            g.fill(0, h - dy - by, w, h - dy, c);
            g.fill(dx, 0, dx + bx, h, c);
            g.fill(w - dx - bx, 0, w - dx, h, c);
        }
    }

    /** Falling embers/ash, position computed purely from time. */
    public static void ash(GuiGraphics g, int w, int h, float t, int count, float alpha, int rgb) {
        for (int i = 0; i < count; i++) {
            float speed = 8 + rnd(i * 3) * 22, size = 1 + rnd(i * 5) * 2;
            float y = ((rnd(i * 7) * h + t * speed) % h);
            float x = rnd(i * 11) * w + (float) Math.sin(t * .6f + i) * 10;
            float a = alpha * (.25f + .75f * rnd(i * 13)) * (.5f + .5f * (float) Math.sin(t * 2 + i));
            g.fill((int) x, (int) y, (int) (x + size), (int) (y + size), argb(rgb, a));
        }
    }

    private static final net.minecraft.resources.ResourceLocation LOGO =
            new net.minecraft.resources.ResourceLocation("witherrequiem", "textures/gui/wither.png");

    /** Barely visible Wither emblem that breathes slowly behind the scene. */
    public static void logo(GuiGraphics g, int w, int h, int rgb, float alpha, float t) {
        float a = alpha * (.8f + .2f * (float) Math.sin(t * 1.1f));
        if (a < .004f) return;
        int size = (int) (h * .75f);
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, a);
        g.blit(LOGO, (w - size) / 2, (h - size) / 2 + (int) (Math.sin(t * .5f) * h * .01f), size, size, 0, 0, 16, 16, 16, 16);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    public static float lerp(float a, float b, float p) { return a + (b - a) * p; }

    /** Text that shrinks to fit maxW (screen pixels), so long names never overflow. */
    public static void textFit(GuiGraphics g, Font f, String s, float cx, float cy, float scale, int rgb, float alpha, boolean shadow, float maxW) {
        float w = f.width(s) * scale;
        if (w > maxW && w > 0) scale *= maxW / w;
        text(g, f, s, cx, cy, scale, rgb, alpha, shadow);
    }

    /** Per-letter entrance (drop + overshoot scale + fade), then optional chromatic glitch. */
    public static void staggerText(GuiGraphics g, Font f, String s, float cx, float cy, float scale, int rgb, float alpha,
                                   float t, float start, float perChar, float drop, float maxW, float glitch) {
        float w = f.width(s) * scale;
        if (w > maxW && w > 0) scale *= maxW / w;
        float total = f.width(s) * scale;
        float lastP = prog(t, start + (s.length() - 1) * perChar, .5f);
        if (glitch > .01f && lastP >= 1f) {
            int step = (int) (t * 18);
            float dx = (rnd(step) - .5f) * 6 * glitch * scale;
            text(g, f, s, cx - dx, cy, scale, 0xFF2BD1, alpha * .55f, false);
            text(g, f, s, cx + dx, cy, scale, 0x5B3BFF, alpha * .55f, false);
        }
        float x = cx - total / 2;
        for (int i = 0; i < s.length(); i++) {
            String c = s.substring(i, i + 1);
            float cw = f.width(c) * scale;
            float p = prog(t, start + i * perChar, .5f);
            if (p > 0) {
                float e = outBack(p);
                text(g, f, c, x + cw / 2, cy - (1 - outCubic(p)) * drop, scale * (1 + (1 - e) * .6f), rgb, alpha * clamp(p * 2), true);
            }
            x += cw;
        }
    }

    private static net.minecraft.resources.ResourceLocation skin(java.util.UUID id, String name) {
        var conn = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (conn != null) {
            var pi = id != null ? conn.getPlayerInfo(id) : (name != null ? conn.getPlayerInfo(name) : null);
            if (pi != null) return pi.getSkinLocation();
        }
        return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(id != null ? id : java.util.UUID.nameUUIDFromBytes(String.valueOf(name).getBytes()));
    }

    /** Player head icon (skin face) with a Wither-purple frame. */
    public static void head(GuiGraphics g, java.util.UUID id, String name, int x, int y, int size, float alpha) {
        if (alpha < .02f || size < 4) return;
        int b = Math.max(1, size / 10);
        g.fill(x - b - 1, y - b - 1, x + size + b + 1, y + size + b + 1, argb(0x0A0212, alpha * .9f));
        g.fill(x - b, y - b, x + size + b, y + size + b, argb(0xC77DFF, alpha * .9f));
        g.fill(x - b + 1, y - b + 1, x + size + b - 1, y + size + b - 1, argb(0x1A0A26, alpha));
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, alpha);
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, skin(id, name), x, y, size);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    public static void scanlines(GuiGraphics g, int w, int h, float t, float alpha) {
        int gap = Math.max(3, h / 90), off = (int) (t * 14) % gap;
        int c = argb(0x000000, alpha);
        for (int y = off; y < h; y += gap) g.fill(0, y, w, y + 1, c);
    }

    public static int lerpRgb(int a, int b, float p) {
        int r = (int) lerp((a >> 16) & 255, (b >> 16) & 255, p), gg = (int) lerp((a >> 8) & 255, (b >> 8) & 255, p), bl = (int) lerp(a & 255, b & 255, p);
        return (r << 16) | (gg << 8) | bl;
    }

    /** Wither Storm marker: the emblem texture inside the usual frame. */
    public static void skull(GuiGraphics g, int x, int y, int size, float alpha) {
        int b = Math.max(1, size / 10);
        g.fill(x - b, y - b, x + size + b, y + size + b, argb(0xC77DFF, alpha * .9f));
        g.fill(x - b + 1, y - b + 1, x + size + b - 1, y + size + b - 1, argb(0x14021F, alpha));
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(.85f, .6f, 1f, alpha);
        g.blit(LOGO, x + 1, y + 1, size - 2, size - 2, 0, 0, 16, 16, 16, 16);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static final float[] OUT_X = {-1, 1, 0, 0, -1, 1, -1, 1}, OUT_Y = {0, 0, -1, 1, -1, 1, 1, -1};

    /** Text with a dark 1px outline (readable over any background). */
    public static void outlined(GuiGraphics g, Font f, String s, float cx, float cy, float scale, int rgb, float alpha, float maxW) {
        float w = f.width(s) * scale;
        if (w > maxW && w > 0) scale *= maxW / w;
        float o = Math.max(1f, scale * .8f);
        for (int k = 0; k < 8; k++)
            text(g, f, s, cx + OUT_X[k] * o, cy + OUT_Y[k] * o, scale, 0x000000, alpha * .85f, false);
        text(g, f, s, cx, cy, scale, rgb, alpha, false);
    }
}
