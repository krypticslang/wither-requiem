package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import tocraft.walkers.api.PlayerShape;
import tocraft.walkers.api.model.EntityUpdaters;

/**
 * The morph engine moves squid tentacles and chicken wings once per drawn frame, so they thrash at high frame rates.
 * Here they move once per game tick, like the real animals.
 */
public final class AmbientMotion {
    @Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void setup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                EntityUpdaters.register(EntityType.SQUID, (player, squid) -> {});
                EntityUpdaters.register(EntityType.GLOW_SQUID, (player, squid) -> {});
                EntityUpdaters.register(EntityType.CHICKEN, (player, chicken) -> {});
            });
        }
    }
    @Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT)
    public static final class Ticks {
        @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
            var mc = Minecraft.getInstance();
            if (e.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
            for (Player p : mc.level.players()) {
                var body = PlayerShape.getCurrentShape(p);
                if (body instanceof Squid squid) swim(p, squid);
                else if (body instanceof Chicken chicken) flap(p, chicken);
            }
        }
    }
    private static void swim(Player p, Squid squid) {
        squid.xBodyRotO = squid.xBodyRot;
        squid.zBodyRotO = squid.zBodyRot;
        squid.oldTentacleMovement = squid.tentacleMovement;
        squid.oldTentacleAngle = squid.tentacleAngle;
        squid.tentacleMovement = (squid.tentacleMovement + .15F) % Mth.TWO_PI;
        if (squid.tentacleMovement < squid.oldTentacleMovement) squid.oldTentacleMovement -= Mth.TWO_PI;
        squid.tentacleAngle = Mth.abs(Mth.sin(squid.tentacleMovement)) * Mth.PI * .25F;
        double dx = p.getX() - p.xOld, dy = p.getY() - p.yOld, dz = p.getZ() - p.zOld, flat = Math.sqrt(dx * dx + dz * dz);
        float lean = p.isInWaterOrBubble() && flat * flat + dy * dy > .0025 ? -(float) Mth.atan2(flat, dy) * Mth.RAD_TO_DEG : 0;
        squid.xBodyRot += (lean - squid.xBodyRot) * .1F;
    }
    private static void flap(Player p, Chicken chicken) {
        chicken.oFlap = chicken.flap;
        chicken.oFlapSpeed = chicken.flapSpeed;
        chicken.flapSpeed = Mth.clamp(chicken.flapSpeed + (p.onGround() ? -.3F : 1.2F), 0, 1);
        if (!p.onGround() && chicken.flapping < 1) chicken.flapping = 1;
        chicken.flapping *= .9F;
        chicken.flap += chicken.flapping * 2;
    }
    private AmbientMotion() {}
}
