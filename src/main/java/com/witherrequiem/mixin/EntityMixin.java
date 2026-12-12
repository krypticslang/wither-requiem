package com.witherrequiem.mixin;

import com.witherrequiem.client.SpiritVisuals;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client only: a creature touched by a ghost ability gets a vanilla outline in the colour of that ability. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$glow(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity)(Object)this;
        if (self.level().isClientSide && SpiritVisuals.glow(self.getId()) != 0) cir.setReturnValue(true);
    }
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$glowColour(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity)(Object)this;
        if (!self.level().isClientSide) return;
        int colour = SpiritVisuals.glow(self.getId());
        if (colour != 0) cir.setReturnValue(colour);
    }
}
