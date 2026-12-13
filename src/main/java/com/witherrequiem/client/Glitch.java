package com.witherrequiem.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

/** Breaks the picture that is already on screen: rows torn sideways, colours split apart. */
public final class Glitch {
    private static RenderTarget copy;

    public static void tear(GuiGraphics g, int width, int height, float amount, java.util.Random noise) {
        if (amount <= 0) return;
        g.flush();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        if (copy == null) copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        else if (copy.width != w || copy.height != h) copy.resize(w, h, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(36008, main.frameBufferId);
        GlStateManager._glBindFramebuffer(36009, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, 16384, 9728);
        main.bindWrite(false);

        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.enableBlend();
        // Torn rows.
        for (int i = 0; i < (int) (3 + 16 * amount); i++) {
            int y = noise.nextInt(height), tall = 2 + noise.nextInt(4 + (int) (18 * amount));
            float shift = (noise.nextFloat() - .5F) * 90 * amount;
            RenderSystem.setShaderColor(1, 1, 1, 1);
            strip(g, width, height, y, tall, shift);
            // The same row again in one colour only, a little further off: the split of a bad signal.
            if (noise.nextBoolean()) RenderSystem.setShaderColor(1, .15F, .2F, .55F);
            else RenderSystem.setShaderColor(.25F, .3F, 1, .55F);
            strip(g, width, height, y, tall, shift + (noise.nextBoolean() ? 7 : -7) * amount);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private static RenderTarget still;

    /** Keeps the picture as it is this instant, to be taken apart. */
    static void freeze(GuiGraphics g) {
        g.flush();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width, h = main.height;
        if (still == null) still = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        else if (still.width != w || still.height != h) still.resize(w, h, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(36008, main.frameBufferId);
        GlStateManager._glBindFramebuffer(36009, still.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, 16384, 9728);
        // The screen's own alpha is full of holes, and what is see-through would not be drawn again: make it solid.
        still.bindWrite(false);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0, 0, 0, 1);
        RenderSystem.clear(16384, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
        main.bindWrite(false);
    }

    /** The kept picture coming down in pieces, the rows nearest the bottom first; `t` in seconds. */
    static void fall(GuiGraphics g, int width, int height, float t) {
        g.fill(0, 0, width, height, 0xFF000000);
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, still.getColorTextureId());
        RenderSystem.disableBlend();
        var noise = new java.util.Random(7);
        int tall = 12;
        for (int y = 0; y < height; y += tall)
            for (int x = 0; x < width; ) {
                int wide = 40 + noise.nextInt(110);
                float since = Math.max(0, t - (1 - y / (float) height) * .7F - noise.nextFloat() * .45F);
                float spin = (noise.nextFloat() - .5F) * 160 * since, drift = (noise.nextFloat() - .5F) * 50 * since;
                float down = height * 1.1F * since * since;
                if (y + down < height + tall) {
                    var pose = g.pose();
                    pose.pushPose();
                    pose.translate(x + wide / 2F + drift, y + tall / 2F + down, 0);
                    pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(spin));
                    var at = pose.last().pose();
                    float u0 = x / (float) width, u1 = Math.min(width, x + wide) / (float) width;
                    float v0 = 1 - y / (float) height, v1 = 1 - Math.min(height, y + tall) / (float) height;
                    float hw = Math.min(wide, width - x) / 2F, hh = tall / 2F;
                    var quad = Tesselator.getInstance().getBuilder();
                    quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                    quad.vertex(at, -hw, hh, 0).uv(u0, v1).endVertex();
                    quad.vertex(at, hw, hh, 0).uv(u1, v1).endVertex();
                    quad.vertex(at, hw, -hh, 0).uv(u1, v0).endVertex();
                    quad.vertex(at, -hw, -hh, 0).uv(u0, v0).endVertex();
                    Tesselator.getInstance().end();
                    pose.popPose();
                }
                x += wide;
            }
        RenderSystem.enableBlend();
    }

    private static void strip(GuiGraphics g, int width, int height, int y, int tall, float shift) {
        var at = g.pose().last().pose();
        float top = 1 - y / (float) height, bottom = 1 - (y + tall) / (float) height;
        var quad = Tesselator.getInstance().getBuilder();
        quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.vertex(at, shift, y + tall, 0).uv(0, bottom).endVertex();
        quad.vertex(at, width + shift, y + tall, 0).uv(1, bottom).endVertex();
        quad.vertex(at, width + shift, y, 0).uv(1, top).endVertex();
        quad.vertex(at, shift, y, 0).uv(0, top).endVertex();
        BufferUploader.drawWithShader(quad.end());
    }
    private Glitch() {}
}
