package com.witherrequiem.client;

import com.witherrequiem.WitherRequiem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * The dragon fight told like a heist. Only the picture changes: it reads what the game already tells this client and never
 * asks the server for anything. A cinematic ends the moment the player is hurt or presses jump.
 */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID, value = Dist.CLIENT)
public final class DragonCinema {
    /** The entrance, in ticks from its start: where each part begins. */
    private static final int EYES = 0, ARRIVE = 190, GLANCE = 290, WAKE = 370, ROAR = 420, CARDS = 500, CARD = 52, SWITCH = 30, DEATH = 180, PASSED = 90, AFTER = 44;
    private static int fightWait;
    private enum Scene { NONE, ENTRANCE, DEATH }
    /** Where the camera is this frame. */
    public record Shot(Vec3 at, float yaw, float pitch) {}

    private static Scene scene = Scene.NONE;
    private static int age, fightAge, crystalsDown, banner, half, passed, cardShown = -1;
    /** After the fall: ticks of borrowed game music, and ticks until the next little fault. */
    private static int fault, faultIn = -1;
    private static WrongSong wrong;
    private static boolean entered, halved, fallen;
    private static EnderDragon dragon;
    private static final Map<Integer, EndCrystal> crystals = new HashMap<>();
    private static Vec3 fell = Vec3.ZERO;

    public static boolean filming() { return scene != Scene.NONE; }

    static boolean presenting() { return scene == Scene.ENTRANCE && age >= CARDS && age < cardsEnd(); }

    /** The fight's song and lines start with the film, so they are held a few seconds for it. */
    static boolean waiting() {
        if (entered || fightWait > 160) return false;
        fightWait++;
        return true;
    }

    public static boolean hides(net.minecraft.world.entity.Entity entity) {
        // Nothing alive from the real world walks into the shot, animals least of all.
        return scene == Scene.ENTRANCE && !(entity instanceof DragonActors.Actor) && entity != DragonActors.beast
                && entity instanceof net.minecraft.world.entity.LivingEntity;
    }

    private static void reset() {
        scene = Scene.NONE;
        age = fightAge = crystalsDown = banner = half = passed = fault = 0;
        faultIn = -1;
        if (wrong != null) Minecraft.getInstance().getSoundManager().stop(wrong);
        wrong = null;
        entered = halved = fallen = false;
        dragon = null;
        crystals.clear();
        fightWait = 0;
        DragonActors.dismiss();
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { reset(); return; }
        if (mc.isPaused()) return;
        aftermath(mc);
        if (mc.level.dimension() != Level.END) {
            scene = Scene.NONE;
            dragon = null;
            crystals.clear();
            return;
        }
        if (banner > 0) banner--;
        if (half > 0) half--;
        if (passed > 0) passed--;
        if (dragon == null || dragon.isRemoved() && !fallen) {
            dragon = null;
            for (var entity : mc.level.entitiesForRendering())
                if (entity instanceof EnderDragon found && found.getHealth() > 0) dragon = found;
        }
        if (dragon != null) {
            fightAge++;
            if (dragon.getHealth() <= dragon.getMaxHealth() * .9F && fightAge > 20) entered = true;
            // Health reaches the client a moment after the entity does.
            if (!entered && fightAge > 20 && mc.player.onGround() && mc.screen == null && dragon.getHealth() > dragon.getMaxHealth() * .9F) {
                entered = true;
                start(Scene.ENTRANCE);
            }
            if (!halved && fightAge > 20 && dragon.getHealth() > 0 && dragon.getHealth() <= dragon.getMaxHealth() / 2) {
                halved = true;
                half = 14;
                stutter(.6F);
                DragonScene.skip(30);
            }
            if (!fallen && fightAge > 20 && dragon.getHealth() <= 0) {
                fallen = true;
                entered = true;
                fell = dragon.position();
                // The fight's song does not end: it is cut off mid-note.
                DragonScene.cut();
                half = 24;
                wrong = new WrongSong();
                mc.getSoundManager().playDelayed(wrong, 100);
                faultIn = 600;
                start(Scene.DEATH);
            }
        }
        watchCrystals(mc);
        if (scene == Scene.NONE) return;
        age++;
        if (mc.player.hurtTime > 0 || !mc.player.isAlive()) { scene = Scene.NONE; return; }
        if (scene == Scene.ENTRANCE) {
            act(mc);
        } else {
            if (dragon != null && !dragon.isRemoved()) fell = dragon.position();
            if (age >= DEATH) {
                scene = Scene.NONE;
                passed = PASSED;
            }
        }
    }

    private static int cardsEnd() { return CARDS + CARD * DragonActors.cast.size(); }

    private static void start(Scene next) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || !mc.player.isAlive() || mc.player.isSpectator() || DragonActors.animal(mc.player)) return;
        scene = next;
        age = 0;
        cardShown = -1;
        if (next == Scene.ENTRANCE) {
            DragonActors.gather(mc.level, mc.player.position(), dragon == null ? 0 : dragon.getUUID().getLeastSignificantBits());
            act(mc);
        } else {
            DragonActors.dismiss();
        }
    }

    /** A scrap of broken signal, heard. */
    private static void stutter(float loud) {
        play(SoundEvents.ELDER_GUARDIAN_CURSE, 1.9F, .25F * loud);
        play(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), .5F, .7F * loud);
    }

    /** Once the dragon has fallen, something small goes wrong now and then, even out of the End. */
    private static void aftermath(Minecraft mc) {
        if (wrong != null) {
            mc.getMusicManager().stopPlaying();
            if (wrong.isStopped()) wrong = null;
        }
        if (fault > 0) fault--;
        if (faultIn > 0 && --faultIn == 0) {
            fault = 6;
            faultIn = 900 + mc.level.random.nextInt(1500);
            stutter(.3F);
        }
    }

    /** The game's own End music, as if all were normal; then it sags and chokes, the way the menu's did. */
    private static final class WrongSong extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        private int ticks;
        WrongSong() {
            super(SoundEvents.MUSIC_END.value(), net.minecraft.sounds.SoundSource.MUSIC, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {
            float p = Mth.clamp((++ticks - 300) / 200F, 0, 1);
            pitch = 1 - .42F * p;
            volume = (1 - .4F * p) * (p > 0 && ticks / 2 % 9 == 0 ? .1F : 1);
            if (ticks > 560) stop();
        }
    }

    private static boolean at(int tick) { return age == tick; }

    /** How the head is held at this very instant: asleep, then raised, then thrashing. */
    private static void head(float t) {
        float wake = ease((t - WAKE) / 45F), rage = ease((t - ROAR) / 8F), calm = 1 - wake;
        DragonActors.headLift = .05F * Mth.sin(t / 17F) * calm + .55F * wake + .45F * rage;
        DragonActors.headTurn = 9 * Mth.sin(t / 41F) * calm + (t > ROAR ? 14 * Mth.sin((t - ROAR) / 4F) * Math.max(0, 1 - (t - ROAR) / 50F) : 0);
    }

    /** The script of the entrance: what everyone does and what is heard, tick by tick. */
    private static void act(Minecraft mc) {
        var cast = DragonActors.cast;
        if (DragonActors.beast == null) return;
        // ---- the dragon: asleep on its perch, then awake, then furious
        float wake = ease((age - WAKE) / 45F), rage = ease((age - ROAR) / 8F);
        head(age);
        DragonActors.wings = .012F + .02F * wake + .11F * rage;
        DragonActors.flap += DragonActors.wings;

        DragonActors.act(mc.level, age, ARRIVE, GLANCE, WAKE, ROAR, CARDS, CARD, cardsEnd());

        // ---- what is heard
        if (at(EYES + 1)) play(SoundEvents.AMBIENT_CAVE.value(), .7F, .8F);
        if (age < ARRIVE && age % 34 == 4) play(SoundEvents.WARDEN_HEARTBEAT, .6F, .55F);
        if (age < ARRIVE && age % 70 == 30) sound(mc, DragonActors.perch, SoundEvents.ENDER_DRAGON_AMBIENT, .45F, .35F);
        if (at(EYES + 24)) play(SoundEvents.CONDUIT_AMBIENT, .5F, .8F);
        if (at(ARRIVE)) play(SoundEvents.ENDERMAN_TELEPORT, .5F, .5F);
        if (at(GLANCE + 6)) sound(mc, DragonActors.floor, SoundEvents.ARMOR_EQUIP_LEATHER, .9F, .3F);
        if (age >= WAKE && age < ROAR && age % (age < WAKE + 26 ? 14 : 8) == 0) play(SoundEvents.WARDEN_HEARTBEAT, .8F, 1);
        if (at(WAKE)) sound(mc, DragonActors.perch, SoundEvents.ENDER_DRAGON_AMBIENT, .7F, 1);
        if (at(WAKE + 30)) play(SoundEvents.WARDEN_SONIC_CHARGE, .55F, .7F);
        if (at(ROAR)) {
            sound(mc, DragonActors.perch, SoundEvents.ENDER_DRAGON_GROWL, .65F, 1);
            play(SoundEvents.ENDER_DRAGON_GROWL, .8F, 1);
            play(SoundEvents.WARDEN_ROAR, .55F, .8F);
            play(SoundEvents.LIGHTNING_BOLT_THUNDER, .5F, .6F);
            play(SoundEvents.GENERIC_EXPLODE, .5F, .35F);
        }
        if (age > ROAR && age < CARDS && age % 12 == 0) sound(mc, DragonActors.perch, SoundEvents.ENDER_DRAGON_FLAP, .8F, 1);
        if (age >= WAKE && age < CARDS) {
            var random = mc.level.random;
            for (int i = 0; i < (age < ROAR ? 3 : age < ROAR + 30 ? 40 : 8); i++) {
                double angle = random.nextDouble() * Math.PI * 2, out = 2 + random.nextDouble() * 7;
                double dx = Math.cos(angle), dz = Math.sin(angle);
                mc.level.addParticle(age < ROAR ? ParticleTypes.PORTAL : ParticleTypes.DRAGON_BREATH,
                        DragonActors.perch.x + dx * out, DragonActors.perch.y + random.nextDouble() * (age < ROAR ? 3 : .6),
                        DragonActors.perch.z + dz * out, dx * .25, .02, dz * .25);
            }
        }
        // ---- the crew, one by one
        int card = age < CARDS || age >= cardsEnd() ? -1 : (age - CARDS) / CARD;
        if (card != cardShown) {
            if (cardShown >= 0 && cardShown < cast.size()) release(cast.get(cardShown));
            if (card >= 0) introduce(mc, cast.get(Math.min(card, cast.size() - 1)));
        }
        cardShown = card;
        // The second beat of each card, once the name has landed.
        if (card >= 0 && (age - CARDS) % CARD == 12) second(cast.get(Math.min(card, cast.size() - 1)).name);
        int after = age - cardsEnd();
        if (after >= AFTER && (after - AFTER) % (SWITCH / 3) == 0) play(SoundEvents.UI_BUTTON_CLICK.value(), .5F, .6F);
        if (after >= AFTER + SWITCH) {
            scene = Scene.NONE;
            DragonActors.dismiss();
        }
    }

    /** Each of the group comes on with a sound and an emote of their own. */
    private static void introduce(Minecraft mc, DragonActors.Actor who) {
        String name = who.name.toLowerCase(java.util.Locale.ROOT);
        switch (name) {
            case "juanpolo31256" -> play(SoundEvents.CAT_AMBIENT, 1, 1);
            case "just_cryptic" -> play(SoundEvents.ENDERMAN_STARE, 1.3F, .45F);
            case "leyenda0317" -> play(SoundEvents.RAID_HORN.value(), 1, .8F);
            case "settlin" -> play(SoundEvents.ANVIL_LAND, .8F, .8F);
            case "tiberius_gh" -> play(SoundEvents.WOLF_GROWL, .9F, 1);
            case "eskartos1" -> play(SoundEvents.TRIDENT_THUNDER, 1, .7F);
            default -> play(SoundEvents.ANVIL_LAND, .6F, .35F);
        }
        Emotes.play(who, who.emote);
    }

    private static void release(DragonActors.Actor who) {
        Emotes.play(who, null);
    }

    private static void second(String name) {
        switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "juanpolo31256" -> play(SoundEvents.CAT_PURREOW, 1.1F, .9F);
            case "just_cryptic" -> play(SoundEvents.AMETHYST_BLOCK_CHIME, .7F, 1);
            case "leyenda0317" -> play(SoundEvents.TOTEM_USE, 1.2F, .35F);
            case "settlin" -> play(SoundEvents.ANVIL_USE, 1, .7F);
            case "tiberius_gh" -> play(SoundEvents.WOLF_HOWL, 1, .7F);
            case "eskartos1" -> play(SoundEvents.CROSSBOW_LOADING_END, .8F, 1);
            default -> { }
        }
    }

    private static void sound(Minecraft mc, Vec3 at, SoundEvent sound, float pitch, float volume) {
        mc.level.playLocalSound(at.x, at.y, at.z, sound, net.minecraft.sounds.SoundSource.HOSTILE, volume * 3, pitch, false);
    }

    /** A crystal that vanishes while we stand near enough to know it did was broken, not just forgotten. */
    private static void watchCrystals(Minecraft mc) {
        var gone = crystals.values().stream().filter(c -> c.isRemoved() && mc.player.distanceToSqr(c.getX(), mc.player.getY(), c.getZ()) < 110 * 110).toList();
        crystals.values().removeIf(EndCrystal::isRemoved);
        for (var entity : mc.level.entitiesForRendering())
            if (entity instanceof EndCrystal crystal && Math.abs(crystal.getX()) + Math.abs(crystal.getZ()) > 16) crystals.put(crystal.getId(), crystal);
        if (gone.isEmpty() || dragon == null) return;
        crystalsDown += gone.size();
        banner = 60;
        play(SoundEvents.BEACON_DEACTIVATE, .6F, .9F);
    }

    // ---- camera

    private static Shot look(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        return new Shot(from, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    private static Vec3 around(Vec3 centre, double angle, double radius, double up) {
        return centre.add(Math.cos(angle) * radius, up, Math.sin(angle) * radius);
    }

    /** How far in front of the perch and above it the face sits. */
    private static final double HEAD_AHEAD = 6.2, HEAD_UP = 2.6;

    private static float ease(float t) { t = Mth.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

    /** A camera that stops short of any wall between it and what it films. */
    private static Shot seen(Minecraft mc, Vec3 from, Vec3 to) {
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(to, from, net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS)
            from = hit.getLocation().add(to.subtract(from).normalize().scale(.3));
        return look(from, to);
    }

    /** Null when the camera is the player\'s own. */
    public static Shot shot(float partial) {
        var mc = Minecraft.getInstance();
        if (scene == Scene.NONE || mc.player == null) return null;
        float t = age + partial;
        if (scene == Scene.DEATH) {
            Vec3 body = dragon != null && !dragon.isRemoved() ? dragon.getPosition(partial) : fell;
            float r = ease(t / DEATH);
            return look(around(body, .8 + r * 2.6, 26 - 8 * r, 8 - 5 * r), body.add(0, 2, 0));
        }
        head(t);
        Vec3 perch = DragonActors.perch;
        var cast = DragonActors.cast;
        float lift = DragonActors.headLift;
        Vec3 ahead = DragonActors.forward, side = DragonActors.across;
        // The dragon's own front and flank: it looks back at the platform.
        Vec3 front = ahead.scale(-1), flank = side.scale(-1);
        double turn = Math.toRadians(DragonActors.headTurn);
        Vec3 face = perch.add(front.scale(Math.cos(turn) * HEAD_AHEAD)).add(flank.scale(Math.sin(turn) * HEAD_AHEAD))
                .add(0, HEAD_UP + (lift - .65) * (lift < .65 ? 2.6 : 4.5), 0);
        if (t < ARRIVE) {
            // Very close and very slow: one eye, drawing back until both and the whole head are there.
            float r = ease((t - 70) / (ARRIVE - 70)), creep = t / ARRIVE;
            Vec3 from = face.add(front.scale(3.2 + 4.2 * r - .5 * creep)).add(flank.scale(1.9 - 1.9 * r + .3 * creep)).add(0, .25 + .35 * r, 0);
            return look(from, face.add(flank.scale(.75 * (1 - r))).add(0, .1, 0));
        }
        if (t < GLANCE) { // from behind them as they land, the thing waiting far ahead
            float r = ease((t - ARRIVE) / (GLANCE - ARRIVE));
            return seen(mc, DragonActors.spot(-6.5 + 1.5 * r, 3 - 2.2 * r, 3.1 - .8 * r), DragonActors.spot(1.5, 0, 1.1));
        }
        if (t < WAKE) { // faces, drifting from one side of the platform to the other
            float r = ease((t - GLANCE) / (WAKE - GLANCE));
            return seen(mc, DragonActors.spot(4.8 - .8 * r, 2.6 - 5.2 * r, 1.9), DragonActors.spot(0, .7 - 1.4 * r, 1.25));
        }
        if (t < ROAR) { // back to it: the head comes up
            float r = ease((t - WAKE) / (ROAR - WAKE));
            return look(face.add(front.scale(8 - 2 * r)).add(flank.scale(-5 + 1.5 * r)).add(0, -1.4, 0), face.add(0, -.2, 0));
        }
        if (t < CARDS) {
            float shake = Math.max(0, 1 - (t - ROAR) / 45F);
            Vec3 jitter = new Vec3(Math.sin(t * 2.9) * .35 * shake, Math.cos(t * 3.7) * .3 * shake, Math.sin(t * 4.3) * .3 * shake);
            if (t < ROAR + 36) { // the roar, from below it
                float r = ease((t - ROAR) / 36);
                return look(face.add(front.scale(9 + 7 * r)).add(flank.scale(4)).add(0, -3, 0).add(jitter), face.add(0, -.5, 0));
            }
            float r = ease((t - ROAR - 36) / (CARDS - ROAR - 36)); // and what it does to them
            return seen(mc, DragonActors.spot(4.2 + 1.8 * r, -1.2, 1.2 + 1.2 * r).add(jitter), DragonActors.spot(-.5, 0, 1.2));
        }
        if (t < cardsEnd() && !cast.isEmpty()) {
            int i = Mth.clamp((int) (t - CARDS) / CARD, 0, cast.size() - 1);
            float within = (t - CARDS) % CARD / CARD;
            var who = cast.get(i);
            Vec3 eyes = new Vec3(Mth.lerp(partial, who.xo, who.getX()), DragonActors.floor.y + 1.5, Mth.lerp(partial, who.zo, who.getZ()));
            // Set a little to one side, so the name has room beside the face.
            float whip = 1 - ease((t - CARDS) % CARD / 7);
            Vec3 aside = side.scale(.75);
            return look(eyes.add(ahead.scale(3.3 - .4 * within)).add(aside).add(side.scale(2.2 * whip)).add(0, -.1, 0),
                    eyes.add(aside).add(side.scale(.6 * whip)).add(0, -.45, 0));
        }
        float since = t - cardsEnd();
        if (since < AFTER) { // behind them, rising, as each turns to the fight
            float r = ease(since / AFTER);
            return seen(mc, DragonActors.spot(-4.5 - 1.5 * r, 2.4 - 2 * r, 1.8 + 6 * r), DragonActors.spot(1, 0, 1.2));
        }
        // The switch back: three jumps down out of the sky onto your own head.
        int step = Mth.clamp((int) ((since - AFTER) * 3 / SWITCH), 0, 2);
        float[] height = {70, 26, 8};
        Vec3 head = mc.player.getEyePosition(partial);
        for (var a2 : cast)
            if (a2.name.equalsIgnoreCase(mc.player.getGameProfile().getName())) head = a2.position().add(0, 1.6, 0);
        return look(head.add(.01, height[step] - (since - AFTER) % (SWITCH / 3F) * height[step] * .012, 0), head);
    }

    // ---- what is drawn over it

    @SubscribeEvent public static void input(MovementInputUpdateEvent e) {
        if (scene == Scene.NONE) return;
        var in = e.getInput();
        if (in.jumping) scene = Scene.NONE;
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if (scene == Scene.NONE) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    @SubscribeEvent public static void hand(RenderHandEvent e) { if (scene != Scene.NONE) e.setCanceled(true); }

    @SubscribeEvent public static void vanillaHud(RenderGuiOverlayEvent.Pre e) { if (scene != Scene.NONE) e.setCanceled(true); }

    @SubscribeEvent public static void stage(RenderLevelStageEvent e) {
        if (scene == Scene.ENTRANCE && e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES)
            DragonActors.draw(e.getPoseStack(), e.getCamera().getPosition(), e.getPartialTick(),
                    age >= CARDS && age < cardsEnd() ? Math.min((age - CARDS) / CARD, DragonActors.cast.size() - 1) : -1);
    }

    /** A long lens for the eyes and the faces. */
    @SubscribeEvent public static void lens(ViewportEvent.ComputeFov e) {
        if (scene != Scene.ENTRANCE) return;
        float t = age + (float) e.getPartialTick();
        if (t < ARRIVE) e.setFOV(28 + 22 * ease((t - 70) / (ARRIVE - 70)));
        else if (t >= GLANCE && t < WAKE) e.setFOV(38);
        else if (t >= ROAR && t < ROAR + 36) e.setFOV(80 - 10 * ease((t - ROAR) / 36));
        else if (t >= ROAR && t < CARDS) e.setFOV(52);
        else if (t >= CARDS && t < cardsEnd()) e.setFOV(52 + 24 * (1 - ease((t - CARDS) % CARD / 6)));
        else e.setFOV(60);
    }

    @SubscribeEvent public static void nameTags(net.minecraftforge.client.event.RenderNameTagEvent e) {
        if (e.getEntity() instanceof DragonActors.Actor) e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    private static void text(GuiGraphics g, String text, float x, float y, float scale, int colour, float alpha, boolean centred) {
        if (alpha <= .03F) return;
        var font = Minecraft.getInstance().font;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        g.drawString(font, text, centred ? -font.width(text) / 2 : 0, 0, (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | colour, true);
        pose.popPose();
    }

    private static int argb(float alpha, int colour) { return (int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | colour; }

    @SubscribeEvent public static void draw(RenderGuiEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float unit = h / 260F, partial = e.getPartialTick();
        if (fault > 0 || half > 0) {
            var noise = new java.util.Random(age + fightAge + System.currentTimeMillis() / 50);
            float hard = half > 0 ? .4F : .22F;
            Glitch.tear(g, w, h, hard, noise);
            // Blocks of dead signal over the torn picture, and a wash of colour that comes and goes.
            for (int i = 0; i < (int) (10 * hard); i++) {
                int x = noise.nextInt(w), y = noise.nextInt(h), wide = 12 + noise.nextInt(w / 3), tall = 1 + noise.nextInt(9);
                g.fill(x, y, x + wide, y + tall, new int[]{0xD0000000, 0x90C040FF, 0x80FF2050, 0x8020E0FF}[noise.nextInt(4)]);
            }
            if (noise.nextInt(3) == 0) g.fill(0, 0, w, h, argb(.12F * hard, 0x6010A0));
        }
        if (scene != Scene.NONE) {
            float t = age + partial;
            int bar = (int) (h * .12F * ease(t / 12));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            if (scene != Scene.ENTRANCE || t < CARDS) text(g, I18n.get("witherrequiem.cinema.skip"), w - 70 * unit, h - bar / 2F - 3 * unit, .7F * unit, 0x9A9A9A, 1, false);
            if (scene == Scene.ENTRANCE) {
                // Eyelids: black that parts slowly, blinks once, and parts again.
                float shut = t < 70 ? 1 - ease((t - 22) / 40) : Math.max(0, 1 - Math.abs(t - 128) / 7);
                if (shut > 0) {
                    int lid = (int) (h * .5F * shut) + 1;
                    g.fill(0, 0, w, lid, 0xFF000000);
                    g.fill(0, h - lid, w, h, 0xFF000000);
                }
                if (t < ARRIVE + 80) DragonScene.render(g, w, h);
                if (t >= ROAR && t < ROAR + 14) g.fill(0, 0, w, h, argb(.75F * (1 - (t - ROAR) / 14), 0xB060FF));
                if (t >= ROAR + 14 && t < CARDS) {
                    float a = ease((t - ROAR - 14) / 8) * ease((CARDS - t) / 8), pop = 1 + .6F * (1 - ease((t - ROAR - 14) / 6));
                    text(g, I18n.get("witherrequiem.cinema.title" + (DragonActors.cast.size() == 1 ? ".solo" : DragonActors.cast.size() == 2 ? ".duo" : "")), w / 2F, h * .17F, 3 * unit * pop, 0xFFFFFF, a, true);
                    text(g, I18n.get("witherrequiem.cinema.place"), w / 2F, h * .17F + 30 * unit, unit, 0xCAA0FF, a, true);
                }
                if (t >= CARDS && t < cardsEnd() && !DragonActors.cast.isEmpty()) {
                    int i = Mth.clamp((int) (t - CARDS) / CARD, 0, DragonActors.cast.size() - 1);
                    card(g, DragonActors.cast.get(i).name, (t - CARDS) % CARD, w, h);
                } else if (t >= cardsEnd() + AFTER && (t - cardsEnd() - AFTER) % (SWITCH / 3F) < 3) {
                    g.fill(0, 0, w, h, 0x80FFFFFF);
                }
            }
            return;
        }
        if (mc.level.dimension() != Level.END) return;
        if (banner > 0 && !mc.options.hideGui && !mc.player.isSpectator() && !DragonActors.animal(mc.player)) crystalCount(g, mc, w, h, partial);
        if (passed > 0) {
            float a = ease((PASSED - passed + partial) / 10) * ease((passed - partial) / 20);
            text(g, I18n.get("witherrequiem.cinema.passed"), w / 2F, h * .28F, 1.6F * unit, 0xE4C8FF, a, true);
            text(g, I18n.get("witherrequiem.cinema.stats", fightAge / 1200, String.format("%02d", fightAge / 20 % 60), crystalsDown), w / 2F, h * .28F + 18 * unit, .8F * unit, 0xAAAAAA, a, true);
        }
    }

    /** How many crystals are left, just over the hotbar and clear of every heart, armour and bubble. */
    private static void crystalCount(GuiGraphics g, Minecraft mc, int w, int h, float partial) {
        float a = ease((60 - banner + partial) / 5) * ease((banner - partial) / 10);
        if (a <= .05F) return;
        var gui = (net.minecraftforge.client.gui.overlay.ForgeGui) mc.gui;
        int left = crystals.size(), y = h - Math.max(62, Math.max(gui.leftHeight, gui.rightHeight) + 6) - 12;
        String words = I18n.get("witherrequiem.cinema.crystals_left" + (left == 1 ? ".one" : ""), left);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.drawString(mc.font, words, (w - mc.font.width(words)) / 2, y, (int) (a * 255) << 24 | 0xF2D8FF, true);
    }

    /** A crew card is the name alone: the title drawn for each of them. */
    private static void card(GuiGraphics g, String name, float t, int w, int h) {
        float unit = h / 260F;
        var art = new net.minecraft.resources.ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/names/" + name.toLowerCase(java.util.Locale.ROOT) + ".png");
        int wide = (int) (w * .5F), tall = wide / 4;
        float pop = 1 + 1.4F * (1 - ease((t - 3) / 5));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(w * .05F + wide / 2F, h * .68F, 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-3));
        pose.scale(pop, pop, 1);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1, 1, 1, ease((t - 2) / 3));
        if (Minecraft.getInstance().getResourceManager().getResource(art).isPresent())
            g.blit(art, -wide / 2, -tall / 2, wide, tall, 0, 0, 1024, 256, 1024, 256);
        else
            text(g, name, 0, -5 * unit, 2.6F * unit, 0xFFFFFF, 1, true);
        g.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    private DragonCinema() {}
}
