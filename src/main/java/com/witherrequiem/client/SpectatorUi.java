package com.witherrequiem.client;

import com.witherrequiem.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

import java.util.List;

/** Roblox-style spectator bar: ← / → to glide between living players and the Wither Storm. */
public final class SpectatorUi {
    public static final KeyMapping PREV = new KeyMapping("key.witherrequiem.prev", InputConstants.KEY_LEFT, "key.categories.witherrequiem");
    public static final KeyMapping NEXT = new KeyMapping("key.witherrequiem.next", InputConstants.KEY_RIGHT, "key.categories.witherrequiem");
    private static final float DISSOLVE = .6f;

    private static List<Net.Target> targets = List.of();
    private static long dissolveStart = -1, openedAt = -1;

    private SpectatorUi() {}

    public static void setTargets(Net.TargetsMsg msg) {
        targets = msg.targets();
        SurvivorTarget.update(targets);
    }

    public static void reset() {
        targets = List.of(); dissolveStart = -1; openedAt = -1;
        SurvivorTarget.reset();
        TargetOutline.restore();
    }

    public static boolean spectating() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.gameMode != null && mc.gameMode.getPlayerMode() == GameType.SPECTATOR;
    }

    /** 0..1 progress of the current transition, or -1 if none. */
    public static float dissolve() {
        if (dissolveStart < 0) return -1;
        float p = (System.nanoTime() - dissolveStart) / 1e9f / DISSOLVE;
        if (p >= 1) { dissolveStart = -1; return -1; }
        return p;
    }

    private static int currentIndex() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() == null) return -1;
        int id = mc.getCameraEntity().getId();
        for (int i = 0; i < targets.size(); i++) if (targets.get(i).entityId() == id) return i;
        return -1;
    }

    public static void cycle(int dir) {
        if (targets.isEmpty()) return;
        int i = currentIndex();
        int next = i < 0 ? (dir > 0 ? 0 : targets.size() - 1) : Math.floorMod(i + dir, targets.size());
        select(next);
    }

    private static void select(int idx) {
        Net.CHANNEL.sendToServer(new Net.SpectateMsg(targets.get(idx).entityId()));
        dissolveStart = System.nanoTime();
        SurvivorTarget.choose(targets.get(idx).entityId());
    }

    /** Called every client tick while spectating. */
    public static void tick() {
        if (openedAt < 0) openedAt = System.nanoTime();
        GhostHud.tick();
        if (GhostHud.piloting()) {
            while (PREV.consumeClick()) {}
            while (NEXT.consumeClick()) {}
            return;
        }
        while (PREV.consumeClick()) cycle(-1);
        while (NEXT.consumeClick()) cycle(1);

    }

    private static String keyLabel(KeyMapping k) {
        int v = k.getKey().getValue();
        if (v == InputConstants.KEY_LEFT) return "<";
        if (v == InputConstants.KEY_RIGHT) return ">";
        String s = k.getTranslatedKeyMessage().getString();
        return s.length() > 3 ? s.substring(0, 3) : s;
    }

    public static void render(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        var f = mc.font;
        float unit = h / 240f, t = openedAt < 0 ? 0 : (System.nanoTime() - openedAt) / 1e9f;
        float in = Fx.outCubic(Fx.prog(t, 0, .6f));

        float d = dissolve();
        if (d >= 0) g.fill(0, 0, w, h, Fx.argb(0x0A0212, (float) Math.sin(Math.PI * d) * .9f));

        int idx = currentIndex();
        float cx = w / 2f, by = h - 48 * unit + (1 - in) * 50 * unit;
        g.fillGradient(0, (int) (by - 12 * unit), w, h, Fx.argb(0x000000, 0), Fx.argb(0x10021A, .55f * in));

        GhostHud.render(g,w,h);
        Fx.outlined(g, f, I18n.get("witherrequiem.spectator.title"), cx, by, .7f * unit, 0xB48CE0, in, w * .5f);
        String name;
        if (idx < 0) name = targets.isEmpty() ? I18n.get("witherrequiem.spectator.empty") : I18n.get("witherrequiem.spectator.free");
        else name = targets.get(idx).kind() == 1 ? I18n.get("witherrequiem.storm") : targets.get(idx).name();
        if (GhostHud.piloting() && mc.getCameraEntity() != null) name = mc.getCameraEntity().getDisplayName().getString();
        float room = w * .4f;
        Fx.outlined(g, f, name.toUpperCase(), cx, by + 10 * unit, 1.3f * unit, 0xFFFFFF, in, room);
        if (idx >= 0) { // position and what matters about the storm share the small line on top
            var tg = targets.get(idx);
            String top = (idx + 1) + " / " + targets.size();
            boolean near = tg.kind() != 1 && tg.stormDist() >= 0 && tg.stormDist() < 48;
            if (tg.kind() == 1) top += "  ·  " + I18n.get("witherrequiem.spectator.storm_health", tg.hp());
            else if (tg.stormDist() >= 0) top += "  ·  " + I18n.get("witherrequiem.target.storm_distance", tg.stormDist());
            Fx.outlined(g, f, top, cx, by - 8 * unit, .6f * unit, near ? 0xFF7AB8 : 0x9A86B5, in, w * .6f);
        }
        if (!GhostHud.piloting()) SurvivorTarget.line(g, cx, by + 21 * unit, unit, in, idx >= 0 ? targets.get(idx).entityId() : -1);
        float side = Math.min(w * .22f, 70 * unit + room * .25f);
        Fx.outlined(g, f, "[" + keyLabel(PREV) + "]  <", cx - side - 20 * unit, by + 10 * unit, .9f * unit, 0xD9A8FF, in, w * .2f);
        Fx.outlined(g, f, ">  [" + keyLabel(NEXT) + "]", cx + side + 20 * unit, by + 10 * unit, .9f * unit, 0xD9A8FF, in, w * .2f);

        int n = Math.min(targets.size(), 10), hs = (int) (11 * unit), gap = (int) (5 * unit);
        int total = n * hs + Math.max(0, n - 1) * gap, x = (int) (cx - total / 2f), y = (int) (by + 28 * unit);
        for (int i = 0; i < n; i++) {
            float a = (i == idx ? 1f : .5f) * in;
            int xx = x + i * (hs + gap);
            if (targets.get(i).kind() == 1) Fx.skull(g, xx, y, hs, a);
            else Fx.head(g, targets.get(i).id(), targets.get(i).name(), xx, y, hs, a);
            if (i == idx) g.fill(xx, y + hs + 3, xx + hs, y + hs + 4, Fx.argb(0xE04BFF, in));
            var chosen = SurvivorTarget.current();
            if (chosen != null && chosen.entityId() == targets.get(i).entityId() && !GhostHud.piloting()) {
                boolean armed = GhostHud.armedCycles();
                float pulse = armed ? .65f + .35f * (float) Math.sin(System.nanoTime() / 1.6e8) : .8f;
                g.renderOutline(xx - 2, y - 2, hs + 4, hs + 4, Fx.argb(armed ? GhostHud.color(GhostHud.armedPerk()) : 0xD9A8FF, pulse * in));
            }
        }
    }

    private static void chip(GuiGraphics g, net.minecraft.client.gui.Font f, String label, float x, float y, float w, float h, float a) {
        g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), Fx.argb(0x2A0A40, .95f * a));
        g.fill((int) x, (int) y, (int) (x + w), (int) y + 1, Fx.argb(0xC77DFF, a));
        Fx.textFit(g, f, label, x + w / 2f, y + h / 2f, .9f, 0xE8D8FF, a, false, w - 2);
    }
}
