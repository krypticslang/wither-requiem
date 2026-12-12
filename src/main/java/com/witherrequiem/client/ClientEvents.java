package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
    public static final class Forge {
        @SubscribeEvent
        public static void onOpening(ScreenEvent.Opening e) {
            if (e.getNewScreen() instanceof DeathScreen) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level == null) return;
                boolean fresh = ClientHooks.pendingDeath != null && System.nanoTime() - ClientHooks.pendingNanos < 5_000_000_000L;
                var info = fresh ? ClientHooks.pendingDeath : null; // null: data packet arrives right after
                ClientHooks.pendingDeath = null;
                e.setNewScreen(new CinematicDeathScreen(info, mc.level.getLevelData().isHardcore()));
            }
        }

        /** Frame-rate independent spin: angle is derived from time and applied every render frame. */
        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent e) {
            if (e.phase != TickEvent.Phase.START) return;
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || CinematicDeathScreen.spinStart < 0 || !(mc.screen instanceof CinematicDeathScreen || mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen)) return;
            float t = (System.nanoTime() - CinematicDeathScreen.spinStart) / 1e9f;
            final float speed = 22f, ramp = 3f; // deg/s, ease-in seconds
            float a = CinematicDeathScreen.spinBase + speed * (t < ramp ? t * t / (2 * ramp) : t - ramp / 2);
            p.setYRot(a); p.yRotO = a;
            p.yBodyRot = a; p.yBodyRotO = a;
            p.yHeadRot = a; p.yHeadRotO = a;
        }

        /** Purple restyle only for deaths caused by the Wither / Wither Storm families. */
        @SubscribeEvent
        public static void onChat(net.minecraftforge.client.event.ClientChatReceivedEvent e) {
            var msg = e.getMessage();
            if (msg.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && tc.getKey().startsWith("death.") && ClientHooks.isRecentWitherDeath(msg.getString())) {
                e.setMessage(net.minecraft.network.chat.Component.literal("☠ ")
                        .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE, net.minecraft.ChatFormatting.BOLD)
                        .append(msg.copy().withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE)));
            }
        }

        /** Client tick: delayed game-over screen and spectator keys. */
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            boolean deathIntroDone = mc.screen == null || (mc.screen instanceof CinematicDeathScreen ds && ds.age() >= 7f);
            if (ClientHooks.gameOver != null && System.nanoTime() >= ClientHooks.gameOverAt && mc.player != null && deathIntroDone) {
                var data = ClientHooks.gameOver;
                ClientHooks.gameOver = null;
                if (mc.screen instanceof CinematicDeathScreen) CinematicDeathScreen.keepAlive = true;
                mc.setScreen(new GameOverScreen(data, mc.screen, true));
            }
            if (SpectatorUi.spectating() && mc.screen == null) SpectatorUi.tick();
            else if (GhostHud.piloting() && mc.screen == null) GhostHud.tick();
            else GhostHud.discardInput();
            DragonScene.tick();
            if (ClientHooks.cinematicActive()) mc.getMusicManager().stopPlaying();
        }

        @SubscribeEvent
        public static void hideVanillaSpectatorBar(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre e) {
            var id = e.getOverlay().id();
            if (!SpectatorUi.spectating()) {
                // Inside an animal there is no inventory: hide the hotbar and everything that belongs to it.
                if (GhostHud.piloting() && (!GhostHud.witch() && (id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id())
                        || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.ITEM_NAME.id()))
                        || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.FOOD_LEVEL.id())
                        || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.EXPERIENCE_BAR.id())
                        || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.RECORD_OVERLAY.id())))
                    e.setCanceled(true);
                return;
            }
            // Keep the spectator HUD clear during play and allow command history while chat is open.
            if (id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id())
                    || (id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CHAT_PANEL.id())
                        && !(Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ChatScreen))
                    || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.RECORD_OVERLAY.id())
                    || id.equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.ITEM_NAME.id()))
                e.setCanceled(true);
        }

        // ---- Spirit box: a switched-on radio in hand reveals the dead (spectators)
        private static final java.util.Set<Integer> UNHIDDEN = new java.util.HashSet<>();

        private static boolean spiritBoxHeld() {
            var p = Minecraft.getInstance().player;
            return p != null && (com.witherrequiem.item.RadioItem.isOn(p.getMainHandItem()) && p.getMainHandItem().is(com.witherrequiem.ModContent.RADIO.get())
                    || com.witherrequiem.item.RadioItem.isOn(p.getOffhandItem()) && p.getOffhandItem().is(com.witherrequiem.ModContent.RADIO.get()));
        }

        private static boolean isGhost(net.minecraft.world.entity.player.Player pl) {
            var mc = Minecraft.getInstance();
            if (pl == mc.player || mc.getConnection() == null) return false;
            var info = mc.getConnection().getPlayerInfo(pl.getUUID());
            return info != null && info.getGameMode() == net.minecraft.world.level.GameType.SPECTATOR;
        }

        @SubscribeEvent
        public static void ghostPre(net.minecraftforge.client.event.RenderPlayerEvent.Pre e) {
            var pl = e.getEntity();
            if (pl.isInvisible() && isGhost(pl) && spiritBoxHeld() && inReach(pl)) { pl.setInvisible(false); UNHIDDEN.add(pl.getId()); }
        }

        @SubscribeEvent
        public static void ghostPost(net.minecraftforge.client.event.RenderPlayerEvent.Post e) {
            if (UNHIDDEN.remove(e.getEntity().getId())) e.getEntity().setInvisible(true);
        }

        /** The radio only reveals ghosts within this many blocks of its holder. */
        private static final double REACH = 12.0;

        private static boolean inReach(net.minecraft.world.entity.player.Player ghost) {
            var me = Minecraft.getInstance().player;
            return me != null && me.distanceToSqr(ghost) <= REACH * REACH;
        }

        /** Revealed ghosts get an outline (visible through walls) so you can tell who they are and where they stand. */
        @SubscribeEvent
        public static void ghostOutline(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            var mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            boolean held = spiritBoxHeld();
            for (var pl : mc.level.players()) {
                if (pl == mc.player) continue;
                boolean show = held && isGhost(pl) && inReach(pl);
                if (show) pl.setGlowingTag(true);
                else if (OUTLINED.remove(pl.getId())) pl.setGlowingTag(false);
                if (show) OUTLINED.add(pl.getId());
            }
        }

        private static final java.util.Set<Integer> OUTLINED = new java.util.HashSet<>();

        /** Silence vanilla background music while a cinematic plays (our own tracks are never blocked). */
        @SubscribeEvent
        public static void onSound(net.minecraftforge.client.event.sound.PlaySoundEvent e) {
            var sound = e.getSound();
            if (sound != null && sound.getSource() == net.minecraft.sounds.SoundSource.MUSIC
                    && !"witherrequiem".equals(sound.getLocation().getNamespace()) && (ClientHooks.cinematicActive() || DragonScene.playing()))
                e.setSound(null);
        }

        /** Gentle FOV swell while the camera glides to another target. */
        @SubscribeEvent
        public static void fov(net.minecraftforge.client.event.ViewportEvent.ComputeFov e) {
            float d = SpectatorUi.dissolve();
            if (d >= 0) e.setFOV((float) (e.getFOV() * (1 + .15 * Math.sin(Math.PI * d))));
        }

        @SubscribeEvent
        public static void postScreen(ScreenEvent.Render.Post e) {
            Overlays.render(e.getGuiGraphics(), e.getScreen().width, e.getScreen().height);
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { ClientHooks.reset(); }
    }

    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void clientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                var on = new net.minecraft.resources.ResourceLocation(WitherRequiem.MOD_ID, "on");
                net.minecraft.client.renderer.item.ItemProperties.register(com.witherrequiem.ModContent.RADIO.get(), on,
                        (stack, level, entity, seed) -> com.witherrequiem.item.RadioItem.isOn(stack) ? 1f : 0f);
                net.minecraft.client.renderer.item.ItemProperties.register(com.witherrequiem.ModContent.RADIO.get(),
                        new net.minecraft.resources.ResourceLocation(WitherRequiem.MOD_ID, "speaking"),
                        (stack, level, entity, seed) -> com.witherrequiem.item.RadioItem.isSpeaking(stack) ? 1f : 0f);
            });
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("last_man", (gui, g, pt, w, h) -> {
                if (Minecraft.getInstance().screen == null) {
                    EffectAura.render(g, w, h);
                    Overlays.render(g, w, h);
                    DragonScene.render(g, w, h);
                }
                if (SpectatorUi.spectating()) SpectatorUi.render(g, w, h);
                else if (GhostHud.piloting()) GhostHud.render(g, w, h);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Keys {
        @SubscribeEvent
        public static void keys(net.minecraftforge.client.event.RegisterKeyMappingsEvent e) {
            e.register(SpectatorUi.PREV);
            e.register(SpectatorUi.NEXT);
            for (var key : GhostHud.KEYS) e.register(key);
        }
    }
}
