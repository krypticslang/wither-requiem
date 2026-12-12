package com.witherrequiem.mixin;

import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Creeper.class)
public interface CreeperSwellAccessor {
    @Accessor void setSwell(int ticks);
    @Accessor void setOldSwell(int ticks);
}
