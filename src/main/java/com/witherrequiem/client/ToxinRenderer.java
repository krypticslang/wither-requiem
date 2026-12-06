package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.witherrequiem.entity.ToxinProjectile;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

final class ToxinRenderer extends EntityRenderer<ToxinProjectile> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("witherrequiem","textures/mob_effect/neuralized.png");

    ToxinRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public void render(ToxinProjectile toxin, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer v = buffers.getBuffer(RenderType.debugQuads());
        float pulse = (float)Math.sin((toxin.tickCount + partial) * .45);
        sphere(v, pose.last().pose(), .23F, 230);
        sphere(v, pose.last().pose(), .31F + .025F * pulse, 55);
        super.render(toxin, yaw, partial, pose, buffers, light);
    }

    private static void sphere(VertexConsumer v, Matrix4f matrix, float radius, int alpha) {
        for (int lat = 0; lat < 6; lat++) {
            double a = Math.PI * (lat / 6.0 - .5), b = a + Math.PI/6;
            for (int lon = 0; lon < 12; lon++) {
                double c = lon * Math.PI/6, d = c + Math.PI/6;
                vertex(v,matrix,radius,a,c,alpha); vertex(v,matrix,radius,b,c,alpha);
                vertex(v,matrix,radius,b,d,alpha); vertex(v,matrix,radius,a,d,alpha);
            }
        }
    }
    private static void vertex(VertexConsumer v, Matrix4f matrix, float r, double lat, double lon, int alpha) {
        double h = Math.sin(lat), ring = Math.cos(lat);
        v.vertex(matrix,(float)(r*ring*Math.cos(lon)),(float)(r*h),(float)(r*ring*Math.sin(lon)))
                .color((int)(70+52*h), (int)(205+46*h), (int)(34+26*h), alpha).endVertex();
    }
    @Override public ResourceLocation getTextureLocation(ToxinProjectile entity) { return TEXTURE; }
}
