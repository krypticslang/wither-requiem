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
        super.render(e,yaw,pt,pose,buffers,light);
    }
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
