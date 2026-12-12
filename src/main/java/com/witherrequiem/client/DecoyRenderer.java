package com.witherrequiem.client;

import com.witherrequiem.SpiritContent;
import com.witherrequiem.entity.SpectralDecoy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="witherrequiem",bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class DecoyRenderer extends HumanoidMobRenderer<SpectralDecoy,PlayerModel<SpectralDecoy>> {
    private final PlayerModel<SpectralDecoy> wide, slim;
    public DecoyRenderer(EntityRendererProvider.Context c) {
        super(c,new PlayerModel<>(c.bakeLayer(ModelLayers.PLAYER),false),.5F);
        wide=model; slim=new PlayerModel<>(c.bakeLayer(ModelLayers.PLAYER_SLIM),true);
        addLayer(new HumanoidArmorLayer<>(this,new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),c.getModelManager()));
    }
    @Override public void render(SpectralDecoy e,float yaw,float pt,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,int light) {
        var connection=Minecraft.getInstance().getConnection();
        var info=connection==null?null:connection.getPlayerInfo(e.ownerId());
        model="slim".equals(info==null?DefaultPlayerSkin.getSkinModelName(e.ownerId()):info.getModelName())?slim:wide;
        // Same skin and same equipment as the survivor, but pale, see-through and glowing, so nobody mistakes it for a person.
        float age=e.tickCount+pt, in=Math.min(1,age/8F), out=Math.min(1,(SpectralDecoy.DURATION-age)/12F); // it fades in when it appears and out as it ends
        float raw=Math.max(0,Math.min(in,out)); final float fade=raw*raw*(3-2*raw);
        model.crouching=e.isCrouching();
        super.render(e,yaw,pt,pose,type->new Tint(buffers.getBuffer(type),.70F,.88F,1F,.78F*fade),net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
    }
    /** Players are drawn a bit smaller than their model; without this the copy stands a head taller than its owner. */
    @Override protected void scale(SpectralDecoy e,com.mojang.blaze3d.vertex.PoseStack pose,float pt) { pose.scale(.9375F,.9375F,.9375F); }
    @Override protected net.minecraft.client.renderer.RenderType getRenderType(SpectralDecoy e,boolean visible,boolean translucent,boolean glowing) {
        return net.minecraft.client.renderer.RenderType.entityTranslucent(getTextureLocation(e));
    }
    /** Multiplies every colour that passes through, so the skin keeps its details but shifts to a ghostly blue. */
    private record Tint(com.mojang.blaze3d.vertex.VertexConsumer out,float r,float g,float b,float a) implements com.mojang.blaze3d.vertex.VertexConsumer {
        public com.mojang.blaze3d.vertex.VertexConsumer vertex(double x,double y,double z) { out.vertex(x,y,z); return this; }
        public com.mojang.blaze3d.vertex.VertexConsumer color(int cr,int cg,int cb,int ca) { out.color((int)(cr*r),(int)(cg*g),(int)(cb*b),(int)(ca*a)); return this; }
        public com.mojang.blaze3d.vertex.VertexConsumer uv(float u,float v) { out.uv(u,v); return this; }
        public com.mojang.blaze3d.vertex.VertexConsumer overlayCoords(int u,int v) { out.overlayCoords(u,v); return this; }
        public com.mojang.blaze3d.vertex.VertexConsumer uv2(int u,int v) { out.uv2(u,v); return this; }
        public com.mojang.blaze3d.vertex.VertexConsumer normal(float x,float y,float z) { out.normal(x,y,z); return this; }
        public void endVertex() { out.endVertex(); }
        public void defaultColor(int cr,int cg,int cb,int ca) { out.defaultColor(cr,cg,cb,ca); }
        public void unsetDefaultColor() { out.unsetDefaultColor(); }
    }
    @Override protected boolean shouldShowName(SpectralDecoy e) { return false; }
    @Override public ResourceLocation getTextureLocation(SpectralDecoy entity) {
        var c=Minecraft.getInstance().getConnection();
        var p=c==null?null:c.getPlayerInfo(entity.ownerId());
        return p==null?DefaultPlayerSkin.getDefaultSkin(entity.ownerId()):p.getSkinLocation();
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SpiritContent.DECOY.get(),DecoyRenderer::new);
        event.registerEntityRenderer(SpiritContent.TOXIN.get(),ToxinRenderer::new);
    }
}
