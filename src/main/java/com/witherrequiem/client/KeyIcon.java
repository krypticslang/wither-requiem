package com.witherrequiem.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import java.util.Locale;
import java.util.Map;

/** Pixel-art key prompts: a little keycap with the key inside, or a mouse with the pressed button lit. Drawn with plain fills, so every pixel stays square. */
final class KeyIcon {
    static final int HEIGHT = 11, MOUSE_WIDTH = 9;
    private static final int OUTLINE = 0x1A1420, FACE = 0x4A3C5C, TOP = 0x6B5A82, SHADOW = 0x2E2438, BODY = 0x4A3C5C;
    private static final Map<String, String> SHORT = Map.of("SPACE", "SPC", "LEFT SHIFT", "SHFT", "RIGHT SHIFT", "SHFT", "LEFT CONTROL", "CTRL",
            "RIGHT CONTROL", "CTRL", "LEFT ALT", "ALT", "RIGHT ALT", "ALT", "CAPS LOCK", "CAPS", "ENTER", "ENT", "TAB", "TAB");
    // 9x11 mouse. O outline, B body, D divider, L the lit button.
    private static final String[] MOUSE = {".OOOOOOO.", "O%%%%%%%O", "O%%%%%%%O", "O%%%%%%%O", "ODDDDDDDO", "OBBBBBBBO", "OBBBBBBBO", "OBBBBBBBO", "OBBBBBBBO", ".OBBBBBO.", "..OOOOO.."};

    // The shift key is a pixel up-arrow (7x7), like the symbol on a real keyboard.
    private static final String[] SHIFT = {"...#...", "..###..", ".#####.", "#######", "..###..", "..###..", "..###.."};
    private static boolean isShift(KeyMapping key) {
        return key.getKey().getType() == InputConstants.Type.KEYSYM && (key.getKey().getValue() == InputConstants.KEY_LSHIFT || key.getKey().getValue() == InputConstants.KEY_RSHIFT);
    }
    private KeyIcon() {}

    private static int mouseButton(KeyMapping key) {
        var k = key.getKey();
        return k.getType() == InputConstants.Type.MOUSE && k.getValue() <= 2 ? k.getValue() : -1;
    }
    private static String label(Font font, KeyMapping key) {
        int v = key.getKey().getValue();
        if (key.getKey().getType() == InputConstants.Type.KEYSYM) {
            if (v == InputConstants.KEY_LEFT) return "<";
            if (v == InputConstants.KEY_RIGHT) return ">";
            if (v == InputConstants.KEY_UP) return "^";
            if (v == InputConstants.KEY_DOWN) return "v";
        }
        if (key.getKey().getType() == InputConstants.Type.MOUSE) return "M" + (v + 1);
        String s = key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        String shortened = SHORT.get(s);
        if (shortened != null) return shortened;
        return font.plainSubstrByWidth(s, 22);
    }
    static int width(Font font, KeyMapping key) {
        return mouseButton(key) >= 0 ? MOUSE_WIDTH : isShift(key) ? 13 : Math.max(9, font.width(label(font, key)) + 4);
    }
    static int argb(int rgb, float alpha) { return (Math.max(1, Math.min(255, (int)(alpha * 255))) << 24) | (rgb & 0xFFFFFF); }

    /** Draws the prompt with its top edge at {@code top}, centred on {@code cx}. */
    static void drawCentered(GuiGraphics g, Font font, KeyMapping key, int cx, int top, int accent, float alpha) {
        draw(g, font, key, cx - width(font, key) / 2, top, accent, alpha);
    }
    static void draw(GuiGraphics g, Font font, KeyMapping key, int x, int y, int accent, float alpha) {
        int mouse = mouseButton(key);
        if (mouse >= 0) { mouse(g, x, y, mouse, accent, alpha); return; }
        String text = label(font, key);
        int w = width(font, key);
        g.fill(x + 1, y, x + w - 1, y + 11, argb(OUTLINE, alpha));
        g.fill(x, y + 1, x + w, y + 10, argb(OUTLINE, alpha));
        g.fill(x + 1, y + 1, x + w - 1, y + 9, argb(FACE, alpha));
        g.fill(x + 1, y + 1, x + w - 1, y + 2, argb(TOP, alpha));
        g.fill(x + 1, y + 9, x + w - 1, y + 10, argb(SHADOW, alpha));
        if (isShift(key)) {
            for (int row = 0; row < SHIFT.length; row++) for (int col = 0; col < 7; col++)
                if (SHIFT[row].charAt(col) == '#') g.fill(x + 3 + col, y + 2 + row, x + 4 + col, y + 3 + row, argb(accent, alpha));
            return;
        }
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + 2, argb(accent, alpha), false);
    }
    private static void mouse(GuiGraphics g, int x, int y, int button, int accent, float alpha) {
        for (int row = 0; row < MOUSE.length; row++) {
            String line = MOUSE[row];
            for (int col = 0; col < 9; col++) {
                char c = line.charAt(col);
                if (c == '.') continue;
                int rgb;
                if (c == '%') {
                    boolean lit = button == 0 ? col >= 1 && col <= 3 : button == 1 ? col >= 5 && col <= 7 : col == 4;
                    rgb = col == 4 && button != 2 ? SHADOW : lit ? accent : BODY;
                    if (button == 2 && (col == 3 || col == 5)) rgb = SHADOW;
                } else rgb = c == 'O' ? OUTLINE : c == 'D' ? SHADOW : BODY;
                g.fill(x + col, y + row, x + col + 1, y + row + 1, argb(rgb, alpha));
            }
        }
    }
}
