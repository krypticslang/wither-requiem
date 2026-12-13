package com.witherrequiem.client;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationSerializing;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraftforge.fml.ModList;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Emotes on the film's stand-ins, through Player Animator. Without that library (it comes with Emotecraft) they simply
 * stand there; nothing outside {@link Player} touches its classes.
 */
final class Emotes {
    static void play(AbstractClientPlayer who, String emote) {
        if (ModList.get().isLoaded("playeranimator")) Player.play(who, emote);
    }

    static void tick(AbstractClientPlayer who) {
        if (ModList.get().isLoaded("playeranimator")) Player.tick(who);
    }

    private static final class Player {
        private static final Map<String, KeyframeAnimation> loaded = new HashMap<>();
        private static final Map<AbstractClientPlayer, ModifierLayer<IAnimation>> layers = new WeakHashMap<>();

        /** `emote` of null lets go of whatever was playing. */
        static void play(AbstractClientPlayer who, String emote) {
            var layer = layers.computeIfAbsent(who, p -> {
                var made = new ModifierLayer<IAnimation>();
                ((IAnimatedPlayer) p).getAnimationStack().addAnimLayer(1000, made);
                return made;
            });
            var animation = emote == null ? null : loaded.computeIfAbsent(emote, Player::read);
            layer.setAnimation(animation == null ? null : new KeyframeAnimationPlayer(animation));
        }

        /** The stand-ins are never ticked by the game, so their animations are. */
        static void tick(AbstractClientPlayer who) {
            ((IAnimatedPlayer) who).getAnimationStack().tick();
        }

        private static KeyframeAnimation read(String emote) {
            try (var in = Emotes.class.getResourceAsStream("/assets/witherrequiem/emotes/" + emote + ".json")) {
                return in == null ? null : AnimationSerializing.deserializeAnimation(in).get(0);
            } catch (IOException | RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Could not read emote {}: {}", emote, e.toString());
                return null;
            }
        }
    }
}
