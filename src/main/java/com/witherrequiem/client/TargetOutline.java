package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Render-only access to Entity's protected shared flags, scoped to the vanilla entity pass. */
@Mod.EventBusSubscriber(modid="witherrequiem",value=Dist.CLIENT)
public abstract class TargetOutline extends Entity {
    private TargetOutline(EntityType<?> type, Level level) { super(type,level); }
    private static Player highlighted;

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) { restore(); return; }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) return;
        restore();
        if (!SpectatorUi.spectating() || GhostHud.piloting() || Minecraft.getInstance().options.hideGui) return;
        Player target = SurvivorTarget.tracked();
        if (target == null || target.isCurrentlyGlowing()) return;
        highlighted = target;
        var data = target.getEntityData();
        data.set(DATA_SHARED_FLAGS_ID,(byte)(data.get(DATA_SHARED_FLAGS_ID) | (1 << FLAG_GLOWING)));
    }
    static void restore() {
        if (highlighted == null) return;
        var data = highlighted.getEntityData();
        data.set(DATA_SHARED_FLAGS_ID,(byte)(data.get(DATA_SHARED_FLAGS_ID) & ~(1 << FLAG_GLOWING)));
        highlighted = null;
    }
}
