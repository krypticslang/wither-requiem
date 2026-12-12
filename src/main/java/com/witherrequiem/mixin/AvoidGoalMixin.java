package com.witherrequiem.mixin;

import com.witherrequiem.server.Possession;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A ghost inside an animal is not a person: foxes, rabbits and the like do not run from it. */
@Mixin(AvoidEntityGoal.class)
public abstract class AvoidGoalMixin<T extends LivingEntity> {
    @Shadow protected T toAvoid;
    @Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
    private void witherrequiem$notAPerson(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && toAvoid instanceof Player p && Possession.isPossessing(p)) cir.setReturnValue(false);
    }
}
