package com.witherrequiem;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The ghost abilities' own particles. Their pictures and animation frames live in textures/particle. */
public final class ModParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, WitherRequiem.MOD_ID);
    public static final RegistryObject<SimpleParticleType> TOXIN_SPORE = PARTICLES.register("toxin_spore", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> TOXIN_DRIP = PARTICLES.register("toxin_drip", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> TOXIN_BURST = PARTICLES.register("toxin_burst", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SHIELD_SPARK = PARTICLES.register("shield_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SPIRIT_WISP = PARTICLES.register("spirit_wisp", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DECOY_PUFF = PARTICLES.register("decoy_puff", () -> new SimpleParticleType(false));
    private ModParticles() {}
    public static void register(IEventBus bus) { PARTICLES.register(bus); }
}
