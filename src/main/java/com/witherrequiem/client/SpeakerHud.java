package com.witherrequiem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Bottom-left indicator: the head of each player whose voice is coming through your radio right now. */
public final class SpeakerHud {
    private static final class Entry { UUID id; String name; float pulse; long since = System.nanoTime(); long gone; }
    private static final List<Entry> ENTRIES = new ArrayList<>();

    private SpeakerHud() {}

    public static void set(List<UUID> ids, List<String> names) {
        Minecraft.getInstance().execute(() -> {
            long now = System.nanoTime();
            for (Entry e : ENTRIES) if (!ids.contains(e.id) && e.gone == 0) e.gone = now;
            for (int i = 0; i < ids.size(); i++) {
                final UUID id = ids.get(i);
                Entry ex = ENTRIES.stream().filter(e -> e.id.equals(id)).findFirst().orElse(null);
                if (ex == null) { ex = new Entry(); ex.id = id; ENTRIES.add(ex); }
                ex.name = names.get(i); ex.gone = 0;
            }
        });
    }

    public static void render(GuiGraphics g, int w, int h) {
        if (ENTRIES.isEmpty()) return;
        long now = System.nanoTime();
        ENTRIES.removeIf(e -> e.gone != 0 && now - e.gone > 350_000_000L);
        var f = Minecraft.getInstance().font;
        float unit = h / 240f;
        int size = Math.max(12, (int) (16 * unit)), gap = (int) (4 * unit), x = (int) (8 * unit);
        int y = h - (int) (40 * unit) - ENTRIES.size() * (size + gap);
        for (Entry e : ENTRIES) {
            float in = Fx.outCubic(Fx.prog((now - e.since) / 1e9f, 0, .25f));
            float a = e.gone == 0 ? in : 1 - (now - e.gone) / 350_000_000f;
            float t = (now - e.since) / 1e9f;
            float beat = .5f + .5f * (float) Math.sin(t * 14);
            int pw = size + 6 + f.width(e.name) + 8;
            g.fill(x, y, x + pw, y + size + 4, Fx.argb(0x0A0212, .78f * a));
            g.fill(x, y, x + 2, y + size + 4, Fx.argb(0xE04BFF, a * (.6f + .4f * beat)));
            Fx.head(g, e.id, e.name, x + 4, y + 2, size, a);
            g.drawString(f, e.name, x + size + 8, y + 2 + (size - 8) / 2, Fx.argb(0xE9D8FF, a), true);
            y += size + gap;
        }
    }
}
