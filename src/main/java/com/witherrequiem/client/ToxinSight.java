package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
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
import org.joml.Matrix4f;

@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public final class ToxinSight {
    private static final RenderType GLOW = RenderType.debugQuads();
    private static final RenderType SKULL = RenderType.entityTranslucent(
            new ResourceLocation("witherrequiem","textures/mob_effect/neuralized.png"));

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null || mc.options.hideGui) return;
        BlockHitResult hit = GhostHud.landing();
        if (hit == null) return;
        Vec3 camera = event.getCamera().getPosition();
        Vec3 p = hit.getLocation().subtract(camera);
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        float t = (mc.level.getGameTime() % 72000) + event.getPartialTick();
        float size = Mth.clamp((float)p.length() * .031F, .58F, 1.5F);
        pose.pushPose();
        pose.translate(p.x,p.y,p.z);
        pose.scale(size,size,size);
        pose.pushPose();
        pose.mulPose(hit.getDirection().getRotation());
        pose.translate(0,.023,0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 2.4F));
        VertexConsumer v = buffers.getBuffer(GLOW);
        for (int i = 0; i < 4; i++) {
            pose.mulPose(Axis.YP.rotationDegrees(90));
            chevron(v,pose.last().pose());
        }
        pose.popPose();
        // A floating skull and a downward pointer stay readable when seen from a low angle.
        pose.translate(0,.89+.075*Math.sin(t*.14),0);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        Matrix4f m = pose.last().pose();
        v.vertex(m,0,-.36F,0).color(56,255,22,230).endVertex();
        v.vertex(m,-.20F,-.29F,0).color(56,255,22,230).endVertex();
        v.vertex(m,0,-.46F,0).color(56,255,22,230).endVertex();
        v.vertex(m,.20F,-.29F,0).color(56,255,22,230).endVertex();
        buffers.endBatch(GLOW);
        var icon = buffers.getBuffer(SKULL);
        pixel(icon,pose.last(),-.24F,-.24F,0,1); pixel(icon,pose.last(),.24F,-.24F,1,1);
        pixel(icon,pose.last(),.24F,.24F,1,0); pixel(icon,pose.last(),-.24F,.24F,0,0);
        pose.popPose();
        buffers.endBatch(SKULL);
    }
    private static void chevron(VertexConsumer v, Matrix4f m) {
        v.vertex(m,0,0,.80F).color(30,190,16,240).endVertex();
        v.vertex(m,.38F,0,1).color(50,255,22,245).endVertex();
        v.vertex(m,0,0,.55F).color(135,255,55,255).endVertex();
        v.vertex(m,-.38F,0,1).color(50,255,22,245).endVertex();
    }
    private static void pixel(VertexConsumer v,PoseStack.Pose pose,float x,float y,float u,float t) {
        v.vertex(pose.pose(),x,y,0).color(95,255,39,245).uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(pose.normal(),0,0,1).endVertex();
    }
    private ToxinSight() {}
}
