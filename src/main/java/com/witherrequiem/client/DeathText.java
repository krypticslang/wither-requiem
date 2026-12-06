package com.witherrequiem.client;

import com.witherrequiem.death.DeathInfo;
import net.minecraft.client.resources.language.I18n;

/** Death wording derived from the real damage source (never assumed). */
public final class DeathText {
    private DeathText() {}

    public static String cause(DeathInfo info) {
        if (info.hasKiller()) return info.killerIsPlayer
                ? I18n.get("witherrequiem.death.by_player", info.killerName.getString())
                : I18n.get("witherrequiem.death.by_mob", info.killerName.getString());
        return switch (info.category) {
            case FALL, LAVA, VOID, FIRE, DROWNING, EXPLOSION, STARVATION, FREEZING, LIGHTNING, WITHER ->
                    I18n.get("witherrequiem.death.cause." + info.category.key());
            default -> info.vanillaMessage.getString();
        };
    }

    /** Short third-person line for the banner. */
    public static String shortLine(DeathInfo info) {
        if (info.hasKiller()) return I18n.get("witherrequiem.death.short.killer", info.killerName.getString());
        return switch (info.category) {
            case FALL, LAVA, VOID, FIRE, DROWNING, EXPLOSION, STARVATION, FREEZING, LIGHTNING, WITHER ->
                    I18n.get("witherrequiem.death.short." + info.category.key());
            default -> I18n.get("witherrequiem.death.short.unknown");
        };
    }
}
