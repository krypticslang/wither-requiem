package com.witherrequiem.mixin;

import net.minecraft.world.entity.monster.hoglin.Hoglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Hoglin.class)
public interface HoglinAttackAccessor {
    @Accessor void setAttackAnimationRemainingTicks(int ticks);
}
