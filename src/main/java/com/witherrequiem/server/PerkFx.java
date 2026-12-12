package com.witherrequiem.server;

import net.minecraft.core.particles.DustParticleOptions;
import com.witherrequiem.ModParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Small, quiet sounds and particles for the ghost abilities. Everything here runs on the server, so every player sees and hears it. */
public final class PerkFx {
    private static final DustParticleOptions ORANGE = new DustParticleOptions(new Vector3f(1F, .68F, .24F), 1F);
    private static final DustParticleOptions DEEP_PURPLE = new DustParticleOptions(new Vector3f(.52F, .30F, .74F), 1.3F);
    private static final DustParticleOptions PURPLE = new DustParticleOptions(new Vector3f(.80F, .60F, .94F), 1F);
    private static final DustParticleOptions BLUE = new DustParticleOptions(new Vector3f(.66F, .74F, .96F), 1F);
    private static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(.58F, .92F, .40F), 1.1F);
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1F, .32F, .25F), .8F);

    private PerkFx() {}

    private static void sound(ServerLevel level, Vec3 at, SoundEvent event, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, event, SoundSource.PLAYERS, volume, pitch);
    }
    private static void ring(ServerLevel level, DustParticleOptions dust, Vec3 c, double radius, int points, double y) {
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            level.sendParticles(dust, c.x + radius * Math.cos(a), y, c.z + radius * Math.sin(a), 1, 0, 0, 0, 0);
        }
    }

    private static void burst(ServerLevel level, ParticleOptions type, Vec3 at, int count, double dx, double dy, double dz, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, dx, dy, dz, speed);
    }
    /** Dead Hard: a soft armour sound, orange sparks rising in rings and a small fountain. */
    public static void shield(Entity target) {
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 at = target.position();
        sound(level, at, SoundEvents.ARMOR_EQUIP_IRON, .5F, 1.2F);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, .3F, 1.5F);
        var spark = ModParticles.SHIELD_SPARK.get();
        for (int i = 0; i < 3; i++) for (int k = 0; k < 10; k++) {
            double a = 2 * Math.PI * k / 10, r = target.getBbWidth() * .8;
            level.sendParticles(spark, at.x + r * Math.cos(a), at.y + .15 + i * .6, at.z + r * Math.sin(a), 0, 0, .06, 0, 1);
        }
        burst(level, spark, at.add(0, target.getBbHeight() * .5, 0), 12, .25, .5, .25, .06);
    }
    /** The decoy: a faint blink and a blue puff. */
    public static void decoy(Entity target) {
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 at = target.position().add(0, target.getBbHeight() * .5, 0);
        sound(level, at, SoundEvents.ENDERMAN_TELEPORT, .25F, 1.7F);
        burst(level, ModParticles.DECOY_PUFF.get(), at, 10, .3, .55, .3, .02);
    }
    /** A ghost slips into an animal (in = true) or out of it. Purple wisps only. */
    public static void possession(Entity body, boolean in) {
        if (!(body.level() instanceof ServerLevel level)) return;
        Vec3 at = body.position().add(0, body.getBbHeight() * .5, 0);
        sound(level, at, SoundEvents.SOUL_ESCAPE, .45F, in ? .9F : 1.25F);
        double w = body.getBbWidth() * .45, h = body.getBbHeight() * .45;
        burst(level, ModParticles.SPIRIT_WISP.get(), at, 18, w, h, w, .03);
        burst(level, PURPLE, at, 8, w, h, w, .02);
    }
    /** The decoy fades into a little cloud of smoke. */
    public static void decoyGone(Entity decoy) {
        if (!(decoy.level() instanceof ServerLevel level)) return;
        Vec3 at = decoy.position().add(0, decoy.getBbHeight() * .5, 0);
        burst(level, ModParticles.DECOY_PUFF.get(), at, 16, .35, .6, .35, .03);
        burst(level, ParticleTypes.CLOUD, at, 6, .25, .45, .25, .02);
        sound(level, at, SoundEvents.FIRE_EXTINGUISH, .35F, 1.5F);
    }
    /** The toxin leaves the ghost's hands. */
    public static void toxinLaunch(Entity ghost) {
        if (ghost.level() instanceof ServerLevel level) sound(level, ghost.getEyePosition(), SoundEvents.SLIME_JUMP, .35F, 1.3F);
    }
    /** Where the toxin lands: a ring that shows the real splash radius. */
    public static void toxinRange(ServerLevel level, Vec3 centre, int radius) {
        var spore = ModParticles.TOXIN_SPORE.get();
        for (int i = 0; i < radius * 8; i++) {
            double a = 2 * Math.PI * i / (radius * 8);
            level.sendParticles(spore, centre.x + radius * Math.cos(a), centre.y + .15, centre.z + radius * Math.sin(a), 0, 0, .05, 0, 1);
        }
    }
    /** A primed creeper body: a red ring with the real blast radius, repeated while the fuse burns. */
    public static void fuse(ServerLevel level, Vec3 feet, float power, int ticksLeft) {
        if (ticksLeft % 3 != 0) return;
        ring(level, RED, feet, power, (int)(power * 8), feet.y + .1);
    }
}
