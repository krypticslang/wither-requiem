package com.witherrequiem;

import com.witherrequiem.entity.SpectralDecoy;
import com.witherrequiem.entity.ToxinProjectile;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

public final class SpiritContent {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, WitherRequiem.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, WitherRequiem.MOD_ID);

    private static class Effect extends MobEffect {
        Effect(MobEffectCategory category, int color) { super(category, color); }
    }
    public static final RegistryObject<MobEffect> FORTIFIED = EFFECTS.register("fortified", () -> new Effect(MobEffectCategory.BENEFICIAL, 0xFF9F36));
    public static final RegistryObject<MobEffect> HEAVY = EFFECTS.register("heavy_steps", () -> new Effect(MobEffectCategory.HARMFUL, 0x837690)
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, "36423008-167d-4dc8-af11-ed7a42275a98", -0.5, AttributeModifier.Operation.MULTIPLY_TOTAL));
    public static final RegistryObject<MobEffect> FORCE = EFFECTS.register("force_targeting", () -> new Effect(MobEffectCategory.HARMFUL, 0xD778BB));
    public static final RegistryObject<MobEffect> HIDDEN = EFFECTS.register("no_target", () -> new Effect(MobEffectCategory.BENEFICIAL, 0x9BA5E5));
    public static final RegistryObject<MobEffect> NEURAL = EFFECTS.register("neuralized", () -> new Effect(MobEffectCategory.HARMFUL, 0x70E453));
    public static final RegistryObject<EntityType<SpectralDecoy>> DECOY = ENTITIES.register("spectral_decoy", () ->
            EntityType.Builder.<SpectralDecoy>of(SpectralDecoy::new, MobCategory.MISC).sized(.6F, 1.8F).clientTrackingRange(10).noSave().build("witherrequiem:spectral_decoy"));
    public static final RegistryObject<EntityType<com.witherrequiem.entity.Mango>> MANGO = ENTITIES.register("mango", () ->
            EntityType.Builder.<com.witherrequiem.entity.Mango>of(com.witherrequiem.entity.Mango::new, MobCategory.MISC).sized(.5F, .9F).clientTrackingRange(10).updateInterval(1).fireImmune().build("witherrequiem:mango"));
    public static final RegistryObject<EntityType<ToxinProjectile>> TOXIN = ENTITIES.register("toxin", () ->
            EntityType.Builder.<ToxinProjectile>of(ToxinProjectile::new, MobCategory.MISC).sized(.25F, .25F).clientTrackingRange(8).updateInterval(1).noSave().build("witherrequiem:toxin"));

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(DECOY.get(), SpectralDecoy.attributes().build()));
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(MANGO.get(), net.minecraft.world.entity.animal.Parrot.createAttributes().build()));
    }
    private SpiritContent() {}
}
