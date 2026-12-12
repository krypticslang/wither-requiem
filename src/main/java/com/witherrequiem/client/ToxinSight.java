package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The aim of the toxin, in pixel art: arrow heads lying on the surface and a skull above them with a pointer. */
@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public final class ToxinSight {
    private static final RenderType RETICLE = RenderType.textSeeThrough(new ResourceLocation("witherrequiem","textures/effect/toxin_reticle.png"));
    private static final RenderType SKULL = RenderType.textSeeThrough(new ResourceLocation("witherrequiem","textures/effect/toxin_skull.png"));
    private static final RenderType POINTER = RenderType.textSeeThrough(new ResourceLocation("witherrequiem","textures/effect/toxin_pointer.png"));

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null || mc.options.hideGui) return;
        BlockHitResult hit = GhostHud.landing();
        float grow = GhostHud.sight(); // the mark appears and fades with the aim, never all the time
        if (hit == null || grow < .02F) return;
        Vec3 camera = event.getCamera().getPosition();
        Vec3 p = hit.getLocation().subtract(camera);
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        long time = mc.level.getGameTime();
        float size = Mth.clamp((float)p.length() * .07F, 1.15F, 2.6F) * (.4F + .6F * grow);
        int alpha = (int)(255 * grow);
        pose.pushPose();
        // A creature in the line of the throw gets the whole mark: darts round its feet, skull over its head.
        net.minecraft.world.entity.LivingEntity caught = caught(mc, hit.getLocation());
        float lift = 0;
        if (caught == null) pose.translate(p.x, p.y, p.z);
        else {
            float pt0 = event.getPartialTick();
            pose.translate(Mth.lerp(pt0, caught.xOld, caught.getX()) - camera.x, Mth.lerp(pt0, caught.yOld, caught.getY()) - camera.y,
                    Mth.lerp(pt0, caught.zOld, caught.getZ()) - camera.z);
            lift = Math.max(0, (caught.getBbHeight() + 1.1F) / size - 1.05F);
        }
        pose.scale(size, size, size);
        pose.pushPose();
        if (caught == null) pose.mulPose(hit.getDirection().getRotation());
        float spread = caught == null ? 1 : Math.max(1, (caught.getBbWidth() * .9F + .9F) / size);
        pose.translate(0, caught != null ? .06 / size : .023, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees((time + event.getPartialTick()) * 3));
        pose.scale(spread, 1, spread);
        // Two frames, swapped every few ticks: the heads breathe in and out without ever rotating a pixel.
        float v0 = (time / 6 % 2) * .5F, half = 1.0F;
        var v = buffers.getBuffer(RETICLE); var q = pose.last();
        flat(v, q, -half, -half, 0, v0, alpha); flat(v, q, -half, half, 0, v0 + .5F, alpha);
        flat(v, q, half, half, 1, v0 + .5F, alpha); flat(v, q, half, -half, 1, v0, alpha);
        flat(v, q, half, -half, 1, v0, alpha); flat(v, q, half, half, 1, v0 + .5F, alpha);
        flat(v, q, -half, half, 0, v0 + .5F, alpha); flat(v, q, -half, -half, 0, v0, alpha);
        pose.popPose();
        // The skull and its pointer float apart and bob on their own beat. The pointer has its own animated sheet.
        float clock = time + event.getPartialTick();
        float skullBob = (float)Math.floor(Math.sin(clock * .10) * 3) / 16, pointerBob = (float)Math.floor(Math.sin(clock * .21 + 1.3) * 3) / 16;
        var cam = mc.getEntityRenderDispatcher().cameraOrientation();
        pose.pushPose();
        pose.translate(0, 1.75 + lift + skullBob, 0); pose.mulPose(cam);
        var s = buffers.getBuffer(SKULL); var sq = pose.last();
        billboard(s, sq, -.42F, -.42F, 0, 1, alpha); billboard(s, sq, .42F, -.42F, 1, 1, alpha);
        billboard(s, sq, .42F, .42F, 1, 0, alpha); billboard(s, sq, -.42F, .42F, 0, 0, alpha);
        billboard(s, sq, -.42F, .42F, 0, 0, alpha); billboard(s, sq, .42F, .42F, 1, 0, alpha); billboard(s, sq, .42F, -.42F, 1, 1, alpha); billboard(s, sq, -.42F, -.42F, 0, 1, alpha);
pose.popPose();
        pose.pushPose();
        pose.translate(0, 1.05 + lift + pointerBob, 0); pose.mulPose(cam);
        int frame = (int)(clock / 4) % 4;
        var pt = buffers.getBuffer(POINTER); var pq = pose.last();
        float u0 = frame / 4F, u1 = (frame + 1) / 4F; // the sheet is stacked: four frames
        billboard(pt, pq, -.32F, -.16F, 0, u1, alpha); billboard(pt, pq, .32F, -.16F, 1, u1, alpha);
        billboard(pt, pq, .32F, .16F, 1, u0, alpha); billboard(pt, pq, -.32F, .16F, 0, u0, alpha);
        billboard(pt, pq, -.32F, .16F, 0, u0, alpha); billboard(pt, pq, .32F, .16F, 1, u0, alpha); billboard(pt, pq, .32F, -.16F, 1, u1, alpha); billboard(pt, pq, -.32F, -.16F, 0, u1, alpha);
pose.popPose();
        pose.popPose();
        buffers.endBatch(RETICLE); buffers.endBatch(SKULL); buffers.endBatch(POINTER);
    }
    /** The first creature the line from the eye to the landing spot passes through, or one standing on that spot. */
    private static net.minecraft.world.entity.LivingEntity caught(Minecraft mc, Vec3 spot) {
        var eye = mc.getCameraEntity();
        if (eye == null) return null;
        Vec3 from = eye.getEyePosition();
        net.minecraft.world.entity.LivingEntity best = null; double nearest = Double.MAX_VALUE;
        for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(from, spot).inflate(1.5),
                e -> e != eye && e != mc.player && e.isAlive() && !e.isSpectator() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) {
            var box = e.getBoundingBox().inflate(.35);
            var cut = box.clip(from, spot);
            if (cut.isEmpty() && !box.contains(spot)) continue;
            double d = e.distanceToSqr(from);
            if (d < nearest) { nearest = d; best = e; }
        }
        return best;
    }
    private static void flat(VertexConsumer v, PoseStack.Pose p, float x, float z, float u, float t, int alpha) {
        v.vertex(p.pose(), x, 0, z).color(255, 255, 255, alpha).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(), 0, 1, 0).endVertex();
    }
    private static void billboard(VertexConsumer v, PoseStack.Pose p, float x, float y, float u, float t, int alpha) {
        v.vertex(p.pose(), x, y, 0).color(255, 255, 255, alpha).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
    private ToxinSight() {}
}
