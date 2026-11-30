package com.witherrequiem.death;

import java.util.Locale;
import java.util.Optional;

/** Broad classification of a death, used for sequence selection, icons and texts. */
public enum DeathCategory {
    WITHER, PLAYER, EXPLOSION, MOB, FALL, LAVA, FIRE, DROWNING, VOID, STARVATION, MAGIC, FREEZING, LIGHTNING, OTHER;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<DeathCategory> parse(String s) {
        if (s == null) return Optional.empty();
        try {
            return Optional.of(valueOf(s.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
