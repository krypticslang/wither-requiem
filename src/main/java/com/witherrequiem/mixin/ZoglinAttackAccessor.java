package com.witherrequiem.mixin;

import net.minecraft.world.entity.monster.Zoglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Zoglin.class)
public interface ZoglinAttackAccessor {
    @Accessor void setAttackAnimationRemainingTicks(int ticks);
}
