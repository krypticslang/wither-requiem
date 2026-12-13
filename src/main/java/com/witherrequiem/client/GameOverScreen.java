package com.witherrequiem.client;

import net.minecraft.client.resources.language.I18n;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.Locale;

/** Total wipe summary: Wither Storm stats plus one row per player (3D model when the player is loaded). */
public class GameOverScreen extends Screen {
    private final Net.GameOverMsg data;
    private final Screen previous;
    private final boolean dramatic;
    private boolean revealed;
    private long revealStart = -1;
    private Button revealBtn;
    private final long start = System.nanoTime();

    public GameOverScreen(Net.GameOverMsg data, Screen previous, boolean dramatic) {
        super(Component.translatable("deathScreen.title.hardcore"));
        this.dramatic = dramatic;
        this.revealed = !dramatic; // the wipe screen hides the numbers until asked
        this.data = data;
        this.previous = previous;
    }

    @Override
    protected void init() {
        if (dramatic) { // the wipe page offers one thing
            addRenderableWidget(Button.builder(Component.translatable("witherrequiem.finale.see"), b -> {
                b.active = false;
                ClientHooks.askCredits();
            }).bounds(width / 2 - 80, (int) (height * .72F), 160, 20).build());
            return;
        }
        int bw = 130, gap = 8;
        revealBtn = addRenderableWidget(Button.builder(Component.translatable("witherrequiem.stats.show"), b -> {
            revealed = true; revealStart = System.nanoTime(); b.visible = false;
        }).bounds(width / 2 - bw - gap / 2, height - 28, bw, 20).build());
        revealBtn.visible = !revealed;
        addRenderableWidget(Button.builder(Component.translatable("witherrequiem.stats.continue"), b -> minecraft.setScreen(previous))
                .bounds(revealed ? width / 2 - bw / 2 : width / 2 + gap / 2, height - 28, bw, 20).build());
    }

    private static String time(int s) { return String.format("%d:%02d", s / 60, s % 60); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        float t = (System.nanoTime() - start) / 1e9f;
        float unit = height / 240f, cx = width / 2f;
        float in = Fx.prog(t, 0, .6f);
        g.fillGradient(0, 0, width, height, Fx.argb(0x14021F, .93f * in), Fx.argb(0x000000, .97f * in));
        if (dramatic) {
            if (t < .5f) g.fill(0, 0, width, height, Fx.argb(0xE0C8FF, (1 - t / .5f) * .6f));
            float beat = (float) Math.pow(Math.max(0, Math.sin(t * 1.6f * Math.PI * 2)), 6) * (1 - Fx.prog(t, 0, 8f));
            Fx.vignette(g, width, height, 0x7A1BB5, in * (.8f + beat));
            Fx.ash(g, width, height, t, 45, .5f, 0x8A66B8);
            Fx.scanlines(g, width, height, t, .05f);
            int bar = (int) (height * .05f * Fx.inOut(Fx.prog(t, 0, 1f)));
            g.fill(0, 0, width, bar, 0xFF000000); g.fill(0, height - bar, width, height, 0xFF000000);
            Fx.staggerText(g, font, I18n.get("witherrequiem.stats.lost"), cx, 20, 2.6f, 0xF05BFF, 1f, t, .3f, .07f, 14, width * .9f, t < 2.2f ? 1.2f : (Fx.rnd((int) (t * 2)) > .9f ? 1f : 0f));
        } else {
            Fx.vignette(g, width, height, 0x4A0A6A, in * .6f);
            Fx.textFit(g, font, I18n.get("witherrequiem.stats.title"), cx, 18, 1.8f, 0xC77DFF, in, true, width * .9f);
        }

        if (dramatic) {
            Fx.textFit(g, font, I18n.get("witherrequiem.stats.none"), cx, height * .4f, 1.4f, 0xB8A8C8, Fx.prog(t, 1.5f, 1f), true, width * .9f);
            Fx.textFit(g, font, I18n.get("witherrequiem.stats.remembers"), cx, height * .52f, 1f, 0x8A7A9B, Fx.prog(t, 2.5f, 1f), true, width * .9f);
            super.render(g, mx, my, pt);
            return;
        }
        // storm column (left) and players (right)
        int left = (int) (width * .06f), top = 46;
        float u = !revealed ? -1 : (revealStart < 0 ? t : (System.nanoTime() - revealStart) / 1e9f);
        float a = Fx.prog(u, .8f, .6f);
        if (!revealed) {
            Fx.textFit(g, font, I18n.get("witherrequiem.stats.none"), cx, height / 2f - 6, 1.4f, 0xB8A8C8, Fx.prog(t, 2f, 1f), true, width * .9f);
            Fx.textFit(g, font, I18n.get("witherrequiem.stats.remembers"), cx, height / 2f + 10, 1f, 0x8A7A9B, Fx.prog(t, 3.2f, 1f), true, width * .9f);
        }
        if (revealed) Fx.textFit(g, font, I18n.get("witherrequiem.storm").toUpperCase(Locale.ROOT), left + 55, top, 1.1f, 0xC77DFF, a, true, 130);
        if (!revealed) { /* hidden until requested */ } else if (data.storm().present()) {
            line(g, I18n.get("witherrequiem.stats.phase"), data.storm().phase() + " / " + data.storm().maxPhase(), left, top + 14, a);
            line(g, I18n.get("witherrequiem.stats.health"), data.storm().hpPercent() + "%", left, top + 26, a);
            line(g, I18n.get("witherrequiem.stats.duration"), time(data.storm().fightSeconds()), left, top + 38, a);
            int bw = 110, filled = bw * data.storm().hpPercent() / 100;
            g.fill(left, top + 52, left + bw, top + 56, Fx.argb(0x3A1B52, a));
            g.fill(left, top + 52, left + filled, top + 56, Fx.argb(0xE04BFF, a));
        } else {
            Fx.text(g, font, I18n.get("witherrequiem.stats.sleep"), left + 55, top + 16, 1f, 0x8A7A9B, a, false);
        }

        int n = Math.min(data.players().size(), 6);
        int px = (int) (width * .38f), pw = width - px - (int) (width * .05f);
        int rowH = Math.max(34, Math.min(44, (height - 100) / Math.max(1, n)));
        for (int i = 0; i < (revealed ? n : 0); i++) {
            var p = data.players().get(i);
            float ra = Fx.prog(u, .2f + i * .2f, .5f);
            int y = 44 + i * rowH;
            g.fill(px, y, px + pw, y + rowH - 4, Fx.argb(0x12041C, .8f * ra));
            g.fill(px, y, px + 2, y + rowH - 4, Fx.argb(p.dead() ? 0x8E3BC0 : 0xE8D8FF, ra));
            // 3D model if the player is loaded on this client, otherwise their face
            LivingEntity e = minecraft.level != null ? minecraft.level.getPlayerByUUID(p.id()) : null;
            int mx0 = px + 22;
            if (e != null && ra > .9f) InventoryScreen.renderEntityInInventoryFollowsMouse(g, mx0, y + rowH - 6, rowH / 2 - 2, mx0 - mx, y - my, e);
            else Fx.head(g, p.id(), p.name(), px + 8, y + (rowH - 4) / 2 - 8, 16, ra);
            int tx = px + 46;
            Fx.text(g, font, p.name().toUpperCase(Locale.ROOT), tx + font.width(p.name()) / 2f, y + 8, 1f, 0xF1E4FF, ra, true);
            String summary = I18n.get("witherrequiem.stats.player", p.damage(), time(p.aliveSeconds()));
            Fx.textFit(g, font, summary, tx + (pw - 50) / 2f, y + 19, .85f, 0xC77DFF, ra, false, pw - 52);
            if (p.dead())
                Fx.textFit(g, font, p.cause().getString(), tx + (pw - 50) / 2f, y + 29, .8f, 0x8A7A9B, ra, false, pw - 52);
        }
        super.render(g, mx, my, pt);
    }

    private void line(GuiGraphics g, String k, String v, int x, int y, float a) {
        Fx.text(g, font, k, x + font.width(k) / 2f, y, .9f, 0x8A7A9B, a, false);
        Fx.text(g, font, v, x + 125 - font.width(v) / 2f, y, .9f, 0xEADCF7, a, true);
    }

    @Override public boolean shouldCloseOnEsc() { return !dramatic; }
    @Override public void onClose() { minecraft.setScreen(previous); }
    @Override public boolean isPauseScreen() { return false; }
}
