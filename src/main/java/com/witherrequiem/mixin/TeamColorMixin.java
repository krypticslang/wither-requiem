package com.witherrequiem.mixin;

import com.witherrequiem.client.GhostOutline;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Paints the outline of the ghosts violet. */
@Mixin(Entity.class)
public abstract class TeamColorMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$ghostColor(CallbackInfoReturnable<Integer> cir) {
        if (GhostOutline.marked((Entity) (Object) this)) cir.setReturnValue(GhostOutline.COLOR);
    }
}
