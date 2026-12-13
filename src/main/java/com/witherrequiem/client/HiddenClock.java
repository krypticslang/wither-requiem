package com.witherrequiem.client;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** The countdown nobody announced: a small red clock that surfaces somewhere on the title screen, glitches and goes. */
final class HiddenClock {
    private static final long EVERY = 7_000, SHOWN = 2_800;

    static void draw(GuiGraphics g, Font font, int width, int height, String clock) {
        long now = Util.getMillis(), at = now % EVERY;
        if (at >= SHOWN) return;
        var noise = new java.util.Random(now / 70);
        boolean breaking = at < 350 || at > SHOWN - 450;
        if (breaking && noise.nextInt(3) == 0) return;
        // Three places the game leaves empty; it never comes back to the same one twice in a row.
        int spot = (int) (now / EVERY % 3);
        int x = spot == 0 ? width / 2 - 165 : spot == 1 ? width / 2 + 165 : width / 2;
        int y = spot == 0 ? height / 4 + 62 : spot == 1 ? height / 4 + 90 : height - 24;
        x = Math.max(30, Math.min(width - 30, x));
        boolean twitch = breaking || noise.nextInt(14) == 0;
        if (twitch) {
            x += noise.nextInt(5) - 2;
            g.drawString(font, clock, x - font.width(clock) / 2 - 1, y, 0x6000E5FF, false);
            g.drawString(font, clock, x - font.width(clock) / 2 + 1, y, 0x60B030FF, false);
        }
        String text = clock;
        if (twitch && noise.nextBoolean()) {
            var broken = new StringBuilder(clock);
            broken.setCharAt(noise.nextInt(broken.length()), "#/_%".charAt(noise.nextInt(4)));
            text = broken.toString();
        }
        g.drawString(font, text, x - font.width(clock) / 2, y, 0xD0FF2A3C, false);
    }
    private HiddenClock() {}
}
