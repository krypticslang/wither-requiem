package com.witherrequiem.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NearestAttackableTargetGoal.class)
public interface TargetGoalAccessor {
    @Accessor("targetType") Class<? extends LivingEntity> witherrequiem$type();
    @Accessor("targetConditions") TargetingConditions witherrequiem$conditions();
}
