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
    private float level = 1, wanted = 1;
    private int skipping;
    /** A scratched record for a moment: the sound catches, drops out and catches again. */
    void skip(int ticks) { skipping = ticks; }
    /** Turns it down (or back up) by degrees. */
    void duck(float to) { wanted = to; }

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
        level += (wanted - level) * .12f;
        this.volume = Math.max(0.0001f, peak * in * (1 - out) * level);
        pitch = 1;
        if (skipping > 0) {
            skipping--;
            if (skipping / 2 % 2 == 0) volume = 0.0001f;
            else pitch = skipping / 4 % 2 == 0 ? 1.12f : .84f;
        }
        if (out >= 1f) stop();
    }
}
