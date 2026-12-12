package com.witherrequiem.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What Mango has heard from his friend: the last whole phrase, kept in memory only, and when he says it back. */
final class Mimicry {
    /** Voice Chat sends a frame every 20 ms: shorter than half a second is a cough, longer than four seconds a speech. */
    static final int SHORTEST = 25, LONGEST = 200;
    private static final long PAUSE = 600;
    private final Random random = new Random();
    private final List<byte[]> hearing = new ArrayList<>();
    private List<byte[]> phrase;
    private long lastHeard, nextTime;

    synchronized void hear(byte[] frame, long now) {
        if (frame == null || frame.length == 0) return; // the end-of-talking marker
        if (now - lastHeard > PAUSE) finish();
        lastHeard = now;
        if (hearing.size() < LONGEST) hearing.add(frame.clone());
    }
    private void finish() {
        if (hearing.size() >= SHORTEST) phrase = new ArrayList<>(hearing);
        hearing.clear();
    }
    /** The phrase to repeat now, or null: never over his friend, and only every so often. */
    synchronized List<byte[]> due(long now) {
        if (now - lastHeard <= PAUSE) return null;
        finish();
        if (phrase == null) return null;
        if (nextTime == 0) nextTime = now + 3000 + random.nextInt(5000);
        if (now < nextTime) return null;
        nextTime = now + 20000 + random.nextInt(25000);
        List<byte[]> said = phrase;
        phrase = null;
        return said;
    }
    /** A small bird's voice: higher, quicker and softer. */
    static short[] parrot(short[] voice) {
        final double higher = 1.45, softer = .45;
        short[] out = new short[(int) (voice.length / higher)];
        for (int i = 0; i < out.length; i++) {
            double at = i * higher;
            int a = (int) at, b = Math.min(a + 1, voice.length - 1);
            out[i] = (short) ((voice[a] + (voice[b] - voice[a]) * (at - a)) * softer);
        }
        return out;
    }
}
