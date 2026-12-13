package com.witherrequiem.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/** The corrupted button: dark stone rimmed in the logo's purple, dripping like its letters. */
public final class ButtonStyle {
    /** @param state the row of vanilla's widget sheet: 46 disabled, 66 resting, 86 under the mouse */
    public static void draw(GuiGraphics g, int x, int y, int w, int h, int state) {
        boolean off = state == 46, over = state == 86;
        double pulse = .5 + .5 * Math.sin(Util.getMillis() / 260.0);
        if (over) { // a breathing glow around the one about to be pressed
            int glow = (int) (0x30 + 0x40 * pulse) << 24 | 0xE030FF;
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, glow);
        }
        g.fill(x, y, x + w, y + h, 0xFF12031F);
        int rim = off ? 0xFF3A2D48 : over ? 0xFFFF5CFF : 0xFF8A1FD6;
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, rim);
        g.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2,
                off ? 0xFF251E30 : over ? 0xFF6A10A8 : 0xFF36085E, off ? 0xFF17121F : over ? 0xFF3C0668 : 0xFF1A0330);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, off ? 0x20FFFFFF : 0x50FFB0FF); // lit top edge
        // Worn pixels, the same every frame for the same button.
        var grain = new java.util.Random(x * 31L + y);
        for (int i = 0; i < w / 9; i++) {
            int px = x + 3 + grain.nextInt(Math.max(1, w - 8)), py = y + 4 + grain.nextInt(Math.max(1, h - 9));
            g.fill(px, py, px + 2, py + 2, off ? 0x18FFFFFF : 0x28D050FF);
        }
        if (off) return;
        for (int i = 0; i < w / 28; i++) {
            int px = x + 5 + grain.nextInt(Math.max(1, w - 12)), drop = 1 + grain.nextInt(2) + (over && i % 2 == 0 ? (int) (pulse * 1.5) : 0); // short: the next button is 4 below
            g.fill(px - 1, y + h - 1, px + 3, y + h + drop + 1, 0xFF12031F);
            g.fill(px, y + h - 1, px + 2, y + h + drop, rim);
        }
    }
    private ButtonStyle() {}
}
