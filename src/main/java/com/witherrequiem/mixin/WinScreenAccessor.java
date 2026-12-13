package com.witherrequiem.mixin;

import net.minecraft.client.gui.screens.WinScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WinScreen.class)
public interface WinScreenAccessor {
    @Accessor("scroll") float witherrequiem$scroll();
    @Accessor("scroll") void witherrequiem$scroll(float value);
}
