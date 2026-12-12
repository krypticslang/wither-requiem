package com.witherrequiem.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import tocraft.walkers.api.PlayerShape;

/** For ghosts: every survivor's name and real vanilla hearts above their head, visible through walls and small enough not to clutter. */
@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public final class GhostTags {
    private static final ResourceLocation ICONS = new ResourceLocation("minecraft","textures/gui/icons.png");
    private static final ResourceLocation TOXIC = new ResourceLocation("witherrequiem","textures/gui/toxin_icons.png");
    private static final ResourceLocation GOLDEN = new ResourceLocation("witherrequiem","textures/gui/fortified_icons.png");
    private static final int MAX_PER_ROW = 10, MAX_ROWS = 2;

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        if (!(SpectatorUi.spectating() && !GhostHud.piloting())) return;
        var camera = event.getCamera().getPosition(); var pose = event.getPoseStack(); float pt = event.getPartialTick();
        var buffers = mc.renderBuffers().bufferSource();
        boolean any = false;
        for (Player p : mc.level.players()) {
            if (!tagged(p)) continue;
            double x = Mth.lerp(pt, p.xOld, p.getX()) - camera.x, y = Mth.lerp(pt, p.yOld, p.getY()) - camera.y + p.getBbHeight() + .25,
                    z = Mth.lerp(pt, p.zOld, p.getZ()) - camera.z;
            double dist = Math.sqrt(x * x + y * y + z * z);
            if (dist > 160) continue;
            float s = (float)(.028 * Math.max(1, dist / 8)); // big, and the same size on screen beyond 8 blocks
            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.scale(-s, -s, s);
            draw(mc.font, pose, buffers, p);
            pose.popPose();
            any = true;
        }
        if (any) buffers.endBatch();
    }

    private static boolean tagged(Player p) {
        var mc = Minecraft.getInstance();
        return p != mc.player && p != mc.getCameraEntity() && p.isAlive() && !p.isSpectator() && PlayerShape.getCurrentShape(p) == null;
    }
    /** Our tag already carries the name, so the vanilla one must not be drawn over the hearts. */
    @SubscribeEvent public static void nameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getEntity() instanceof Player p && !mc.options.hideGui && (SpectatorUi.spectating() && !GhostHud.piloting()) && tagged(p))
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    private static void draw(Font font, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, Player p) {
        String name = p.getGameProfile().getName();
        Matrix4f m = pose.last().pose();
        int rows = (int)Math.ceil(Math.min(2 * MAX_PER_ROW * MAX_ROWS, Math.ceil(p.getMaxHealth())) / (2.0 * MAX_PER_ROW));
        font.drawInBatch(name, -font.width(name) / 2F, -19 - (Math.max(1, rows) - 1) * 9, p.getId() == GhostHud.chosen() ? 0xFF000000 | GhostHud.color(GhostHud.armedPerk()) : 0xFFFFFFFF, false, m, buffers, Font.DisplayMode.SEE_THROUGH, 0x55000000, LightTexture.FULL_BRIGHT);
        int max = Math.max(1, (int)Math.ceil(p.getMaxHealth()));
        int unit = Math.max(1, (int)Math.ceil(max / (2.0 * MAX_PER_ROW * MAX_ROWS))); // each heart is worth more on huge health pools
        int hearts = (int)Math.ceil(max / (2.0 * unit)), hp = (int)Math.ceil(p.getHealth());
        VertexConsumer v = buffers.getBuffer(RenderType.textSeeThrough(SpiritVisuals.shielded(p.getId()) ? GOLDEN : SpiritVisuals.toxic(p.getId()) ? TOXIC : ICONS)); // golden under the shield, sickly under the toxin
        int frame = (SpiritVisuals.shielded(p.getId()) || SpiritVisuals.toxic(p.getId())) ? 90 * SpiritVisuals.heartFrame() : 0;
        for (int i = 0; i < hearts; i++) {
            int row = i / MAX_PER_ROW, inRow = Math.min(MAX_PER_ROW, hearts - row * MAX_PER_ROW);
            float x = -(inRow * 8 + 1) / 2F + (i % MAX_PER_ROW) * 8, y = -9 - row * 9; // rows stack upwards, away from the head
            quad(v, m, x, y, 16, 0);
            int points = hp - 2 * unit * i;
            if (points > 0) quad(v, m, x, y, 52 + (points <= unit ? 9 : 0), frame);
        }
    }
    private static void quad(VertexConsumer v, Matrix4f m, float x, float y, int u, int w) {
        float u0 = u / 256F, u1 = (u + 9) / 256F, v0 = w / 256F, v1 = (w + 9) / 256F;
        v.vertex(m, x, y + 9, 0).color(255, 255, 255, 255).uv(u0, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        v.vertex(m, x + 9, y + 9, 0).color(255, 255, 255, 255).uv(u1, v1).uv2(LightTexture.FULL_BRIGHT).endVertex();
        v.vertex(m, x + 9, y, 0).color(255, 255, 255, 255).uv(u1, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
        v.vertex(m, x, y, 0).color(255, 255, 255, 255).uv(u0, v0).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
    private GhostTags() {}
}
