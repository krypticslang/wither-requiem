package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.witherrequiem.net.Net;
import com.witherrequiem.entity.ToxinProjectile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.*;

@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public final class SpiritVisuals {
    private static final RenderType SHIELD = RenderType.entityTranslucent(new ResourceLocation("witherrequiem","textures/mob_effect/fortified.png"));
    private static final RenderType RING = RenderType.lightning();
    private record Key(int entity, int kind) {}
    private static final Map<Key,Long> TIMERS = new HashMap<>();
    private static ClientLevel world;
    static void reset() { TIMERS.clear(); world = null; }
    static void add(Net.SpiritVisual packet) {
        ClientLevel level=Minecraft.getInstance().level;
        if (level==null) return;
        if (world!=level) { reset(); world=level; }
        Key key=new Key(packet.entity(),packet.kind());
        if(packet.ticks()==0) TIMERS.remove(key);
        else TIMERS.put(key,packet.ticks()<0?Long.MAX_VALUE:level.getGameTime()+packet.ticks());
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || TIMERS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        if (mc.level!=world || world==null) { reset(); return; }
        var camera=event.getCamera().getPosition(); var pose=event.getPoseStack(); float pt=event.getPartialTick();
        var buffers=mc.renderBuffers().bufferSource();
        TIMERS.entrySet().removeIf(entry->entry.getValue()<=world.getGameTime());
        for (Key key:TIMERS.keySet()) {
            Entity entity=world.getEntity(key.entity());
            if (entity==null || !entity.isAlive()) continue;
            float t=entity.tickCount+pt; double r=entity.getBbWidth()*.6+.35;
            pose.pushPose();
            pose.translate(Mth.lerp(pt,entity.xOld,entity.getX())-camera.x,Mth.lerp(pt,entity.yOld,entity.getY())-camera.y,
                    Mth.lerp(pt,entity.zOld,entity.getZ())-camera.z);
            if (key.kind()==0) {
                for(int i=0;i<3;i++) {
                    double a=t*.135+i*Math.PI*2/3;
                    pose.pushPose();pose.translate(r*Math.cos(a),entity.getBbHeight()*.60+.09*Math.sin(a*2),r*Math.sin(a));
                    pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                    pose.scale(1.5F,1.5F,1.5F);
                    var v=buffers.getBuffer(SHIELD); var p=pose.last();
                    shieldVertex(v,p,-.22F,-.22F,0,1); shieldVertex(v,p,.22F,-.22F,1,1);
                    shieldVertex(v,p,.22F,.22F,1,0); shieldVertex(v,p,-.22F,.22F,0,0);
                    pose.popPose();
                }
            } else {
                var v=buffers.getBuffer(RING);
                for(int i=0;i<2;i++) {
                    double y=entity.getBbHeight()*(.24+.48*i)+.10*Math.sin(t*.105+i*Math.PI);
                    long expires = TIMERS.get(key);
                    double age = expires == Long.MAX_VALUE ? t : ToxinProjectile.DURATION - (expires - world.getGameTime()) + pt;
                    double opening = Math.pow(Mth.clamp(1 - (age - i * 2) / 10.0, 0, 1), 2);
                    double radius = r + opening * (r * .8 + .7);
                    double phase = t * (i == 0 ? .075 : -.075) + key.entity();
                    band(v,pose.last().pose(),radius,y,phase);
                    // Three short beads peel away from the outer edge and spiral into each band.
                    for (int k=0;k<3;k++) {
                        double cycle = ((t + 8*k + i*4) % 24) / 24;
                        double a = phase + k * Math.PI * 2 / 3 + cycle * .7;
                        double orbit = radius + .48 * Math.pow(1-cycle, 2);
                        double rise = y + (i == 0 ? 1 : -1) * .24 * (1-cycle);
                        double width = .085 - .04*cycle;
                        ringVertex(v,pose.last().pose(),orbit,a-.07,rise);
                        ringVertex(v,pose.last().pose(),orbit+width,a,rise+width);
                        ringVertex(v,pose.last().pose(),orbit,a+.19,rise);
                        ringVertex(v,pose.last().pose(),orbit-width,a,rise-width);
                    }
                }
            }
            pose.popPose();
        }
        buffers.endBatch(SHIELD);buffers.endBatch(RING);
    }
    private static void shieldVertex(VertexConsumer v,PoseStack.Pose p,float x,float y,float u,float t) {
        v.vertex(p.pose(),x,y,0).color(255,255,255,244).uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(),0,0,1).endVertex();
    }
    private static void band(VertexConsumer v,Matrix4f matrix,double r,double y,double time) {
        for(int i=0;i<48;i++) {
            double a=time+i*Math.PI/24,b=a+Math.PI/24;
            ringVertex(v,matrix,r,a,y);ringVertex(v,matrix,r,b,y);
            ringVertex(v,matrix,r,b,y+.035);ringVertex(v,matrix,r,a,y+.035);
        }
    }
    private static void ringVertex(VertexConsumer v,Matrix4f m,double radius,double angle,double y) {
        v.vertex(m,(float)(radius*Math.cos(angle)),(float)y,(float)(radius*Math.sin(angle))).color(74,255,88,165).endVertex();
    }
    private SpiritVisuals() {}
}
