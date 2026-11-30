package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Custom music events declared in assets/witherrequiem/sounds.json. */
public final class Sounds {
    public static final SoundEvent DEATH = SoundEvent.createVariableRangeEvent(new ResourceLocation(WitherRequiem.MOD_ID, "death_music"));
    public static final SoundEvent LAST_MAN = SoundEvent.createVariableRangeEvent(new ResourceLocation(WitherRequiem.MOD_ID, "lastman_music"));

    public static final SoundEvent BOOM = SoundEvent.createVariableRangeEvent(new ResourceLocation(WitherRequiem.MOD_ID, "boom"));

    private Sounds() {}
}
