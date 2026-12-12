package com.witherrequiem.client;

import com.witherrequiem.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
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
        return player != null && player.isAlive() && !player.isSpectator() ? player : null;
    }

    static void render(GuiGraphics g, int screenWidth) {
        var mc = Minecraft.getInstance();
        var t = current();
        var player = tracked();
        boolean sick = t != null && SpiritVisuals.toxic(t.entityId()), golden = t != null && SpiritVisuals.shielded(t.entityId());
        int hp = t == null ? 0 : t.hp(), max = t == null ? 0 : t.maxHp(), absorption = t == null ? 0 : t.absorption();
        if (player != null) {
            hp = (int)Math.ceil(player.getHealth());
            max = (int)Math.ceil(player.getMaxHealth());
            absorption = (int)Math.ceil(player.getAbsorptionAmount());
        }
        // Up to four rows. Scale the value of each heart for modded health pools.
        int unit = Math.max(1, (int)Math.ceil((max + (double)absorption) / 76));
        int red = (int)Math.ceil(max / (2.0 * unit)), gold = (int)Math.ceil(absorption / (2.0 * unit));
        int rows = (red + gold + 9) / 10;
        String name = t == null ? I18n.get("witherrequiem.target.none") : t.name();
        String title = I18n.get("witherrequiem.target.name", name);
        var use = mc.options.keyUse;
        String hint = I18n.get("witherrequiem.target.switch");
        int iconW = KeyIcon.width(mc.font, use) + 4;
        int width = Math.min(screenWidth-16, Math.max(112,Math.max(mc.font.width(title)+32,mc.font.width(hint)+iconW+14)));
        int x = 8, y = 8, bottom = y + 32 + rows * 9;
        g.fill(x,y,x+width,bottom,0xDF18111F);
        g.fill(x,y,x+2,bottom,0xFFBE97E8);
        if (t != null) Fx.head(g,t.id(),t.name(),x+7,y+4,12,.95F);
        g.drawString(mc.font,mc.font.plainSubstrByWidth(title,width-28),x+23,y+6,0xFFE7D3FA,false);
        for (int i=0; i<red+gold; i++) {
            int hx=x+8+(i%10)*8, hy=y+19+(i/10)*9;
            g.blit(ICONS,hx,hy,16,0,9,9);
            int points = i<red ? hp - 2*unit*i : absorption - 2*unit*(i-red);
            if (points > 0) g.blit(i<red && golden ? GOLDEN : sick && i<red ? TOXIC : ICONS,hx,hy,(i<red?52:160)+(points<=unit?9:0),i<red&&(golden||sick)?90*SpiritVisuals.heartFrame():0,9,9);
        }
        if (unit>1) g.drawString(mc.font,"×"+unit,x+91,y+19,0xFFE5CFF5,false);
        KeyIcon.draw(g, mc.font, use, x + 7, bottom - 14, 0xD7C4E1, 1);
        g.drawString(mc.font,mc.font.plainSubstrByWidth(hint,width-12-iconW),x+7+iconW,bottom-12,0xFFD7C4E1,false);
    }
    private SurvivorTarget() {}
}
