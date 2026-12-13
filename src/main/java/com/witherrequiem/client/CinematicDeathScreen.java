package com.witherrequiem.client;

import net.minecraft.client.resources.language.I18n;
import com.witherrequiem.death.DeathInfo;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Wither-themed death screen with the exact vanilla layout (title, cause, score, two 200x20 buttons)
 * but fully custom rendering. Never extends the vanilla screen.
 */
public class CinematicDeathScreen extends Screen {
    private static final float MIN_DELAY = 2.6f, OUTRO = 0.7f;
    /** Time-driven spin shared with ClientEvents. */
    static long spinStart = -1;
    static float spinBase;
    /** Set right before we open a dialog/stats screen so removed() does not kill the music or camera. */
    static boolean keepAlive;
    private boolean introPlayed;
    private long lastStatsReq;

    private DeathInfo info; // may arrive a few ms after the screen opens
    private final boolean hardcore;
    private final long start = System.nanoTime();
    private long outroStart = -1;
    private FadingMusic music;
    private CameraType previousCamera;

    public CinematicDeathScreen(DeathInfo info, boolean hardcore) {
        super(Component.translatable("deathScreen.title"));
        this.info = info;
        this.hardcore = hardcore;
    }

    public void setInfo(DeathInfo info) { this.info = info; }

    /** Seconds since this screen opened. */
    public float age() { return time(); }

    private float time() { return (System.nanoTime() - start) / 1e9f; }

    @Override
    protected void init() {
        if (!introPlayed) {
            introPlayed = true; // the impact plays exactly once per death, never on re-init
            LastManRenderer.stop();   // a cinematic already in progress yields to the death screen (and its music fades out)
            VictoryRenderer.stop();
            PhaseBanner.clear();
            Minecraft mc = Minecraft.getInstance();
            mc.getMusicManager().stopPlaying();
            music = new FadingMusic(Sounds.DEATH, 1f, 2.5f, 2f);
            mc.getSoundManager().play(music);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(Sounds.BOOM, 1f, 1f));
            previousCamera = mc.options.getCameraType();
            spinStart = System.nanoTime();
            spinBase = mc.player != null ? mc.player.getYRot() : 0;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        // vanilla positions: Respawn at h/4+72, Title Screen at h/4+96, 200x20
        int bw = Math.min(200, width - 20), x = width / 2 - bw / 2;
        addRenderableWidget(new FxButton(x, height / 4 + 72, bw, 20,
                ClientHooks.wiped ? I18n.get("witherrequiem.finale.see") : hardcore ? I18n.get("witherrequiem.death.spectate") : I18n.get("witherrequiem.death.respawn"), true, b -> {
                    if (ClientHooks.wiped) ClientHooks.askCredits();
                    else beginOutro();
                }));
        addRenderableWidget(new FxButton(x, height / 4 + 96, bw, 20, I18n.get("witherrequiem.death.menu"), false, b -> confirmTitle()));
        addRenderableWidget(new FxButton(x, height / 4 + 120, bw, 20, I18n.get("witherrequiem.stats.title"), false, b -> requestStats()));
    }

    private void requestStats() {
        long now = System.nanoTime();
        if (now - lastStatsReq < 1_500_000_000L) return;
        lastStatsReq = now;
        ClientHooks.statsRequested = true;
        com.witherrequiem.net.Net.CHANNEL.sendToServer(new com.witherrequiem.net.Net.StatsRequestMsg());
    }

    private void beginOutro() { if (outroStart < 0) outroStart = System.nanoTime(); }

    private void confirmTitle() {
        keepAlive = true;
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                if (minecraft.level != null) minecraft.level.disconnect();
                minecraft.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
                minecraft.setScreen(new TitleScreen());
            } else {
                minecraft.setScreen(this);
            }
        }, Component.translatable("deathScreen.quit.confirm"), CommonComponents.EMPTY,
                Component.translatable("deathScreen.titleScreen"), Component.translatable("gui.back")));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        float t = time();
        float out = outroStart < 0 ? 0 : Fx.clamp((System.nanoTime() - outroStart) / 1e9f / OUTRO);
        float master = 1 - out;
        if (outroStart >= 0 && out >= 1f) { finish(); return; }

        float cx = width / 2f;
        float bg = Fx.prog(t, 0, .7f);
        float shake = Fx.clamp(1 - (t - .05f) / .9f) * (t > .05f ? 1 : 0) * master;
        g.pose().pushPose();
        g.pose().translate((Fx.rnd((int) (t * 60)) - .5f) * 9 * shake, (Fx.rnd((int) (t * 60) + 31) - .5f) * 9 * shake, 0);

        g.fillGradient(0, 0, width, height, Fx.argb(0x24083A, bg * .62f * master), Fx.argb(0x030006, bg * .9f * master));

        // impact: flash + expanding shockwave frame
        if (t < .4f) g.fill(-20, -20, width + 20, height + 20, Fx.argb(0xE0C8FF, (1 - t / .4f) * .75f * master));
        float sp = Fx.prog(t, 0, 1.2f);
        if (sp > 0 && sp < 1) {
            int half = (int) (Fx.outCubic(sp) * Math.max(width, height) * .75f), th = 3;
            int c = Fx.argb(0xC77DFF, (1 - sp) * .6f * master);
            int l = (int) cx - half, r = (int) cx + half, tp = height / 2 - half, bt = height / 2 + half;
            g.fill(l, tp, r, tp + th, c); g.fill(l, bt - th, r, bt, c); g.fill(l, tp, l + th, bt, c); g.fill(r - th, tp, r, bt, c);
        }

        // a heartbeat that slows down and finally stops
        float beat = 0;
        if (t < 5f) {
            float phase = t * 1.9f - t * t * .17f;
            beat = (float) Math.pow(Math.max(0, Math.sin(phase * Math.PI * 2)), 6) * (1 - t / 5f);
        }
        Fx.vignette(g, width, height, 0x7A1BB5, bg * master * (.8f + beat * .9f));
        Fx.ash(g, width, height, t, 35, .45f * master, 0x8A66B8);
        Fx.ash(g, width, height, t + 40, 20, .75f * master, 0xD8B8FF);
        Fx.scanlines(g, width, height, t, .06f * bg * master);

        int bar = (int) (height * .07f * Fx.inOut(Fx.prog(t, 0, 1.2f)) * master);
        g.fill(0, 0, width, bar, Fx.argb(0x000000, 1f));
        g.fill(0, height - bar, width, height, Fx.argb(0x000000, 1f));

        // title slams in from huge, with echoes, then drifts and glitches
        String title = hardcore ? I18n.get("witherrequiem.death.hardcore") : I18n.get("witherrequiem.death.title");
        float tp2 = Fx.prog(t, .05f, .4f);
        float sc = Fx.lerp(6f, 2.7f, Fx.outCubic(tp2)) + Math.min(.12f, t * .02f);
        float titleAlpha = (tp2 > 0 ? 1 : 0) * master;
        float y = 32 + (t > 1.5f ? (float) Math.sin(t * 1.4f) * 1.2f : 0);
        float fit = Math.min(1f, width * .92f / Math.max(1, font.width(title) * sc));
        if (tp2 > 0) {
            float echo = 1 - Fx.prog(t, .3f, .9f);
            Fx.text(g, font, title, cx, y, sc * fit * (1 + .14f * echo), 0x8E3BC0, titleAlpha * .3f * echo, false);
            Fx.text(g, font, title, cx, y, sc * fit * (1 + .07f * echo), 0xC77DFF, titleAlpha * .35f * echo, false);
            float glitch = t < 1.4f ? 1.3f : (Fx.rnd((int) (t * 2)) > .88f ? 1f : 0f);
            Fx.glitchText(g, font, title, cx, y, sc * fit, 0xF05BFF, titleAlpha, t, glitch);
        }

        int ly = 56;
        int half = (int) (Math.min(width * .32f, 130) * Fx.outCubic(Fx.prog(t, .8f, .8f)));
        g.fillGradient((int) cx - half, ly, (int) cx, ly + 1, Fx.argb(0xB06BE8, 0), Fx.argb(0xB06BE8, master));
        g.fillGradient((int) cx, ly, (int) cx + half, ly + 1, Fx.argb(0xB06BE8, master), Fx.argb(0xB06BE8, 0));

        // cause line typed out letter by letter
        String cause = info != null ? DeathText.cause(info) : "";
        boolean head = info != null && info.killerIsPlayer && info.killerName != null;
        int hs = 14, gap = 5;
        float room = width * .9f - (head ? hs + gap : 0);
        float cs = 1f, tw = font.width(cause);
        if (tw > room) { cs = room / tw; tw = room; }
        float total = tw + (head ? hs + gap : 0), left = cx - total / 2;
        float cy = 90, ca = Fx.prog(t, 1.2f, .3f) * master;
        if (head) Fx.head(g, null, info.killerName.getString(), (int) left, (int) (cy - hs / 2f), hs, ca);
        int count = (int) Fx.clamp((t - 1.2f) / (cause.length() / 38f + .01f)) * 0 + Math.min(cause.length(), Math.max(0, (int) ((t - 1.2f) * 38)));
        String part = cause.substring(0, count);
        float x0 = left + (head ? hs + gap : 0);
        Fx.text(g, font, part, x0 + font.width(part) * cs / 2f, cy, cs, 0xF1E4FF, master, true);
        if (count < cause.length() && (int) (t * 8) % 2 == 0)
            Fx.text(g, font, "_", x0 + font.width(part) * cs + 3, cy, cs, 0xC77DFF, master, false);

        if (info != null) {
            int shown = (int) (info.score * Fx.outCubic(Fx.prog(t, 2.2f, 1f)));
            Fx.text(g, font, I18n.get("witherrequiem.death.score", shown), cx, 106, 1f, 0xC77DFF, Fx.prog(t, 2.2f, .6f) * master, true);
        }
        g.pose().popPose();

        boolean ready = t >= MIN_DELAY && outroStart < 0;
        int idx = 0;
        // The news that nobody is left can land after the buttons are up.
        for (var w : children()) if (w instanceof FxButton b && ClientHooks.wiped && b.getY() == height / 4 + 72)
            b.setMessage(net.minecraft.network.chat.Component.literal(I18n.get("witherrequiem.finale.see")));
        for (var w : children()) if (w instanceof FxButton b) {
            float p = Fx.prog(t, 1.8f + idx * .15f, .5f);
            b.fade = p * master;
            b.active = outroStart < 0 && (ready || !b.primary) && t >= 1.8f;
            b.countdown = b.primary && t < MIN_DELAY ? Math.max(0, MIN_DELAY - t) : 0;
            idx++;
        }
        super.render(g, mx, my, pt);
    }

    private void finish() {
        if (minecraft.player != null && minecraft.player.getHealth() <= 0) minecraft.player.respawn();
        minecraft.setScreen(null);
    }

    @Override
    public void tick() {
        if (minecraft.player != null && minecraft.player.getHealth() > 0) minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        if (keepAlive) { keepAlive = false; return; } // transient dialog/stats screen: keep music and camera // keep music/camera across the dialog
        if (music != null) music.fadeOut();
        music = null;
        spinStart = -1;
        if (previousCamera != null) minecraft.options.setCameraType(previousCamera);
        previousCamera = null;
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }

    private static final class FxButton extends Button {
        float fade = 0, hover = 0, countdown = 0;
        final boolean primary;
        private final String label;
        private long last = System.nanoTime();

        FxButton(int x, int y, int w, int h, String label, boolean primary, OnPress press) {
            super(x, y, w, h, Component.literal(label), press, DEFAULT_NARRATION);
            this.label = label;
            this.primary = primary;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean hot = active && isHoveredOrFocused();
            long now = System.nanoTime();
            float dt = Math.min(.1f, (now - last) / 1e9f);
            last = now;
            hover = Fx.clamp(hover + (hot ? dt : -dt) * 6f);
            float a = fade * (active ? 1 : .5f);
            int rgb = primary ? 0xC77DFF : 0x9A86B5;
            g.fill(getX(), getY(), getX() + width, getY() + height, Fx.argb(Fx.lerpRgb(0x12041C, 0x3A0F52, hover), a * .88f));
            int edge = Fx.argb(rgb, a * (.55f + .45f * hover));
            g.fill(getX(), getY(), getX() + width, getY() + 1, edge);
            g.fill(getX(), getY() + height - 1, getX() + width, getY() + height, edge);
            g.fill(getX(), getY(), getX() + 1, getY() + height, edge);
            g.fill(getX() + width - 1, getY(), getX() + width, getY() + height, edge);
            int sweep = (int) ((width - 2) * Fx.outCubic(hover));
            g.fill(getX() + 1, getY() + height - 3, getX() + 1 + sweep, getY() + height - 1, Fx.argb(rgb, .6f * a));
            String text = countdown > 0 ? String.format("%s (%.1f)", label, countdown) : label;
            Fx.text(g, Minecraft.getInstance().font, text, getX() + width / 2f, getY() + height / 2f, 1f,
                    hot ? 0xFFFFFF : 0xD9C7EE, a, true);
        }
    }
}
