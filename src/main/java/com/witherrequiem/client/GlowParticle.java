package com.witherrequiem.client;

import com.witherrequiem.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A small pixel particle that glows (full brightness whatever the light), plays its frames over its life and fades in and out. */
public final class GlowParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float baseSize;

    private GlowParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites,
                         float size, int life, float gravity, float rise, float drag) {
        super(level, x, y, z, vx, vy, vz);
        this.sprites = sprites; this.baseSize = size; this.quadSize = size;
        this.xd = vx; this.yd = vy + rise; this.zd = vz;
        this.lifetime = life + random.nextInt(life / 3 + 1);
        this.gravity = gravity; this.friction = drag; this.hasPhysics = false;
        setSpriteFromAge(sprites);
    }
    @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    @Override protected int getLightColor(float partial) { return 0xF000F0; }
    @Override public void tick() {
        super.tick();
        setSpriteFromAge(sprites);
        float life = age / (float)lifetime;
        this.alpha = Math.min(1F, age / 3F) * (life < .55F ? 1F : (1F - life) / .45F);
    }
    @Override public float getQuadSize(float partial) {
        float life = Math.min(1F, (age + partial) / lifetime);
        return baseSize * (.8F + .35F * Math.min(1F, life * 3F)) * (life > .7F ? 1F - (life - .7F) * .8F : 1F);
    }

    private record Factory(SpriteSet sprites, float size, int life, float gravity, float rise, float drag) implements ParticleProvider<SimpleParticleType> {
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new GlowParticle(level, x, y, z, vx, vy, vz, sprites, size, life, gravity, rise, drag);
        }
    }

    @Mod.EventBusSubscriber(modid = "witherrequiem", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent public static void register(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(ModParticles.TOXIN_SPORE.get(), s -> new Factory(s, .12F, 26, 0F, .02F, .96F));
            e.registerSpriteSet(ModParticles.TOXIN_DRIP.get(), s -> new Factory(s, .09F, 22, .45F, 0F, .98F));
            e.registerSpriteSet(ModParticles.TOXIN_BURST.get(), s -> new Factory(s, .30F, 18, 0F, .01F, .88F));
            e.registerSpriteSet(ModParticles.SHIELD_SPARK.get(), s -> new Factory(s, .10F, 16, .1F, .01F, .9F));
            e.registerSpriteSet(ModParticles.SPIRIT_WISP.get(), s -> new Factory(s, .16F, 26, 0F, .03F, .95F));
            e.registerSpriteSet(ModParticles.DECOY_PUFF.get(), s -> new Factory(s, .30F, 22, 0F, .01F, .9F));
        }
    }
}
