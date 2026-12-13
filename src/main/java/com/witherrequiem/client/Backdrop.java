package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.resources.ResourceLocation;

/** What stands behind the menus instead of dirt: the storm's view, dimmed, with embers rising through it. */
public final class Backdrop {
    private static final ResourceLocation STORM_FACE = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama_0.png");
    private static PanoramaRenderer view;

    public static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        g.setColor(1, 1, 1, 1);
        g.flush();
        if (mc.getResourceManager().getResource(STORM_FACE).isPresent()) {
            if (view == null) view = new PanoramaRenderer(new CubeMap(new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama")));
            view.render(mc.getDeltaFrameTime(), 1);
            g.fillGradient(0, 0, w, h, 0xA0160828, 0xD008020F);
        } else g.fillGradient(0, 0, w, h, 0xFF1C0A30, 0xFF050108);
        embers(g, w, h, 30);
    }
    public static void embers(GuiGraphics g, int width, int height, int count) {
        long now = Util.getMillis();
        var seeds = new java.util.Random(7);
        for (int i = 0; i < count; i++) {
            int px = seeds.nextInt(Math.max(1, width)) + (int) (Math.sin(now / 900.0 + i) * 6);
            int rise = (int) ((now / (18 + seeds.nextInt(30)) + seeds.nextInt(4000)) % (height + 20));
            int size = 1 + seeds.nextInt(2);
            g.fill(px, height - rise, px + size, height - rise + size, 0x90B030FF);
        }
    }
    private Backdrop() {}
}
