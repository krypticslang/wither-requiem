package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witherrequiem.SpiritContent;
import com.witherrequiem.entity.Mango;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ParrotModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ParrotRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The vanilla parrot with Mango's own feathers, and whatever he is showing off today. */
public final class MangoRenderer extends ParrotRenderer {
    private static final ResourceLocation FEATHERS = new ResourceLocation("witherrequiem", "textures/entity/mango.png");
    /** The game's own diamond armor, stretched over a small bird: it keeps its detail, and follows resource packs. */
    private static final ResourceLocation ARMOR = new ResourceLocation("textures/models/armor/diamond_layer_1.png");

    @Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) { e.registerEntityRenderer(SpiritContent.MANGO.get(), MangoRenderer::new); }
    }
    private MangoRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new Extras(this, context.bakeLayer(ModelLayers.PARROT)));
    }
    @Override public ResourceLocation getTextureLocation(Parrot parrot) { return FEATHERS; }
    /** Like the vanilla shoulder parrot, he is never in your own first-person view. */
    @Override public boolean shouldRender(Parrot parrot, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        var mc = Minecraft.getInstance();
        if (parrot instanceof Mango mango && mango.perched() && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null
                && mc.getCameraEntity().getUUID().equals(mango.getOwnerUUID())) return false;
        return super.shouldRender(parrot, frustum, x, y, z);
    }

    private static final class Extras extends RenderLayer<Parrot, ParrotModel> {
        private final ParrotModel pose;
        private final ModelPart head, body; // the same parts the bird moves
        private final ModelPart helmet, vest, collar;
        Extras(RenderLayerParent<Parrot, ParrotModel> parent, ModelPart shape) {
            super(parent);
            pose = new ParrotModel(shape);
            head = shape.getChild("head");
            body = shape.getChild("body");
            var mesh = new MeshDefinition(); // the boxes of a player's helmet and chestplate
            mesh.getRoot().addOrReplaceChild("helmet", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -4, -4, 8, 8, 8), PartPose.ZERO);
            mesh.getRoot().addOrReplaceChild("vest", CubeListBuilder.create().texOffs(16, 16).addBox(-4, -6, -2, 8, 12, 4), PartPose.ZERO);
            mesh.getRoot().addOrReplaceChild("collar", CubeListBuilder.create().texOffs(4, 0).addBox(-4, -.5F, -2, 8, 1, 4), PartPose.ZERO); // a solid bit of the helmet's crown
            var root = LayerDefinition.create(mesh, 64, 32).bakeRoot();
            helmet = root.getChild("helmet");
            vest = root.getChild("vest");
            collar = root.getChild("collar");
        }
        @Override public void render(PoseStack stack, MultiBufferSource buffers, int light, Parrot parrot, float swing, float swingAmount,
                                     float partial, float age, float headYaw, float headPitch) {
            if (!(parrot instanceof Mango mango)) return;
            var mc = Minecraft.getInstance();
            pose.prepareMobModel(parrot, swing, swingAmount, partial);
            pose.setupAnim(parrot, swing, swingAmount, age, headYaw, headPitch);
            if (mango.armored()) {
                var armor = buffers.getBuffer(RenderType.armorCutoutNoCull(ARMOR));
                // Sizes are in bird pixels: skull 2x3x2 under a 1-high brow, body 3x6x3.
                wear(stack, armor, light, head, helmet, -.55F, -.55F, 2.5F / 8, 4.3F / 8, 3.5F / 8); // long enough to cover the brow under the crest
                wear(stack, armor, light, body, vest, 2.6F, 0, 3.7F / 8, 5.4F / 12, 3.7F / 4);
                wear(stack, armor, light, body, collar, .1F, 0, 3.6F / 8, .6F, 3.6F / 4); // closes the neckline
            }
            if (mango.holding() != Mango.NOTHING) {
                ItemStack item = mango.holding() == Mango.FIRE_POTION ? PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.FIRE_RESISTANCE)
                        : new ItemStack(mango.holding() == Mango.MILK ? Items.MILK_BUCKET : Items.GOLDEN_APPLE);
                stack.pushPose();
                head.translateAndRotate(stack); // right at the beak, tipping with each sip
                stack.translate(0, (1.6F + Math.sin(age * 1.6F) * .5F) / 16, -3.6F / 16);
                stack.mulPose(Axis.ZP.rotationDegrees(180));
                stack.mulPose(Axis.YP.rotationDegrees(55)); // half turned, so it reads from the front and from the side
                stack.mulPose(Axis.XP.rotationDegrees(mango.holding() == Mango.GOLDEN_APPLE ? 0 : -35));
                stack.scale(.5F, .5F, .5F);
                mc.getItemRenderer().renderStatic(item, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, stack, buffers, mango.level(), 0);
                stack.popPose();
            }
            if (mango.isUnderWater()) { // a little glass helmet of air
                stack.pushPose();
                head.translateAndRotate(stack); // moves as part of the head
                stack.translate(0, -.5F / 16, -1F / 16); // middle of skull, crest base and beak
                stack.scale(.34F, .34F, .34F);
                stack.translate(-.5, -.5, -.5);
                mc.getBlockRenderer().renderSingleBlock(Blocks.GLASS.defaultBlockState(), stack, buffers, light, OverlayTexture.NO_OVERLAY);
                stack.popPose();
            }
        }
        /** Puts a piece of armor around a part of the bird; y and z are the middle of the piece, in pixels. */
        private static void wear(PoseStack stack, com.mojang.blaze3d.vertex.VertexConsumer out, int light, ModelPart part, ModelPart piece,
                                 float y, float z, float sx, float sy, float sz) {
            stack.pushPose();
            part.translateAndRotate(stack);
            stack.translate(0, y / 16, z / 16);
            stack.scale(sx, sy, sz);
            piece.render(stack, out, light, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
    }
}
