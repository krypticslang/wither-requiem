package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.witherrequiem.GhostPerk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Who the armed ability will act on: darts around the feet and, over the head, the ability's icon pointing down. In its colour. */
@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
final class SelectionMark {
    private static ResourceLocation tex(String path) { return new ResourceLocation("witherrequiem","textures/"+path+".png"); }
    private static final ResourceLocation FLOOR = tex("effect/mark_floor"), CHEVRON = tex("effect/mark_chevron");
    private static final long FLASH = 900_000_000L;
    private static int confirmed = -1;
    private static GhostPerk confirmedPerk;
    private static long confirmedAt;

    /** The click landed: the mark stays a moment longer and snaps onto the target. */
    static void confirm(int entity, GhostPerk perk) { confirmed = entity; confirmedPerk = perk; confirmedAt = System.nanoTime(); }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui) return;
        int id = GhostHud.chosen(); GhostPerk perk = GhostHud.armedPerk();
        float snap = 0;
        if (id < 0) {
            long since = System.nanoTime() - confirmedAt;
            if (confirmed < 0 || since > FLASH) return;
            id = confirmed; perk = confirmedPerk; snap = since / (float)FLASH;
        }
        Entity e = mc.level.getEntity(id);
        if (e == null || e == mc.getCameraEntity()) return;
        float pt = event.getPartialTick(), time = mc.level.getGameTime() + pt, fade = 1 - snap * snap;
        var camera = event.getCamera().getPosition(); PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        int rgb = GhostHud.color(perk);
        pose.pushPose();
        pose.translate(Mth.lerp(pt, e.xOld, e.getX()) - camera.x, Mth.lerp(pt, e.yOld, e.getY()) - camera.y, Mth.lerp(pt, e.zOld, e.getZ()) - camera.z);

        pose.pushPose();
        pose.translate(0, .05, 0); pose.mulPose(Axis.YP.rotationDegrees(time * 3));
        float half = (e.getBbWidth() * .9F + .65F) * (1 + .08F * Mth.sin(time * .3F)) * (1 - .35F * Math.min(1, snap * 3));
        VertexConsumer floor = buffers.getBuffer(RenderType.text(FLOOR));
        var m = pose.last().pose();
        for (float[] c : new float[][]{{-1,-1},{-1,1},{1,1},{1,-1},{1,-1},{1,1},{-1,1},{-1,-1}}) // both faces
            vertex(floor, m, c[0] * half, 0, c[1] * half, (c[0] + 1) / 2, (c[1] + 1) / 2, rgb, fade);
        pose.popPose();

        double dist = Math.sqrt(e.distanceToSqr(camera));
        float s = (float)(.028 * Math.max(1, dist / 8)), bob = Mth.sin(time * .25F) * 2.5F;
        pose.translate(0, e.getBbHeight() + .25, 0);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-s, -s, s);
        var top = pose.last().pose();
        // Above the name and hearts, which end about 22 units up.
        quad(buffers.getBuffer(RenderType.textSeeThrough(CHEVRON)), top, -12, -37 + bob, 24, 12, rgb, fade);
        quad(buffers.getBuffer(RenderType.textSeeThrough(tex("gui/ability/" + perk.id))), top, -10, -59 + bob, 20, 20, 0xFFFFFF, fade);
        pose.popPose();
        buffers.endBatch();
    }
    private static void quad(VertexConsumer v, org.joml.Matrix4f m, float x, float y, float w, float h, int rgb, float a) {
        vertex(v, m, x, y + h, 0, 0, 1, rgb, a); vertex(v, m, x + w, y + h, 0, 1, 1, rgb, a);
        vertex(v, m, x + w, y, 0, 1, 0, rgb, a); vertex(v, m, x, y, 0, 0, 0, rgb, a);
    }
    private static void vertex(VertexConsumer v, org.joml.Matrix4f m, float x, float y, float z, float u, float t, int rgb, float a) {
        v.vertex(m, x, y, z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int)(255 * Mth.clamp(a, 0, 1))).uv(u, t).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
    private SelectionMark() {}
}
