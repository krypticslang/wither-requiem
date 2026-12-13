package com.witherrequiem.mixin;

import net.minecraft.client.GameNarrator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameNarrator.class)
public interface NarratorAccessor {
    /** The system voice itself: stopping it through the game does nothing when the narrator is switched off. */
    @Accessor("narrator") com.mojang.text2speech.Narrator witherrequiem$voice();
}
