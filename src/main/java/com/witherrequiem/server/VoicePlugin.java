package com.witherrequiem.server;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;

import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Beyond-the-grave radio. The living and the dead cannot hear each other at all, unless a living player holds a
 * Beyond Radio: then the dead reach them as a ghostly, echoing transmission (no distance limit) and the living
 * reach the dead as a crackling radio voice. Dead players always hear each other clearly.
 * During Last Man Standing the survivor hears nothing. Loaded only by Simple Voice Chat when installed.
 */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    private static final String RADIO_CATEGORY = "cd_radio" /* Voice Chat limits category ids to 16 chars; longer ones fail to send */;
    private static final int RATE = 48000;
    private static final int BUF = 24000;

    /** Per-speaker audio state: codecs plus filter memory so effects stay continuous across 20 ms frames. */
    private static final class Codec {
        final VoicechatServerApi api;
        final OpusDecoder dec; final OpusEncoder enc;
        final Map<String, OpusEncoder> encs = new ConcurrentHashMap<>();
        double hLow, hLp1, hLp2, hold; int holdN; boolean crackle; int crackleLeft;
        OpusEncoder enc(String key) { return encs.computeIfAbsent(key, k -> api.createEncoder()); }
        final short[] echo = new short[BUF]; int pos;
        double lp, hpLow, phase, wobble, env; final Random rnd = new Random();
        Codec(VoicechatServerApi api) { this.api = api; dec = api.createDecoder(); enc = api.createEncoder(); }
    }

    private static final Logger LOG = LogUtils.getLogger();
    private final Map<UUID, Long> lastLog = new ConcurrentHashMap<>();
    private final Map<UUID, StaticAudioChannel> loopChannels = new ConcurrentHashMap<>();
    private final Map<UUID, Codec> codecs = new ConcurrentHashMap<>();

    @Override public String getPluginId() { return "witherrequiem"; }

    private final MangoEcho mango = new MangoEcho();

    @Override public void initialize(VoicechatApi a) { net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(mango::tick); }

    @Override
    public void registerEvents(EventRegistration reg) {
        reg.registerEvent(MicrophonePacketEvent.class, this::onMic);
        reg.registerEvent(LocationalSoundPacketEvent.class, this::onSound);
        reg.registerEvent(EntitySoundPacketEvent.class, this::onSound);
        reg.registerEvent(StaticSoundPacketEvent.class, this::onSound);
    }

    /** Block normal living-to-dead delivery; only our radio packets (tagged by category) may pass. */
    private void onSound(SoundPacketEvent<?> e) {
        if (!Voice.enabled()) return;
        var packet = (de.maxhenkel.voicechat.api.packets.SoundPacket) e.getPacket();
        if (RADIO_CATEGORY.equals(packet.getCategory())) return;
        var rc = e.getReceiverConnection();
        if (rc == null || !(rc.getPlayer().getPlayer() instanceof ServerPlayer receiver) || !Voice.isGhost(receiver)) return;
        ServerPlayer sender = receiver.server.getPlayerList().getPlayer(packet.getSender());
        if (sender != null && !Voice.isGhost(sender) && !Possession.isPossessing(receiver)) e.cancel(); // a worn body has ears
    }

    private void onMic(MicrophonePacketEvent e) {
        try {
            handleMic(e);
        } catch (RuntimeException ex) { // never let a bug here break everyone's voice
            LOG.error("witherrequiem voice plugin error", ex);
        }
    }

    private void handleMic(MicrophonePacketEvent e) {
        VoicechatServerApi v = e.getVoicechat();
        VoicechatConnection sc = e.getSenderConnection();
        if (sc == null || !(sc.getPlayer().getPlayer() instanceof ServerPlayer sender)) return;
        Voice.markMic(sender.getUUID());
        // Mango listens to the living, and only while he is at hand (the check is a plain read, safe off the server thread).
        if (!Voice.isGhost(sender) && !e.getPacket().isWhispering() && MangoKeeper.friend(sender.getUUID()))
            mango.hear(v, sender.getUUID(), e.getPacket().getOpusEncodedData());
        if (!Voice.enabled()) return; // kill switch: behave exactly like vanilla Simple Voice Chat

        String lb = Voice.loopback(sender.getUUID());
        if (lb != null) { // /cdtest voice: hear yourself through the ghost or radio filter
            e.cancel();
            Codec c = codecs.computeIfAbsent(sender.getUUID(), id -> new Codec(v));
            byte[] out = process(c, e.getPacket().getOpusEncodedData(), "ghost".equals(lb));
            // the client ignores audio whose sender is itself, so the echo comes from a synthetic channel instead
            StaticAudioChannel ch = loopChannels.computeIfAbsent(sender.getUUID(), id -> {
                StaticAudioChannel c2 = v.createStaticAudioChannel(UUID.randomUUID(), v.fromServerLevel(sender.level()), sc);
                if (c2 != null) c2.setCategory(RADIO_CATEGORY);
                return c2;
            });
            if (ch != null && out != null) ch.send(out);
            else if (Voice.debug()) LOG.info("[voice-debug] loopback: channel={} data={}", ch != null, out != null);
            return;
        }
        boolean ghost = Voice.isGhost(sender);
        if (Voice.debug()) debugLog(v, sender, ghost);
        if (!ghost && !Voice.canTransmit(sender)) return; // the living without a radio speak normally

        var packet = e.getPacket();
        if (ghost) e.cancel();
        byte[] radio = null;
        Codec codec = codecs.computeIfAbsent(sender.getUUID(), id -> new Codec(v));
        short[] pcm = null; // decoded once per packet: the decoder is stateful
        byte[] ghostlyBytes = null;
        short[] heavy = null;
        Map<Integer, byte[]> heavyByGain = new java.util.HashMap<>();
        var shape = ghost ? Possession.shapeOf(sender) : null;
        double reach = packet.isWhispering() ? WHISPER_REACH : BEAST_REACH;

        for (ServerPlayer r : sender.server.getPlayerList().getPlayers()) {
            if (r == sender) continue;
            VoicechatConnection conn = v.getConnectionOf(r.getUUID());
            if (conn == null || !conn.isConnected()) continue;
            boolean rGhost = Voice.isGhost(r), rWorn = Possession.isPossessing(r);

            // In a mob's body a ghost is a player again, heard from the mob: only the survivors nearby hear them, no radio.
            if (shape != null) {
                if (rGhost && !rWorn || r.level() != sender.level() || r.distanceToSqr(sender) >= reach * reach || Voice.isSilenced(r.getUUID())) continue;
                v.sendEntitySoundPacketTo(conn, packet.entitySoundPacketBuilder().entityUuid(sender.getUUID())
                        .opusEncodedData(packet.getOpusEncodedData()).distance((float) reach).whispering(packet.isWhispering()).build());
                continue;
            }
            // And they hear only the living, by ear: neither the dead nor a radio reaches inside.
            if (rWorn) continue;

            if (ghost && rGhost) { // dead to dead: clear
                v.sendStaticSoundPacketTo(conn, packet.toStaticSoundPacket());
            } else if (ghost) { // dead to living: only through a radio, any distance
                var rs = Voice.radioState(r.getUUID());
                if (rs.tier() == 0 || Voice.isSilenced(r.getUUID())) continue;
                if (pcm == null) { pcm = codec.dec.decode(packet.getOpusEncodedData()); if (pcm == null) return; }
                byte[] data;
                if (rs.tier() == 2) { // in hand: ghostly, full volume
                    if (ghostlyBytes == null) { short[] c2 = pcm.clone(); ghostly(codec, c2); ghostlyBytes = codec.enc("g").encode(c2); }
                    data = ghostlyBytes;
                } else { // in a pocket or on the ground: quieter and heavily radio-filtered
                    if (heavy == null) { heavy = pcm.clone(); heavy(codec, heavy); }
                    int bucket = Math.max(1, Math.round(rs.gain() * 10));
                    data = heavyByGain.get(bucket);
                    if (data == null) {
                        short[] c2 = heavy.clone();
                        double g = bucket / 10.0;
                        for (int i = 0; i < c2.length; i++) c2[i] = (short) clamp(c2[i] * g);
                        data = codec.enc("h" + bucket).encode(c2);
                        heavyByGain.put(bucket, data);
                    }
                }
                v.sendStaticSoundPacketTo(conn, packet.staticSoundPacketBuilder().opusEncodedData(data).category(RADIO_CATEGORY).build());
                Voice.markRx(r.getUUID()); Voice.markHeard(r.getUUID(), sender.getUUID());
            } else if (rGhost) { // living with a radio to the dead: crackling radio voice
                if (radio == null) {
                    radio = process(codec, packet.getOpusEncodedData(), false);
                    if (radio == null) return;
                }
                v.sendStaticSoundPacketTo(conn, packet.staticSoundPacketBuilder().opusEncodedData(radio).category(RADIO_CATEGORY).build());
            }
        }
    }

    private static final double BEAST_REACH = 32, WHISPER_REACH = 10;
    /** Once every 2 s per speaker: who is speaking, in what state, and what each listener's connection looks like. */
    private void debugLog(VoicechatServerApi v, ServerPlayer sender, boolean ghost) {
        long now = System.nanoTime();
        Long last = lastLog.get(sender.getUUID());
        if (last != null && now - last < 2_000_000_000L) return;
        lastLog.put(sender.getUUID(), now);
        StringBuilder sb = new StringBuilder("[voice-debug] ").append(sender.getGameProfile().getName())
                .append(" ghost=").append(ghost).append(" radio=").append(Voice.hasRadio(sender)).append(" -> ");
        for (ServerPlayer r : sender.server.getPlayerList().getPlayers()) {
            if (r == sender) continue;
            VoicechatConnection c = v.getConnectionOf(r.getUUID());
            sb.append(r.getGameProfile().getName()).append("{voiceConn=").append(c != null && c.isConnected())
              .append(", ghost=").append(Voice.isGhost(r)).append(", radio=").append(Voice.hasRadio(r)).append("} ");
        }
        LOG.info(sb.toString());
    }

    private byte[] process(Codec c, byte[] opus, boolean ghostly) {
        if (opus == null || opus.length == 0) return null;
        short[] pcm = c.dec.decode(opus);
        if (pcm == null) return null;
        if (ghostly) ghostly(c, pcm); else radio(c, pcm);
        return c.enc.encode(pcm);
    }

    /**
     * Voice from beyond the grave, kept fully intelligible: full bandwidth, a short detuned double (chorus, ~14 ms,
     * not an echo), a warm low shelf, a faint sub-bass rumble that follows the voice and a trace of breath.
     */
    private static void ghostly(Codec c, short[] pcm) {
        for (int i = 0; i < pcm.length; i++) {
            double x = pcm[i];
            c.echo[c.pos] = (short) x;
            c.wobble += 2 * Math.PI * 0.45 / RATE;
            double dly = 700 + 55 * Math.sin(c.wobble);                  // slowly drifting double
            double idx = c.pos - dly;
            int i0 = (int) Math.floor(idx);
            double fr = idx - i0;
            double d = c.echo[Math.floorMod(i0, BUF)] * (1 - fr) + c.echo[Math.floorMod(i0 + 1, BUF)] * fr;
            c.lp += (x - c.lp) * 0.06;                                    // low band for body
            c.env += (Math.abs(x) - c.env) * 0.002;                       // voice loudness
            c.phase += 2 * Math.PI * 52 / RATE;
            double sub = Math.sin(c.phase) * Math.min(c.env, 6000) * 0.28;
            double out = x * 0.92 + d * 0.48 + c.lp * 0.38 + sub;
            if (c.env > 250) out += (c.rnd.nextDouble() - .5) * 90;       // faint breath
            c.pos = (c.pos + 1) % BUF;
            pcm[i] = (short) clamp(30000 * Math.tanh(out / 30000));       // soft clip, no harsh distortion
        }
    }

    /** Radio left in a pocket or on the floor: narrow, crushed, over-driven, with heavy static and dropouts. */
    private static void heavy(Codec c, short[] pcm) {
        for (int i = 0; i < pcm.length; i++) {
            c.hLow += (pcm[i] - c.hLow) * 0.07;
            double hp = pcm[i] - c.hLow;                       // drop the lows (> ~500 Hz)
            c.hLp1 += (hp - c.hLp1) * 0.22;
            c.hLp2 += (c.hLp1 - c.hLp2) * 0.22;                // and the highs (< ~1.8 kHz)
            if (c.holdN++ % 4 == 0) c.hold = c.hLp2;           // sample-and-hold: crushed, 12 kHz
            double x = Math.tanh(c.hold * 3.2 / 9000.0) * 15000.0;
            if (c.crackleLeft > 0) { c.crackleLeft--; x *= 0.15; }
            else if (c.rnd.nextInt(9000) == 0) c.crackleLeft = 300 + c.rnd.nextInt(900); // brief signal dropout
            x += (c.rnd.nextDouble() - .5) * (Math.abs(c.hold) > 150 ? 1400 : 700);
            pcm[i] = (short) clamp(x);
        }
    }

    /** Walkie-talkie: band-limited (300 Hz - 3 kHz), soft-clipped, with static. */
    private static void radio(Codec c, short[] pcm) {
        for (int i = 0; i < pcm.length; i++) {
            c.hpLow += (pcm[i] - c.hpLow) * 0.04;
            double hp = pcm[i] - c.hpLow;
            c.lp += (hp - c.lp) * 0.40;
            double x = Math.tanh(c.lp / 9000.0) * 14000.0;
            if (Math.abs(c.lp) > 200) x += (c.rnd.nextDouble() - .5) * 420;
            pcm[i] = (short) clamp(x * 0.9);
        }
    }

    private static double clamp(double v) { return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v)); }
}
