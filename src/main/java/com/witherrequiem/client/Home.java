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
    private static final ResourceLocation JAVA = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_java.png");
    private static final ResourceLocation MODE = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_hardcore.png");
    private static final ResourceLocation NAME = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/title_name.png");
    private final PanoramaRenderer panorama = new PanoramaRenderer(TitleScreen.CUBE_MAP);
    // The storm's own view is third-party art kept out of the repository; without it the plain one just darkens.
    private static final ResourceLocation STORM = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama");
    private static final ResourceLocation STORM_FACE = new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/storm/panorama_0.png");
    private final PanoramaRenderer stormPanorama = new PanoramaRenderer(new CubeMap(STORM));

    private Home() { super(Component.literal("Wither Requiem")); }

    /** The group's server, from a file that is packed in the jar but kept out of the repository; null without it. */
    static String address() {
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
    /** The copy of the vanilla menu, none of which works, and the three buttons that do. */
    private final java.util.List<Button> fake = new java.util.ArrayList<>(), real = new java.util.ArrayList<>();
    private static final ResourceLocation ACCESSIBILITY = new ResourceLocation("textures/gui/accessibility.png");

    @Override protected void init() {
        broken.clear();
        fake.clear();
        real.clear();
        int x = width / 2 - 100, top = height / 4 + 48;
        fake("menu.singleplayer", x, top, 200);
        fake("menu.multiplayer", x, top + 24, 200);
        fake("fml.menu.mods", x, top + 48, 98);
        fake("menu.online", x + 102, top + 48, 98);
        fake("menu.options", x, top + 84, 98);
        fake("menu.quit", x + 102, top + 84, 98);
        keep(new net.minecraft.client.gui.components.ImageButton(width / 2 - 124, top + 84, 20, 20, 0, 106, 20, WIDGETS, 256, 256,
                b -> fakePressed((Button) b), Component.translatable("narrator.button.language")), fake);
        keep(new net.minecraft.client.gui.components.ImageButton(width / 2 + 104, top + 84, 20, 20, 0, 0, 20, ACCESSIBILITY, 32, 64,
                b -> fakePressed((Button) b), Component.translatable("narrator.button.accessibility")), fake);

        int y = Math.min(logoTop() + 118, height - 52); // low enough to fill the screen, never off it
        real("witherrequiem.menu.play", this::play, x, y, 200);
        real("menu.options", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)), x, y + 24, 98);
        real("menu.quit", () -> minecraft.stop(), x + 102, y + 24, 98);
        swap();
    }
    private void keep(Button button, java.util.List<Button> group) {
        group.add(button);
        addRenderableWidget(button);
    }
    private void fake(String key, int x, int y, int w) {
        keep(Button.builder(Component.translatable(key), this::fakePressed).bounds(x, y, w, 20).build(), fake);
    }
    private void real(String key, Runnable action, int x, int y, int w) {
        keep(Button.builder(Component.translatable(key), b -> action.run()).bounds(x, y, w, 20).build(), real);
    }
    /** The old menu lasts until the black; behind it the new one takes its place. */
    private void swap() {
        boolean old = taken() < DARK;
        for (Button b : fake) b.visible = old && !broken.containsKey(b);
        for (Button b : real) b.visible = !old;
    }
    /** A normal button does nothing but fall off, and that wakes the Wither early and fast. */
    private void fakePressed(Button button) {
        if (corruption() >= 1) return; // nothing answers in the dark
        long now = Util.getMillis();
        if (broken.putIfAbsent(button, now) != null) return;
        if (now + 300 < start) start = now + 300;
    }
    private void drawBroken(GuiGraphics g, long now) {
        if (taken() >= DARK) return;
        for (var entry : broken.entrySet()) {
            Button b = entry.getKey();
            float t = Math.max(0, now - entry.getValue()) / 1000F; // a later one waits its turn
            var pose = g.pose();
            pose.pushPose();
            pose.translate(b.getX(), b.getY() + 700 * t * t, 50);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(Math.min(18, t * 30)));
            if (b instanceof net.minecraft.client.gui.components.ImageButton) {
                boolean globe = b.getMessage().getString().equals(Component.translatable("narrator.button.language").getString());
                if (globe) g.blit(WIDGETS, 0, 0, 0, 106, 20, 20, 256, 256);
                else g.blit(ACCESSIBILITY, 0, 0, 0, 0, 20, 20, 32, 64);
            } else {
                g.blitNineSliced(WIDGETS, 0, 0, b.getWidth(), 20, 20, 4, 200, 20, 0, 66);
                g.drawCenteredString(font, b.getMessage(), b.getWidth() / 2, 6, 0xFFFFFF);
            }
            pose.popPose();
        }
    }
    /** The small print of the vanilla title screen, and its yellow splash. */
    private void smallPrint(GuiGraphics g) {
        net.minecraftforge.internal.BrandingControl.forEachLine(true, true, (line, text) ->
                g.drawString(font, text, 2, height - (10 + line * (font.lineHeight + 1)), 0xFFFFFF));
        String copyright = "Copyright Mojang AB. Do not distribute!";
        g.drawString(font, copyright, width - font.width(copyright) - 2, height - 10, 0xFFFFFF);
        if (splash == null) splash = minecraft.getSplashManager().getSplash();
        if (splash != null) splash.render(g, width, font, 0xFF000000);
    }
    private net.minecraft.client.gui.components.SplashRenderer splash;
    private int logoTop() { return Math.max(6, Math.min(30, height / 2 - 88)); }
    private void play() {
        // Shift keeps a way into single player, for testing.
        if (hasShiftDown()) { minecraft.setScreen(new SelectWorldScreen(this)); return; }
        join(this, minecraft);
    }
    static void join(Screen from, Minecraft mc) {
        ServerData data = target(mc);
        if (data == null) { mc.setScreen(new JoinMultiplayerScreen(from)); return; } // nothing saved yet: let them add it
        Front.joining = true;
        ConnectScreen.startConnecting(from, mc, ServerAddress.parseString(data.ip), data, false);
    }
    static ServerData target(Minecraft mc) {
        String address = address();
        ServerData data = address == null ? server(mc) : new ServerData("Witherfall", address, false);
        // A server already saved under that address keeps its own settings, such as the resource pack answer.
        var saved = server(mc);
        return saved != null && data != null && saved.ip.equalsIgnoreCase(data.ip) ? saved : data;
    }
    static Screen create() { return new Home(); }
    /** The finished logo, centred, its Minecraft about `size` wide. */
    static void logo(GuiGraphics g, int middle, int top, int size) {
        var pose = g.pose();
        pose.pushPose();
        float scale = size / 910F;
        pose.translate(middle - 500 * scale, top, 0);
        pose.scale(scale, scale, 1);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        smooth(true); // drawn far below its own size: without this the letters come out jagged
        g.blit(NAME, -OFF_CENTRE, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        g.blit(LOGO, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        g.blit(MODE, -OFF_CENTRE, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        smooth(false);
        pose.popPose();
    }
    private static void smooth(boolean on) {
        for (var texture : new ResourceLocation[]{NAME, LOGO, MODE}) Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(on, false);
    }

    /** The last word has landed and settled. */
    static boolean showOver() { return taken() >= HARD_AT + FALLING + 900; }

    /** The menu passes for plain Minecraft this long unless a button is pressed; the Wither takes it once per session. */
    private static final long CALM = 6_000;
    private static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    private static long start = Long.MAX_VALUE, fall = 4_500;
    private static boolean roared;
    /** 0 while the menu is untouched, 1 once it is taken. Buttons and backgrounds everywhere follow it. */
    public static float corruption() {
        return net.minecraft.util.Mth.clamp((Util.getMillis() - Math.min(start, Util.getMillis())) / (float) fall, 0, 1);
    }

    /** Black between the old menu and the new one, then how long it takes to lift. */
    private static final long DARK = 1_400, LIFT = 1_200;
    /** Counted from the black: the name starts coming down, and later the red word is let go. */
    private static final long NAME_AT = DARK + 300, NAME_TAKES = 1_600, HARD_AT = NAME_AT + NAME_TAKES + 200;
    /** The purple buttons belong to the new menu only: nothing wears them until the black has closed. */
    public static float dressed() { return start != Long.MAX_VALUE && taken() >= 0 ? 1 : 0; }

    /** When the burnt voice started; it lasts about this long, and the real narrator stays quiet meanwhile. */
    private static long burntAt;
    static void burnVoice() { burntAt = Util.getMillis(); }
    public static boolean voiceBurning() { return Util.getMillis() - burntAt < 14_000; }

    private static CalmSong calmSong;
    private static net.minecraft.client.resources.sounds.SoundInstance stormSong;
    private static long stormAt;
    private static byte[] beat;

    /** Milliseconds since the Wither finished taking the menu; negative until then. */
    private static long taken() { return start == Long.MAX_VALUE ? -1 : Util.getMillis() - start - fall; }

    private static net.minecraft.sounds.SoundEvent sound(String name) {
        return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new ResourceLocation(WitherRequiem.MOD_ID, name));
    }

    /** Set once the menu's song has come down to the player's own setting: it stays there until the game is closed. */
    private static boolean settled;
    /** How long it plays in full before it starts to give way, and how long the giving way takes. */
    private static final long HOLD = 75_000, DRIFT = 40_000;

    /**
     * Through the master volume, so that it is heard even by whoever keeps music off; after a good part of the song it
     * slides slowly to what they had chosen for music, silence included.
     */
    private static final class StormSong extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        private final long born = Util.getMillis();
        StormSong() {
            super(sound("menu_storm"), net.minecraft.sounds.SoundSource.MASTER, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            looping = true;
            volume = level();
        }
        private float level() {
            float k = settled ? 1 : Fx.clamp((Util.getMillis() - born - HOLD) / (float) DRIFT);
            if (k >= 1) settled = true;
            float chosen = Minecraft.getInstance().options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC);
            return Math.max(.0001F, .26F * Fx.lerp(1, chosen, k));
        }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() { volume = level(); }
    }

    /** Sweden that drags, chokes and dies while the menu is being taken. */
    private static final class CalmSong extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        CalmSong() {
            // Through the master volume on purpose: it plays even for whoever keeps music off, and that is what feels wrong.
            super(sound("menu_calm"), net.minecraft.sounds.SoundSource.MASTER, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            volume = .55F;
        }
        @Override public void tick() {
        if (corruption() > 0) Status.tick();
            float p = corruption();
            if (p <= 0) return;
            if (p >= 1) { stop(); return; }
            pitch = 1 - .5F * p;
            volume = .55F * (1 - .5F * p) * (Util.getMillis() / 110 % 4 == 0 ? .1F : 1);
        }
    }

    private void music(float p) {
        var sounds = minecraft.getSoundManager();
        if (p == 0 && calmSong == null && start != Long.MAX_VALUE) {
            calmSong = new CalmSong();
            sounds.play(calmSong);
        }
        if (p < 1) return;
        long now = Util.getMillis();
        if (stormSong == null || now - stormAt > 3_000 && !sounds.isActive(stormSong)) {
            stormSong = new StormSong();
            stormAt = now;
            sounds.play(stormSong);
        }
    }

    /** How hard the song is hitting right now, 0 to 1, read from a track measured beforehand (30 values a second). */
    private float beat() {
        if (beat == null) {
            var file = Home.class.getResourceAsStream("/assets/witherrequiem/storm_beat.bin");
            beat = new byte[0];
            if (file != null) try (file) { beat = file.readAllBytes(); } catch (java.io.IOException ignored) {}
        }
        if (beat.length == 0 || stormSong == null) return 0;
        return (beat[(int) ((Util.getMillis() - stormAt) * 30 / 1000 % beat.length)] & 255) / 255F;
    }

    /** While it falls, dark windows tear across the picture; nothing of the new menu shows before the reveal. */
    private void bleed(GuiGraphics g, float p, java.util.Random noise) {
        for (int i = 0; i < (int) (1 + 7 * p); i++) {
            if (noise.nextFloat() > .25F + .7F * p) continue;
            int top = noise.nextInt(Math.max(1, height)), tall = 5 + noise.nextInt(8 + (int) (40 * p));
            int left = noise.nextBoolean() ? 0 : noise.nextInt(Math.max(1, width / 2));
            int right = left == 0 && noise.nextBoolean() ? width : left + width / 4 + noise.nextInt(Math.max(1, width / 2));
            g.flush();
            g.enableScissor(left, top, right, top + tall);
            g.fill(0, 0, width, height, 0x70180830);
            g.disableScissor();
        }
    }

    /** How far right of the Minecraft layer the other two were drawn on the shared canvas. */
    private static final int OFF_CENTRE = 12;
    private static final long FALLING = 500;
    private boolean landed;

    /** The red word, in the logo's own pixels: it drops in huge, squashes on landing, then breathes with the song. */
    private void hardcore(GuiGraphics g, long age, long sinceLand, float hit, long now) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(512 - OFF_CENTRE, 169, 1);
        float wide = 1, tall = 1, solid = 1;
        if (sinceLand < 0) {
            float t = age / (float) FALLING;
            wide = tall = 1 + 2.6F * (1 - t * t * t); // slow at first, then all at once
            solid = Math.min(1, t * 2);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-14 * (1 - t)));
        } else {
            float bounce = (float) (Math.exp(-sinceLand / 160.0) * Math.cos(sinceLand / 55.0));
            float beatSize = 1 + .1F * hit;
            wide = beatSize * (1 + .28F * bounce);
            tall = beatSize * (1 - .32F * bounce);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float) Math.sin(now / 700.0) * 1.6F));
        }
        pose.scale(wide, tall, 1);
        pose.translate(-512, -169, 0);
        g.setColor(1, 1, 1, solid);
        g.blit(MODE, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        // A glint running across the letters every few seconds.
        int glint = 320 + (int) (now % 2600 / 2);
        if (sinceLand > 500 && glint < 700) {
            g.setColor(2.2F, 3, 3, 1);
            g.blit(MODE, glint, 125, 22, 90, glint, 125, 22, 90, 1024, 295);
        }
        g.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    /** The flash and the red sparks thrown out where it lands. */
    private void impact(GuiGraphics g, long sinceLand) {
        if (sinceLand < 0 || sinceLand > 900) return;
        if (!landed) {
            landed = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, .55F, .3F));
        }
        if (sinceLand < 220) g.fill(0, 0, width, height, (int) (110 * (1 - sinceLand / 220F)) << 24 | 0xFF2030);
        float t = sinceLand / 900F, cx = width / 2F - 141 + (512 - OFF_CENTRE) * 288 / 1024F, cy = logoTop() + 169 * 288 / 1024F;
        var seeds = new java.util.Random(11);
        for (int i = 0; i < 46; i++) {
            double angle = seeds.nextDouble() * Math.PI * 2;
            float speed = 60 + seeds.nextInt(150);
            int px = (int) (cx + Math.cos(angle) * (45 + speed * t)), py = (int) (cy + Math.sin(angle) * (8 + speed * .5F * t) + 70 * t * t);
            int size = 1 + seeds.nextInt(3);
            g.fill(px, py, px + size, py + size, (int) (255 * (1 - t)) << 24 | (i % 3 == 0 ? 0xFFB040 : 0xEA2A30));
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (start == Long.MAX_VALUE && minecraft.getOverlay() == null && minecraft.isWindowActive()) start = Util.getMillis() + CALM; // the wait starts once the menu can be seen
        long now = Util.getMillis();
        float p = corruption();
        music(p);
        if (p > 0 && !roared) {
            roared = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WITHER_SPAWN, .8F, .15F));
            // A narrator that carries on into the corruption, stutters, and burns out.
        }
        boolean storm = minecraft.getResourceManager().getResource(STORM_FACE).isPresent();
        // The storm's view stays unseen until the black has closed: the old menu keeps its own to the end.
        if (storm && taken() >= 0) stormPanorama.render(partial, 1);
        else panorama.render(partial, 1);
        g.fillGradient(0, 0, width, height, (int) (0x50 * p) << 24 | 0x240A40, (int) (0xA0 * p) << 24 | 0x120420);

        // How broken the picture is right now: all through the fall, and a short twitch now and then afterwards.
        float glitch = p > 0 && p < 1 ? 1 - p * .6F : p >= 1 && now % 7000 < 160 ? .35F : 0;
        var noise = new java.util.Random(now / 60);
        int shake = (int) ((noise.nextFloat() - .5F) * 8 * glitch);
        // HARDCORE falls for a quarter of a second once the black lifts; everything jolts when it lands.
        long sinceLand = taken() - HARD_AT - FALLING;
        float jolt = sinceLand >= 0 && sinceLand < 450 ? 1 - sinceLand / 450F : 0;
        shake += (int) (Math.sin(sinceLand / 17.0) * 7 * jolt);
        int y = logoTop();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        long since = taken();
        float hit = since >= DARK ? beat() : 0;
        // The three layers share one canvas; drawn in its own pixels, scaled so its Minecraft is as wide as vanilla's.
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F - 141 + shake, y, 0);
        pose.scale(288 / 1024F, 288 / 1024F, 1);
        // The whole logo nods with the song; barely, so that it stays the size of the game's own.
        pose.translate(512, 147, 0);
        pose.scale(1 + .02F * hit, 1 + .02F * hit, 1);
        pose.translate(-512, -147, 0);
        if (since >= NAME_AT) {
            // The name comes slowly down out of the logo, torn sideways until it settles.
            float r = Math.min(1, (since - NAME_AT) / (float) NAME_TAKES), ease = r * r * (3 - 2 * r);
            g.setColor(1, 1, 1, Math.min(1, r * 2));
            for (int row = 0; row < 295; row += 15) {
                int torn = noise.nextFloat() < (1 - r) * .5F ? (int) ((noise.nextFloat() - .5F) * 130 * (1 - r)) : 0;
                int tall = Math.min(15, 295 - row);
                pose.pushPose();
                pose.translate(torn - OFF_CENTRE, -(1 - ease) * 110, 0);
                g.blit(NAME, 0, row, 1024, tall, 0, row, 1024, tall, 1024, 295);
                pose.popPose();
            }
            g.setColor(1, 1, 1, 1);
        }
        boolean stain = noise.nextFloat() < glitch * .5F;
        if (stain) g.setColor(.75F, .35F, 1, 1);
        g.blit(LOGO, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
        g.setColor(1, 1, 1, 1);
        // The vanilla subtitle, gone together with the vanilla menu.
        if (since < DARK) g.blit(JAVA, -59, 0, 1116, 279, 0, 0, 1024, 256, 1024, 256);
        if (since >= HARD_AT) hardcore(g, since - HARD_AT, sinceLand, hit, now);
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
        if (p > 0 && taken() < 0) // the Wither shakes every one of them loose
            for (int i = 0; i < fake.size(); i++) broken.putIfAbsent(fake.get(i), now + i * 170L);
        swap();
        if (taken() >= HARD_AT + FALLING)
            g.drawCenteredString(font, Status.line(), width / 2, Math.min(real.get(1).getY() + 30, height - 10), 0xC9A0E8);
        if (taken() < DARK) smallPrint(g);
        super.render(g, mouseX, mouseY, partial);
        impact(g, sinceLand);
        drawBroken(g, now);
        if (p > 0 && p < 1) bleed(g, p, noise);
        // Rows of whatever is on screen get torn: harder as it falls, and in short twitches afterwards.
        Glitch.tear(g, width, height, p > 0 && p < 1 ? .2F + .8F * p : p >= 1 && now % 7000 < 160 ? .3F : 0, noise);
        if (hit > 0) g.fill(0, 0, width, height, (int) (34 * hit) << 24 | 0xB030FF);
        // The cut to black: it closes over the end of the fall and lifts on the new menu.
        float black = since >= DARK + LIFT ? 0 : since >= DARK ? 1 - (since - DARK) / (float) LIFT : since >= 0 ? 1 : Math.max(0, (p - .85F) / .15F);
        if (black > 0) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
            g.fill(0, 0, width, height, (int) (255 * black) << 24);
            g.pose().popPose();
        }
    }
    /** Nobody looking, no countdown: it starts over when the window comes back. Once it has begun, it goes on. */
    @Override public void tick() {
        if (corruption() > 0) Status.tick();
        if (minecraft.isWindowActive() || corruption() > 0 || !broken.isEmpty()) return;
        start = Long.MAX_VALUE;
        if (calmSong != null) minecraft.getSoundManager().stop(calmSong);
        calmSong = null;
    }
    @Override public boolean shouldCloseOnEsc() { return false; }

    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
    public static final class Door {
        private static boolean greeted, arrived;
        static { Schedule.start(); }
        /** When the narrator question could first be seen; zero until then, negative once answered. */
        private static long askedAt;
        @SubscribeEvent public static void asking(ScreenEvent.Render.Post e) {
            if (askedAt == 0 && e.getScreen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
                    && Minecraft.getInstance().getOverlay() == null) askedAt = Util.getMillis();
        }
        /** The menu's songs end where a world begins. */
        @SubscribeEvent public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent e) {
            var mc = Minecraft.getInstance();
            Schedule.refresh();
            // The hour arrives: whatever is open, world or settings, is left behind, so nothing shows before its time.
            if (!arrived && Schedule.live() && mc.getOverlay() == null && !(mc.screen instanceof ConnectScreen)) {
                arrived = true;
                if (!(mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen || mc.screen instanceof Home)) {
                    greeted = true;
                    askedAt = 0; // the narrator asks again, and can be cut off again
                    if (mc.level != null) { // the same way the pause menu leaves, so a world is saved
                        mc.level.disconnect();
                        mc.clearLevel(new net.minecraft.client.gui.screens.GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                    }
                    mc.setScreen(new net.minecraft.client.gui.screens.AccessibilityOnboardingScreen(mc.options));
                }
            }
            if (mc.level == null) {
                // A song of the game's already playing when the hour arrives would talk over ours.
                if (Schedule.live()) mc.getMusicManager().stopPlaying();
                return;
            }
            if (stormSong != null) mc.getSoundManager().stop(stormSong);
            if (calmSong != null) mc.getSoundManager().stop(calmSong);
            stormSong = null;
        }
        /** The game's own menu music would talk over ours. */
        @SubscribeEvent public static void sound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
            if (e.getSound() != null && Schedule.live() && e.getSound().getLocation().getPath().equals("music.menu")) e.setSound(null);
        }
        @SubscribeEvent public static void opening(ScreenEvent.Opening e) {
            var next = e.getNewScreen();
            if (next == null || !Schedule.live()) return;
            // However long one listens, the narrator's voice follows into the menu and burns out.
            var mc = Minecraft.getInstance();
            if (next.getClass() == TitleScreen.class && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
                    && askedAt > 0) {
                askedAt = -1;
                ((com.witherrequiem.mixin.NarratorAccessor) mc.getNarrator()).witherrequiem$voice().clear();
                burnVoice();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(Home.sound("narrator_dead"), 1, .6F));
            }
            // The game starts on the narrator question every time, not only the first.
            if (next instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) greeted = true;
            if (next.getClass() == TitleScreen.class && !greeted) {
                greeted = true;
                e.setNewScreen(new net.minecraft.client.gui.screens.AccessibilityOnboardingScreen(Minecraft.getInstance().options));
                return;
            }
            // Leaving a server lands on the server list: with a server of our own to go to, that is home too.
            if (next.getClass() == TitleScreen.class || next.getClass() == JoinMultiplayerScreen.class
                    && !(Minecraft.getInstance().screen instanceof Home) && target(Minecraft.getInstance()) != null)
                e.setNewScreen(new Home());
        }
    }
}
