package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.witherrequiem.ModParticles;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/**
 * What a ghost ability looks like on the creatures it touches. Every sprite is drawn with the additive "eyes" pass, so it glows.
 * kind 0 = shield, 1 = toxin, 2 = hiding (outline only). Each effect fades in when it starts and fades out when it ends.
 */
@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public final class SpiritVisuals {
    private static ResourceLocation tex(String n) { return new ResourceLocation("witherrequiem","textures/effect/"+n+".png"); }
    private static final RenderType SHIELD = RenderType.eyes(tex("shield"));
    private static final RenderType RING = RenderType.eyes(tex("toxin_ring"));
    private static final RenderType ZONE = RenderType.eyes(tex("toxin_zone"));
    private static final RenderType ARROW = RenderType.eyes(tex("toxin_arrow"));
    private static final int[] GLOW = {0xFFAE50, 0x93EB65, 0xA8BDF5}; // shield, toxin, hidden: the colour of each ability
    private static final int ZONE_TICKS = 100;

    private record Key(int entity,int kind) {}
    private record Timer(long start,long end) {}
    private record Zone(double x,double y,double z,float radius,long start,long end) {}
    private static final Map<Key,Timer> TIMERS = new HashMap<>();
    private static final List<Zone> ZONES = new ArrayList<>();
    private static final Map<Integer,double[]> GROUND = new HashMap<>();
    private static ClientLevel world;

    static void reset() { TIMERS.clear(); ZONES.clear(); GROUND.clear(); world = null; }
    static void add(Net.SpiritVisual packet) {
        ClientLevel level=Minecraft.getInstance().level;
        if (level==null) return;
        if (world!=level) { reset(); world=level; }
        long now=level.getGameTime(); Key key=new Key(packet.entity(),packet.kind());
        if (packet.ticks()==0) { // it was removed early: let it fade instead of vanishing
            Timer t=TIMERS.get(key);
            if (t!=null && t.end()>now+10) TIMERS.put(key,new Timer(t.start(),now+10));
        } else TIMERS.put(key,new Timer(now,packet.ticks()<0?Long.MAX_VALUE:now+packet.ticks()));
    }
    static void addZone(Net.ToxinZone zone) {
        ClientLevel level=Minecraft.getInstance().level;
        if (level==null) return;
        if (world!=level) { reset(); world=level; }
        long now=level.getGameTime();
        ZONES.add(new Zone(zone.x(),zone.y(),zone.z(),zone.radius(),now,now+Math.max(30,zone.ticks())));
    }
    private static boolean live(Timer t) { return t!=null && t.end()>world.getGameTime(); }
    /** The outline colour for a creature under an ability, or 0 for none. Shields win over toxin, toxin over hiding. */
    public static int glow(int entityId) {
        int choosing = GhostHud.highlight(entityId);
        if (choosing != 0) return choosing;
        if (TIMERS.isEmpty() || world == null) return 0;
        for (int kind = 0; kind < GLOW.length; kind++) if (live(TIMERS.get(new Key(entityId, kind)))) return GLOW[kind];
        return 0;
    }
    /** Which of the three frames of the animated hearts to show right now. */
    public static int heartFrame() { return (int)(System.currentTimeMillis() / 250 % 3); }
    /** True while this survivor has the shield orbiting (the hearts turn golden). */
    public static boolean shielded(int entityId) {
        return world != null && !TIMERS.isEmpty() && live(TIMERS.get(new Key(entityId, 0)));
    }
    /** True while this creature is under the toxin (the hearts in the HUD turn sickly green). */
    public static boolean toxic(int entityId) {
        return world != null && !TIMERS.isEmpty() && live(TIMERS.get(new Key(entityId, 1)));
    }
    private static float ease(float x) { x = Mth.clamp(x,0,1); return x*x*(3-2*x); }
    private static float fade(Timer t,double now,float in,float out) {
        float a = ease((float)((now-t.start())/in));
        return t.end()==Long.MAX_VALUE ? a : a*ease((float)((t.end()-now)/out));
    }

    // ---- particles: a steady drizzle while it lasts, and a burst when it ends ---------------------------------------------
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase!=TickEvent.Phase.END || world==null) return;
        var mc=Minecraft.getInstance();
        if (mc.level!=world) { reset(); return; }
        long now=world.getGameTime(); var rnd=world.random;
        for (Iterator<Map.Entry<Key,Timer>> it=TIMERS.entrySet().iterator();it.hasNext();) {
            var entry=it.next(); Key key=entry.getKey(); Timer timer=entry.getValue();
            Entity e=world.getEntity(key.entity());
            boolean ended=timer.end()<=now;
            if (e!=null && e.isAlive() && key.kind()<2) {
                double w=e.getBbWidth()*.5+.15, h=e.getBbHeight();
                if (ended) burst(key.kind(),e,w,h);
                else if (key.kind()==1) {
                    if (now%4==0) world.addParticle(ModParticles.TOXIN_SPORE.get(),e.getX()+(rnd.nextDouble()-.5)*2*w,e.getY()+rnd.nextDouble()*h,e.getZ()+(rnd.nextDouble()-.5)*2*w,0,.01,0);
                    if (now%9==0) world.addParticle(ModParticles.TOXIN_DRIP.get(),e.getX()+(rnd.nextDouble()-.5)*2*w,e.getY()+h*(.7+.3*rnd.nextDouble()),e.getZ()+(rnd.nextDouble()-.5)*2*w,0,-.02,0);
                } else if (now%4==0)
                    world.addParticle(ModParticles.SHIELD_SPARK.get(),e.getX()+(rnd.nextDouble()-.5)*2*w,e.getY()+rnd.nextDouble()*h,e.getZ()+(rnd.nextDouble()-.5)*2*w,0,.03,0);
            }
            if (ended) { it.remove(); if (key.kind()==1) GROUND.remove(key.entity()); }
        }
        ZONES.removeIf(z->z.end()<=now);
    }
    private static void burst(int kind,Entity e,double w,double h) {
        var rnd=world.random;
        for (int i=0;i<(kind==1?10:14);i++) {
            double a=rnd.nextDouble()*Math.PI*2, r=w*(.6+rnd.nextDouble()*.6);
            var type=kind==1 ? (i%3==0 ? ModParticles.TOXIN_BURST.get() : ModParticles.TOXIN_SPORE.get()) : ModParticles.SHIELD_SPARK.get();
            world.addParticle(type,e.getX()+r*Math.cos(a),e.getY()+h*(.2+.6*rnd.nextDouble()),e.getZ()+r*Math.sin(a),Math.cos(a)*.05,.03,Math.sin(a)*.05);
        }
    }

    // ---- drawing -----------------------------------------------------------------------------------------------------------
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || (TIMERS.isEmpty() && ZONES.isEmpty())) return;
        var mc=Minecraft.getInstance();
        if (mc.level!=world || world==null) { reset(); return; }
        var camera=event.getCamera().getPosition(); var pose=event.getPoseStack(); float pt=event.getPartialTick();
        var buffers=mc.renderBuffers().bufferSource();
        double now=world.getGameTime()+pt;
        for (Zone z:ZONES) zone(pose,buffers,z,camera,now);
        for (var entry:TIMERS.entrySet()) {
            Key key=entry.getKey(); Timer timer=entry.getValue();
            Entity entity=world.getEntity(key.entity());
            if (key.kind()>1 || timer.end()<=now || entity==null || !entity.isAlive()) continue;
            float a=fade(timer,now,8,12), t=entity.tickCount+pt;
            pose.pushPose();
            pose.translate(Mth.lerp(pt,entity.xOld,entity.getX())-camera.x,Mth.lerp(pt,entity.yOld,entity.getY())-camera.y,
                    Mth.lerp(pt,entity.zOld,entity.getZ())-camera.z);
            if (key.kind()==0) shields(pose,buffers,entity,t,a);
            else toxin(pose,buffers,entity,t,pt,a);
            pose.popPose();
        }
        buffers.endBatch(SHIELD);buffers.endBatch(RING);buffers.endBatch(ARROW);buffers.endBatch(ZONE);
    }

    /** Three shields orbit the survivor. They pop in, shimmer while they turn and shrink away when they end. */
    private static void shields(PoseStack pose,MultiBufferSource.BufferSource buffers,Entity e,float t,float a) {
        double r=e.getBbWidth()*.6+.35;
        var cam=Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        int frame=(int)(t/4)%3;
        for (int i=0;i<3;i++) {
            double ang=t*.135+i*Math.PI*2/3;
            pose.pushPose();
            pose.translate(r*Math.cos(ang),e.getBbHeight()*.60+.09*Math.sin(ang*2),r*Math.sin(ang));
            pose.mulPose(cam);
            float s=.33F*(.55F+.45F*a);
            var v=buffers.getBuffer(SHIELD); var p=pose.last();
            int al=(int)(255*a);
            billboard(v,p,-s,-s,0,(frame+1)/3F,al); billboard(v,p,s,-s,1,(frame+1)/3F,al);
            billboard(v,p,s,s,1,frame/3F,al); billboard(v,p,-s,s,0,frame/3F,al);
            pose.popPose();
        }
    }

    /** The toxin, in pixel art: a ring on the floor, arrows that keep falling. */
    private static void toxin(PoseStack pose,MultiBufferSource.BufferSource buffers,Entity e,float t,float pt,float a) {
        var m=pose.last();
        // The ring stays where the creature last stood: jumping or falling does not move it.
        double[] ground=GROUND.computeIfAbsent(e.getId(),k->new double[]{e.getY()});
        if (e.onGround()) ground[0]+=(e.getY()-ground[0])*.4;
        float floor=(float)(ground[0]-Mth.lerp(pt,e.yOld,e.getY())+.03);
        int texel=Math.max(1,(int)Math.round(e.getBbWidth()*.5+.6)); // each texel is texel/16 of a block, so the pixels stay square
        float pulse=.8F+.2F*(float)Math.sin(t*.12), grow=.55F+.45F*a;
        int frame=(int)(t/5)%3;
        flat(buffers.getBuffer(RING),m,texel*grow,floor,(int)(190*pulse*a),frame/3F,(frame+1)/3F);
        float phase=(t%40)/40, step=(float)Math.floor(phase*7)/7; // a ripple leaves the ring in steps, like frames
        flat(buffers.getBuffer(RING),m,texel*(1+.75F*step)*grow,floor+.004F,(int)(95*(1-phase)*a),frame/3F,(frame+1)/3F);
        var cam=Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        for (int k=0;k<5;k++) {
            float tt=t+k*6F; int cycle=(int)Math.floor(tt/30); float ph=(tt-cycle*30)/30;
            float angle=rnd(e.getId(),k,cycle)*6.2832F, radius=e.getBbWidth()*.5F+.12F+rnd(e.getId(),k+17,cycle)*.35F;
            float top=e.getBbHeight()*(.95F+.2F*rnd(e.getId(),k+31,cycle));
            float y=Math.round((top*(1-ph)+.05F)*16)/16F; // falls in whole pixels
            int alpha=(int)(255*a*Math.min(1,ph/.15F)*Math.min(1,(1-ph)/.3F));
            int f=(int)(tt/6+k)%3;
            pose.pushPose();
            pose.translate(radius*Mth.cos(angle),y,radius*Mth.sin(angle));
            pose.mulPose(cam);
            var q=pose.last(); var v=buffers.getBuffer(ARROW);
            billboard(v,q,-.125F,-.14F,0,(f+1)/3F,alpha);billboard(v,q,.125F,-.14F,1,(f+1)/3F,alpha);
            billboard(v,q,.125F,.14F,1,f/3F,alpha);billboard(v,q,-.125F,.14F,0,f/3F,alpha);
            pose.popPose();
        }
    }
    /** The area where the toxin fell: it appears, breathes and melts away. */
    private static void zone(PoseStack pose,MultiBufferSource.BufferSource buffers,Zone z,net.minecraft.world.phys.Vec3 camera,double now) {
        float in=ease((float)((now-z.start())/8)), out=ease((float)((z.end()-now)/25)), a=in*out;
        float size=z.radius()*(.45F+.55F*ease((float)((now-z.start())/12))); // opens outwards when it lands
        int frame=(int)(now/5)%3;
        pose.pushPose();
        pose.translate(z.x()-camera.x,z.y()-camera.y+.045,z.z()-camera.z);
        flat(buffers.getBuffer(ZONE),pose.last(),size,0,(int)(150*a*(.9F+.1F*(float)Math.sin(now*.15))),frame/3F,(frame+1)/3F);
        pose.popPose();
    }

    private static float rnd(int a,int b,int c) { return ((((a*73856093)^(b*19349663)^(c*83492791))>>>3)&0xFFFF)/65535F; }
    private static void flat(VertexConsumer v,PoseStack.Pose p,float half,float y,int alpha,float v0,float v1) {
        if (alpha<=3) return;
        flatVertex(v,p,-half,y,-half,0,v0,alpha);flatVertex(v,p,-half,y,half,0,v1,alpha);
        flatVertex(v,p,half,y,half,1,v1,alpha);flatVertex(v,p,half,y,-half,1,v0,alpha);
    }
    private static void flatVertex(VertexConsumer v,PoseStack.Pose p,float x,float y,float z,float u,float t,int alpha) {
        v.vertex(p.pose(),x,y,z).color(255,255,255,Math.min(255,alpha)).uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(),0,1,0).endVertex();
    }
    private static void billboard(VertexConsumer v,PoseStack.Pose p,float x,float y,float u,float t,int alpha) {
        v.vertex(p.pose(),x,y,0).color(255,255,255,Math.max(3,Math.min(255,alpha))).uv(u,t).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(),0,0,1).endVertex();
    }
    private SpiritVisuals() {}
}
