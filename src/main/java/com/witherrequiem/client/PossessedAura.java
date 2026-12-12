package com.witherrequiem.client;

import com.witherrequiem.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;

/** The only hint that a creature has a ghost inside: now and then a small purple wisp drifts off its body. */
@Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT)
public final class PossessedAura {
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        var mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            LivingEntity body = PlayerShape.getCurrentShape(p); // only a possessing ghost wears an animal
            if (body == null || (p.tickCount + p.getId()) % 7 != 0 || p.isInvisible()) continue;
            if (p == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) continue; // never in your own eyes
            var random = mc.level.random;
            double angle = random.nextDouble() * Math.PI * 2, radius = body.getBbWidth() * .55;
            mc.level.addParticle(ModParticles.SPIRIT_WISP.get(), p.getX() + Math.cos(angle) * radius,
                    p.getY() + body.getBbHeight() * (.15 + .7 * random.nextDouble()), p.getZ() + Math.sin(angle) * radius, 0, -.015, 0);
        }
    }
    private PossessedAura() {}
}
