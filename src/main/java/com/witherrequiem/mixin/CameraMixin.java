package com.witherrequiem.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import tocraft.walkers.api.PlayerShape;

/** The morph engine only lowers the view of human-shaped bodies when sneaking; every possessed animal should duck too. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyeHeight()F"))
    private float witherrequiem$duck(Entity entity) {
        float eyes = entity.getEyeHeight();
        if (entity instanceof Player p && p.isShiftKeyDown() && !p.getAbilities().flying) {
            var shape = PlayerShape.getCurrentShape(p);
            if (shape != null && !tocraft.walkers.traits.TraitRegistry.has(shape, tocraft.walkers.traits.impl.HumanoidTrait.ID))
                return eyes - Math.max(.08F, Math.min(.35F, eyes * .18F));
        }
        return eyes;
    }
}
