package com.witherrequiem.server;

import com.witherrequiem.entity.Mango;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Mango repeats what his friend said, from where he is. Only touched by {@link VoicePlugin}, so only with Voice Chat. */
final class MangoEcho {
    private final Map<UUID, Mimicry> heard = new ConcurrentHashMap<>();
    private volatile VoicechatServerApi api;

    /** Called on the voice thread. */
    void hear(VoicechatServerApi voice, UUID speaker, byte[] frame) {
        api = voice;
        heard.computeIfAbsent(speaker, id -> new Mimicry()).hear(frame, System.currentTimeMillis());
    }

    void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 10 != 0 || api == null) return;
        heard.forEach((id, memory) -> {
            ServerPlayer friend = e.getServer().getPlayerList().getPlayer(id);
            Mango bird = friend == null ? null : MangoKeeper.listening(friend);
            if (bird == null) { heard.remove(id); return; } // nothing is kept once he is not there to hear it
            List<byte[]> phrase = memory.due(System.currentTimeMillis());
            if (phrase != null) say(api, bird, phrase);
        });
    }
    private static void say(VoicechatServerApi voice, Mango bird, List<byte[]> phrase) {
        OpusDecoder decoder = voice.createDecoder();
        short[] pcm = new short[0];
        for (byte[] frame : phrase) {
            short[] part = decoder.decode(frame);
            if (part == null) continue;
            int length = pcm.length;
            pcm = java.util.Arrays.copyOf(pcm, length + part.length);
            System.arraycopy(part, 0, pcm, length, part.length);
        }
        decoder.close();
        EntityAudioChannel channel = voice.createEntityAudioChannel(UUID.randomUUID(), voice.fromEntity(bird));
        if (channel == null || pcm.length == 0) return;
        channel.setDistance(16);
        OpusEncoder encoder = voice.createEncoder();
        var player = voice.createAudioPlayer(channel, encoder, Mimicry.parrot(pcm));
        player.setOnStopped(encoder::close);
        player.startPlaying();
    }
}
