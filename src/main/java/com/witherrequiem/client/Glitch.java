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
