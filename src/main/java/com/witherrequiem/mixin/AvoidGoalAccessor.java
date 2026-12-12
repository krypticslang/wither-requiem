package com.witherrequiem.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AvoidEntityGoal.class)
public interface AvoidGoalAccessor {
    @Accessor("avoidClass") Class<? extends LivingEntity> witherrequiem$avoided();
}
