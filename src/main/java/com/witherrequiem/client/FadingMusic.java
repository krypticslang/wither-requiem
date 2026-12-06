package com.witherrequiem.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Music that fades in on start and fades out (then stops itself) on request. */
public final class FadingMusic extends AbstractTickableSoundInstance {
    private final float peak, fadeInSec, fadeOutSec;
    private final long start = System.nanoTime();
    private long outStart = -1;

    public FadingMusic(SoundEvent event, float peak, float fadeInSec, float fadeOutSec) {
        this(event, peak, fadeInSec, fadeOutSec, false);
    }

    public FadingMusic(SoundEvent event, float peak, float fadeInSec, float fadeOutSec, boolean loop) {
        super(event, SoundSource.MUSIC, RandomSource.create());
        this.peak = peak; this.fadeInSec = fadeInSec; this.fadeOutSec = fadeOutSec;
        this.volume = 0.001f;
        this.looping = loop;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
    }

    public void fadeOut() { if (outStart < 0) outStart = System.nanoTime(); }

    @Override
    public void tick() {
        float in = Fx.clamp((System.nanoTime() - start) / 1e9f / fadeInSec);
        float out = outStart < 0 ? 0 : Fx.clamp((System.nanoTime() - outStart) / 1e9f / fadeOutSec);
        this.volume = Math.max(0.0001f, peak * in * (1 - out));
        if (out >= 1f) stop();
    }
}
