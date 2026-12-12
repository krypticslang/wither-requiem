package com.witherrequiem.client;

import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.*;

final class SurvivorTarget {
    private static final ResourceLocation ICONS = new ResourceLocation("minecraft","textures/gui/icons.png");
    private static final ResourceLocation TOXIC = new ResourceLocation("witherrequiem","textures/gui/toxin_icons.png");
    private static final ResourceLocation GOLDEN = new ResourceLocation("witherrequiem","textures/gui/fortified_icons.png");
    private static List<Net.Target> roster = List.of();
    private static UUID selected;

    static void reset() { roster = List.of(); selected = null; }
    static void update(List<Net.Target> targets) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) { reset(); return; }
        var dimension = mc.level.dimension().location();
        roster = targets.stream().filter(t -> t.kind() == 0 && t.dimension().equals(dimension))
                .sorted(Comparator.comparing(Net.Target::name, String.CASE_INSENSITIVE_ORDER)).toList();
        if (current() != null) return;
        selected = null;
        if (mc.getCameraEntity() instanceof Player watched && roster.stream().anyMatch(t -> t.id().equals(watched.getUUID())))
            selected = watched.getUUID();
        else if (!roster.isEmpty()) selected = roster.get(0).id();
    }
    static Net.Target current() {
        var level = Minecraft.getInstance().level;
        if (level == null || selected == null) return null;
        for (var t : roster)
            if (selected.equals(t.id()) && t.dimension().equals(level.dimension().location())) return t;
        return null;
    }
    static void choose(int entityId) {
        for (var t : roster) if (t.entityId() == entityId) selected = t.id();
    }
    static void cycle() {
        if (roster.isEmpty()) return;
        int index = roster.indexOf(current());
        selected = roster.get((index + 1) % roster.size()).id();
    }
    static Player tracked() {
        var mc = Minecraft.getInstance();
        var t = current();
        if (t == null || mc.level == null) return null;
        var player = mc.level.getPlayerByUUID(t.id());
        return player != null && player.isAlive() && !player.isSpectator() && tocraft.walkers.api.PlayerShape.getCurrentShape(player) == null ? player : null;
    }

    /**
     * One centred line inside the spectator bar: hearts of the survivor the abilities act on. Their head and name only show
     * when that is somebody other than the one being watched, and the ability's icon while one is armed.
     */
    static void line(GuiGraphics g, float cx, float cy, float unit, float alpha, int watchedId) {
        var mc = Minecraft.getInstance();
        var t = current();
        if (t == null || alpha < .05F || GhostHud.piloting()) return;
        var player = tracked();
        boolean sick = SpiritVisuals.toxic(t.entityId()), golden = SpiritVisuals.shielded(t.entityId());
        int hp = player != null ? (int)Math.ceil(player.getHealth()) : t.hp();
        int max = Math.max(1, player != null ? (int)Math.ceil(player.getMaxHealth()) : t.maxHp());
        int absorption = player != null ? (int)Math.ceil(player.getAbsorptionAmount()) : t.absorption();
        int per = Math.max(1, (int)Math.ceil((max + (double)absorption) / 24)); // never more than a dozen hearts in the line
        int red = (int)Math.ceil(max / (2.0 * per)), gold = (int)Math.ceil(absorption / (2.0 * per));
        var armed = GhostHud.armedCycles() ? GhostHud.armedPerk() : null;
        int accent = armed == null ? 0xD9A8FF : GhostHud.color(armed);
        boolean other = t.entityId() != watchedId;
        String name = other ? mc.font.plainSubstrByWidth(t.name(), 70) : "";
        var use = mc.options.keyUse;
        boolean choose = roster.size() > 1;

        int width = (other ? 13 + mc.font.width(name) + 5 : 0) + (red + gold) * 8 + 1
                + (armed != null ? 13 : 0) + (choose ? KeyIcon.MOUSE_WIDTH + 4 : 0);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        float scale = .8F * unit;
        pose.scale(scale, scale, 1);
        int x = -width / 2, y = -5;
        if (armed != null) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(new ResourceLocation("witherrequiem","textures/gui/ability/" + armed.id + ".png"), x, y - 1, 11, 11, 0, 0, 18, 18, 18, 18);
            x += 13;
        }
        if (other) {
            Fx.head(g, t.id(), t.name(), x, y, 9, alpha);
            g.drawString(mc.font, name, x + 12, y + 1, Fx.argb(accent, alpha), true);
            x += 13 + mc.font.width(name) + 5;
        }
        for (int i = 0; i < red + gold; i++, x += 8) {
            g.blit(ICONS, x, y, 16, 0, 9, 9);
            int points = i < red ? hp - 2 * per * i : absorption - 2 * per * (i - red);
            if (points > 0) g.blit(i < red && golden ? GOLDEN : sick && i < red ? TOXIC : ICONS, x, y, (i < red ? 52 : 160) + (points <= per ? 9 : 0),
                    i < red && (golden || sick) ? 90 * SpiritVisuals.heartFrame() : 0, 9, 9);
        }
        if (choose) KeyIcon.draw(g, mc.font, use, x + 5, y - 1, accent, alpha * .9F);
        pose.popPose();
    }
    private SurvivorTarget() {}
}
