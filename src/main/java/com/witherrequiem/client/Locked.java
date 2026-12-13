package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** No way in before the hour: black, broken, and only the clock. */
public final class Locked extends Screen {
    private Locked() { super(Component.empty()); }

    /** True while the group's server must not be reached by hand: an event lies ahead and has not opened. */
    private static boolean closed() { return !Schedule.live() && Schedule.left() != null && Home.address() != null; }

    private static boolean same(String address) {
        return ServerAddress.parseString(address).getHost().equalsIgnoreCase(ServerAddress.parseString(Home.address()).getHost());
    }

    /** Asked as a connection starts; true if it must not happen. */
    public static boolean refuse(String host) {
        if (!closed() || !same(host)) return false;
        var mc = Minecraft.getInstance();
        purge(mc);
        mc.tell(() -> mc.setScreen(new Locked()));
        return true;
    }

    /** Takes the group's server out of the saved list; true if it was there. */
    private static boolean purge(Minecraft mc) {
        var list = new ServerList(mc);
        list.load();
        boolean found = false;
        for (int i = list.size() - 1; i >= 0; i--)
            if (same(list.get(i).ip)) {
                list.remove(list.get(i));
                found = true;
            }
        if (found) list.save();
        return found;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xFF000000);
        long now = Util.getMillis();
        var noise = new java.util.Random(now / 80);
        for (int i = 0; i < 5; i++) {
            if (noise.nextInt(3) != 0) continue;
            int y = noise.nextInt(height), x = noise.nextInt(width);
            g.fill(x - noise.nextInt(width), y, x + noise.nextInt(width), y + 1 + noise.nextInt(3), noise.nextBoolean() ? 0x50FF2A3C : 0x40B030FF);
        }
        var left = Schedule.left();
        if (left == null) return;
        String clock = Schedule.clock(left);
        int jump = noise.nextInt(9) == 0 ? noise.nextInt(9) - 4 : 0;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F + jump, height / 2F - 12, 0);
        pose.scale(3, 3, 1);
        int x = -font.width(clock) / 2;
        if (jump != 0) {
            g.drawString(font, clock, x - 1, 0, 0x8000E5FF, false);
            g.drawString(font, clock, x + 1, 0, 0x80B030FF, false);
        }
        g.drawString(font, clock, x, 0, 0xFFFF2A3C, false);
        pose.popPose();
    }

    @Override public void onClose() { minecraft.setScreen(new TitleScreen()); }

    @Override public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    /** Saved in the server list: it is taken out before the list is even shown. */
    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
    public static final class Watch {
        @SubscribeEvent public static void opening(ScreenEvent.Opening e) {
            if (e.getNewScreen() instanceof JoinMultiplayerScreen && closed() && purge(Minecraft.getInstance()))
                e.setNewScreen(new Locked());
        }
    }
}
