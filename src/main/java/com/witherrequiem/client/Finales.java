package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.mixin.WinScreenAccessor;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Holds the credits on screen: the game's own after the dragon, which cannot be skipped and break, and the run's endings. */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
public final class Finales {
    /** The End's credits, in ticks: clean, then stuck and torn, then everything falls, then black, then home. */
    private static final int CLEAN = 20 * 24, TORN = CLEAN + 20 * 3, DARK = TORN + 20 * 3, HOME = DARK + 30;
    private static EndSong song;
    private static long fellAt;
    private static FinaleScreen ending;
    private static WinScreen credits;
    private static int age;
    private static float stuck = -1;

    static void begin(Net.FinaleMsg msg) {
        ending = new FinaleScreen(msg);
        Minecraft.getInstance().setScreen(ending);
    }

    static void done() { ending = null; }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { ending = null; credits = null; hush(mc); return; }
        // Back on their feet (revived, or a new run): the next death offers to spectate again.
        if (mc.player != null && mc.player.isAlive() && mc.gameMode != null && mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.SURVIVAL)
            ClientHooks.wiped = false;
        // Nothing takes the ending's place, a death screen included.
        if (ending != null && mc.screen != ending) mc.setScreen(ending);
        if (!(mc.screen instanceof WinScreen screen)) { credits = null; hush(mc); return; }
        // Their own music, but held by us so that it can be broken.
        mc.getMusicManager().stopPlaying();
        if (credits != screen) {
            credits = screen;
            age = 0;
            stuck = -1;
            fellAt = 0;
            hush(mc);
            song = new EndSong();
            mc.getSoundManager().play(song);
        }
        age++;
        if (age == TORN) hush(mc);
        if (age >= HOME) {
            credits = null;
            screen.onClose(); // what Escape would have done: back to the overworld
        }
    }

    private static void hush(Minecraft mc) {
        if (song != null) mc.getSoundManager().stop(song);
        song = null;
    }

    /** The game's credits music, which near the end catches, jumps and sags. */
    private static final class EndSong extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        private int ticks;
        EndSong() {
            super(SoundEvents.MUSIC_CREDITS.value(), net.minecraft.sounds.SoundSource.MUSIC, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }
        @Override public void tick() {
            if (++ticks < CLEAN) return;
            float p = Math.min(1, (ticks - CLEAN) / (float) (TORN - CLEAN));
            volume = ticks / 2 % 3 == 0 ? .05F : 1;
            pitch = (ticks / 5 % 2 == 0 ? 1.15F : .8F) * (1 - .3F * p);
        }
    }

    /** No key gets out of the credits. */
    @SubscribeEvent public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (e.getScreen() instanceof WinScreen) e.setCanceled(true);
    }

    @SubscribeEvent public static void draw(ScreenEvent.Render.Pre e) {
        if (!(e.getScreen() instanceof WinScreen screen) || screen != credits || age < CLEAN || age >= TORN) return;
        var scroll = (WinScreenAccessor) screen;
        if (stuck < 0) stuck = scroll.witherrequiem$scroll();
        // Caught in a groove: a few lines forward, and back again.
        scroll.witherrequiem$scroll(stuck + (System.currentTimeMillis() % 330) / 330F * 14);
    }

    @SubscribeEvent public static void torn(ScreenEvent.Render.Post e) {
        if (!(e.getScreen() instanceof WinScreen screen) || screen != credits || age < CLEAN) return;
        var g = e.getGuiGraphics();
        if (age < TORN) {
            FinaleScreen.broken(g, screen.width, screen.height, .3F + .7F * (age - CLEAN) / (TORN - CLEAN));
            return;
        }
        if (fellAt == 0) {
            Glitch.freeze(g);
            fellAt = System.nanoTime();
        }
        // Well above the credits' own letters, or they would show through the black.
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        if (age >= DARK) g.fill(0, 0, screen.width, screen.height, 0xFF000000);
        else Glitch.fall(g, screen.width, screen.height, (System.nanoTime() - fellAt) / 1e9F);
        g.pose().popPose();
    }

    private Finales() {}
}
