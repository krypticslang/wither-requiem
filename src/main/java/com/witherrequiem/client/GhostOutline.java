package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;
import java.util.HashSet;
import java.util.Set;

/**
 * Only the dead see it: every other ghost, free or inside an animal, has a violet outline, through walls too.
 * The glowing flag is set just for this client's entity pass, so the living never see anything.
 */
@Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT)
public abstract class GhostOutline extends Entity {
    public static final int COLOR = 0xB88CFF;
    private static final Set<Entity> MARKED = new HashSet<>();
    private GhostOutline(EntityType<?> type, Level level) { super(type, level); }

    public static boolean marked(Entity e) { return !MARKED.isEmpty() && e.level().isClientSide && MARKED.contains(e); }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) { names(event); restore(); return; }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
        restore();
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        if (!mc.player.isSpectator() && PlayerShape.getCurrentShape(mc.player) == null) return; // the living see nothing
        for (Player p : mc.level.players()) {
            if (p == mc.player || p == mc.getCameraEntity() || !p.isAlive() || p.isCurrentlyGlowing()
                    || !p.isSpectator() && PlayerShape.getCurrentShape(p) == null) continue;
            MARKED.add(p);
            p.getEntityData().set(DATA_SHARED_FLAGS_ID, (byte) (p.getEntityData().get(DATA_SHARED_FLAGS_ID) | (1 << FLAG_GLOWING)));
        }
    }
    /** Who is in there: the ghost's name over its outline, readable through walls like the outline itself. */
    private static void names(RenderLevelStageEvent event) {
        if (MARKED.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Entity e : MARKED) {
            if (!(e instanceof Player p)) continue;
            var body = PlayerShape.getCurrentShape(p);
            var at = p.getPosition(event.getPartialTick());
            double top = (body != null ? body.getBbHeight() : p.getBbHeight()) + .45;
            String name = p.getGameProfile().getName();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y + top - camera.y, at.z - camera.z);
            pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            pose.scale(-.025F, -.025F, .025F);
            mc.font.drawInBatch(name, -mc.font.width(name) / 2F, 0, 0xFF000000 | COLOR, false, pose.last().pose(), buffers,
                    net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0x55000000, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        buffers.endBatch();
    }
    /** Ours replaces the vanilla tag, so the name is not written twice. */
    @SubscribeEvent public static void nameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (marked(event.getEntity())) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }
    private static void restore() {
        for (Entity e : MARKED) e.getEntityData().set(DATA_SHARED_FLAGS_ID, (byte) (e.getEntityData().get(DATA_SHARED_FLAGS_ID) & ~(1 << FLAG_GLOWING)));
        MARKED.clear();
    }
}
