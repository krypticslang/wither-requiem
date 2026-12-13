package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The run's own front door: one button that walks into the group's server. Without a packed address it uses the first one in
 * the player's own list.
 */
public final class Home extends Screen {
    private static final ResourceLocation LOGO = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_minecraft.png");
    private static final ResourceLocation MODE = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_hardcore.png");
    private static final ResourceLocation NAME = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_name.png");
    private final PanoramaRenderer panorama = new PanoramaRenderer(TitleScreen.CUBE_MAP);
    // The storm's own view is third-party art kept out of the repository; without it the plain one just darkens.
    private static final ResourceLocation STORM = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama");
    private static final ResourceLocation STORM_FACE = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama_0.png");
    private final PanoramaRenderer stormPanorama = new PanoramaRenderer(new CubeMap(STORM));

    private Home() { super(Component.literal("Wither Requiem")); }

    /** The group's server, from a file that is packed in the jar but kept out of the repository; null without it. */
    private static String address() {
        var file = Home.class.getResourceAsStream("/assets/witherrequiem/server.txt");
        if (file == null) return null;
        try (file) {
            String line = new String(file.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
            return line.isEmpty() ? null : line;
        } catch (java.io.IOException e) { return null; }
    }
    private static ServerData server(Minecraft mc) {
        var list = new ServerList(mc);
        list.load();
        return list.size() > 0 ? list.get(0) : null;
    }

    /** Buttons clicked while the menu still looked normal, and when: they are falling off. */
    private final java.util.Map<Button, Long> broken = new java.util.LinkedHashMap<>();

    @Override protected void init() {
        broken.clear();
        int x = width / 2 - 100, y = logoTop() + 100;
        add("witherrequiem.menu.play", this::play, x, y, 200);
        add("menu.options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)), x, y + 36, 98);
        add("menu.quit", () -> minecraft.stop(), x + 102, y + 36, 98);
        // Only for whoever drops this file in their game folder: the rest of the group never sees single player.
        if (new java.io.File(minecraft.gameDirectory, "witherfall-test.txt").exists())
            add("menu.singleplayer", () -> minecraft.setScreen(new SelectWorldScreen(this)), x, y + 60, 200);
    }
    private void add(String key, Runnable action, int x, int y, int w) {
        addRenderableWidget(Button.builder(Component.translatable(key), b -> {
            if (corruption() >= 1) action.run();
            else poke(b);
        }).bounds(x, y, w, 20).build());
    }
    /** A normal button does nothing but fall off, and that wakes the Wither early and fast. */
    private void poke(Button button) {
        long now = Util.getMillis();
        if (broken.putIfAbsent(button, now) != null) return;
        if (now + 300 < start) { start = now + 300; fall = 1_800; }
    }
    private void drawBroken(GuiGraphics g, long now, float p) {
        for (var entry : broken.entrySet()) {
            Button b = entry.getKey();
            float t = (now - entry.getValue()) / 1000F;
            if (p >= 1 && t > 1.6F) { b.visible = true; continue; } // back, corrupted and working
            b.visible = false;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(b.getX(), b.getY() + 700 * t * t, 50);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(Math.min(18, t * 30)));
            g.blitNineSliced(WIDGETS, 0, 0, b.getWidth(), 20, 20, 4, 200, 20, 0, 66);
            g.drawCenteredString(font, b.getMessage(), b.getWidth() / 2, 6, 0xFFFFFF);
            pose.popPose();
        }
    }
    private int logoTop() { return Math.max(6, height / 2 - 88); }
    private void play() {
        // Shift keeps a way into single player, for testing.
        if (hasShiftDown()) { minecraft.setScreen(new SelectWorldScreen(this)); return; }
        String address = address();
        ServerData data = address == null ? server(minecraft) : new ServerData("Witherfall", address, false);
        // A server already saved under that address keeps its own settings, such as the resource pack answer.
        var saved = server(minecraft);
        if (saved != null && saved.ip.equalsIgnoreCase(data.ip)) data = saved;
        if (data == null) { minecraft.setScreen(new JoinMultiplayerScreen(this)); return; } // nothing saved yet: let them add it
        ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(data.ip), data, false);
    }
    /** The menu passes for plain Minecraft this long unless a button is pressed; the Wither takes it once per session. */
    private static final long CALM = 6_000;
    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    private static long start = Long.MAX_VALUE, fall = 3_000;
    private static boolean roared;
    /** 0 while the menu is untouched, 1 once it is taken. Buttons and backgrounds everywhere follow it. */
    public static float corruption() {
        return net.minecraft.util.Mth.clamp((Util.getMillis() - Math.min(start, Util.getMillis())) / (float) fall, 0, 1);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (start == Long.MAX_VALUE && minecraft.getOverlay() == null) start = Util.getMillis() + CALM; // the wait starts once the menu can be seen
        long now = Util.getMillis();
        float p = corruption();
        if (p > 0 && !roared) {
            roared = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WITHER_SPAWN, .8F, .25F));
        }
        boolean storm = minecraft.getResourceManager().getResource(STORM_FACE).isPresent();
        if (p < 1 || !storm) panorama.render(partial, 1);
        if (p > 0 && storm) stormPanorama.render(partial, p);
        g.fillGradient(0, 0, width, height, (int) (0x50 * p) << 24 | 0x240A40, (int) (0xA0 * p) << 24 | 0x120420);

        // How broken the picture is right now: all through the fall, and a short twitch now and then afterwards.
        float glitch = p > 0 && p < 1 ? 1 - p * .6F : p >= 1 && now % 7000 < 160 ? .35F : 0;
        var noise = new java.util.Random(now / 60);
        int shake = (int) ((noise.nextFloat() - .5F) * 8 * glitch);
        int y = logoTop();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        // The three layers share one canvas; drawn in its own pixels, scaled so its Minecraft is as wide as vanilla's.
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F - 141 + shake, y, 0);
        pose.scale(288 / 1024F, 288 / 1024F, 1);
        if (p > 0) {
            // The name seeps out from behind the logo, strip by strip, torn sideways while it arrives.
            int shown = (int) Math.ceil(295 * Math.min(1, p * 1.15F));
            for (int row = 0; row < shown; row += 15) {
                int torn = noise.nextFloat() < glitch ? (int) ((noise.nextFloat() - .5F) * 220 * glitch) : 0;
                int tall = Math.min(15, 295 - row);
                g.blit(NAME, torn, row, 1024, tall, 0, row, 1024, tall, 1024, 295);
            }
        }
        boolean stain = noise.nextFloat() < glitch * .5F;
        if (stain) g.setColor(.75F, .35F, 1, 1);
        g.blit(LOGO, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        g.setColor(1, 1, 1, 1);
        if (p > .7F) { // the last word slams into place
            float big = 1 + Math.max(0, 1 - (p - .7F) / .3F);
            pose.translate(512, 168, 1);
            pose.scale(big, big, 1);
            pose.translate(-512, -168, 0);
            g.blit(MODE, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        }
        pose.popPose();

        // Bars of static across the screen, then embers that keep rising.
        for (int i = 0; i < (int) (14 * glitch); i++) {
            int bar = noise.nextInt(Math.max(1, height));
            g.fill(0, bar, width, bar + 1 + noise.nextInt(3), 0x30000000 | (noise.nextBoolean() ? 0xD040FF : 0x14001F) | noise.nextInt(0x50) << 24);
        }
        var seeds = new java.util.Random(7);
        for (int i = 0; i < (int) (45 * p); i++) {
            int px = seeds.nextInt(Math.max(1, width)) + (int) (Math.sin(now / 900.0 + i) * 6);
            int rise = (int) ((now / (18 + seeds.nextInt(30)) + seeds.nextInt(4000)) % (height + 20));
            int size = 1 + seeds.nextInt(2);
            g.fill(px, height - rise, px + size, height - rise + size, 0xB0B030FF);
        }
        super.render(g, mouseX, mouseY, partial);
        drawBroken(g, now, p);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }

    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
    public static final class Door {
        @SubscribeEvent public static void opening(ScreenEvent.Opening e) {
            var next = e.getNewScreen();
            if (next == null) return;
            // Leaving a server lands on the server list: with one saved, that is home too.
            if (next.getClass() == TitleScreen.class || next.getClass() == JoinMultiplayerScreen.class
                    && !(Minecraft.getInstance().screen instanceof Home) && server(Minecraft.getInstance()) != null)
                e.setNewScreen(new Home());
        }
    }
}
