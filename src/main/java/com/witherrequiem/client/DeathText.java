package com.witherrequiem.client;

import com.witherrequiem.death.DeathInfo;

/** Death wording derived from the real damage source (never assumed). */
public final class DeathText {
    private DeathText() {}

    public static String cause(DeathInfo info) {
        if (info.hasKiller()) {
            String k = info.killerName.getString();
            return (info.killerIsPlayer ? "Has sido eliminado por " : "Has sido asesinado por ") + k + ".";
        }
        return switch (info.category) {
            case FALL -> "Has muerto por caída.";
            case LAVA -> "Has sido consumido por la lava.";
            case VOID -> "Has desaparecido en el vacío.";
            case FIRE -> "Has muerto abrasado por el fuego.";
            case DROWNING -> "Te has ahogado.";
            case EXPLOSION -> "Has volado por los aires.";
            case STARVATION -> "Has muerto de hambre.";
            case FREEZING -> "Te has congelado.";
            case LIGHTNING -> "Te ha alcanzado un rayo.";
            case WITHER -> "Te ha consumido la marchitez del Wither.";
            default -> info.vanillaMessage.getString();
        };
    }

    /** Short third-person line for the banner. */
    public static String shortLine(DeathInfo info) {
        if (info.hasKiller()) return "A manos de: " + info.killerName.getString();
        return switch (info.category) {
            case FALL -> "Causa: caída";
            case LAVA -> "Causa: lava";
            case VOID -> "Causa: el vacío";
            case FIRE -> "Causa: fuego";
            case DROWNING -> "Causa: ahogamiento";
            case EXPLOSION -> "Causa: explosión";
            case STARVATION -> "Causa: hambre";
            case FREEZING -> "Causa: congelación";
            case LIGHTNING -> "Causa: un rayo";
            case WITHER -> "Causa: la marchitez";
            default -> "Causa desconocida";
        };
    }
}
