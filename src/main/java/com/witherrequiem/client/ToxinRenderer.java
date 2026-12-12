package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.witherrequiem.entity.ToxinProjectile;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** The thrown toxin: a glowing pixel-art orb that always faces you, with four animation frames. */
final class ToxinRenderer extends EntityRenderer<ToxinProjectile> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("witherrequiem","textures/effect/toxin_orb.png");

    ToxinRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public void render(ToxinProjectile toxin, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = toxin.tickCount + partial;
        int frame = (int)(t / 2) % 4;
        float s = .34F + .02F * (float)Math.sin(t * .45);
        pose.pushPose();
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        VertexConsumer v = buffers.getBuffer(RenderType.eyes(TEXTURE)); var p = pose.last();
        float v0 = frame / 4F, v1 = (frame + 1) / 4F;
        vertex(v, p, -s, -s, 0, v1); vertex(v, p, s, -s, 1, v1); vertex(v, p, s, s, 1, v0); vertex(v, p, -s, s, 0, v0);
        pose.popPose();
        super.render(toxin, yaw, partial, pose, buffers, light);
    }
    private static void vertex(VertexConsumer v, PoseStack.Pose p, float x, float y, float u, float t) {
        v.vertex(p.pose(), x, y, 0).color(255, 255, 255, 255).uv(u, t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(), 0, 0, 1).endVertex();
    }
    @Override public ResourceLocation getTextureLocation(ToxinProjectile entity) { return TEXTURE; }
}
