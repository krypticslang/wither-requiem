package com.witherrequiem.mixin;

import com.witherrequiem.client.DragonCinema;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While the stand-ins are on, the real dragon and players are not drawn. */
@Mixin(EntityRenderDispatcher.class)
public abstract class CinemaHideMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void witherrequiem$offStage(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (DragonCinema.hides(entity)) cir.setReturnValue(false);
    }
}
