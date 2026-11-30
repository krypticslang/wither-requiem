package com.witherrequiem.death;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

/** Stage B/C of the pipeline: turns a {@link DamageSource} into a {@link DeathInfo}. */
public final class DeathInfoFactory {
    private static final Set<ResourceLocation> WITHER_ENTITIES = Set.of(
            new ResourceLocation("minecraft", "wither"),
            new ResourceLocation("minecraft", "wither_skeleton"),
            new ResourceLocation("minecraft", "wither_skull"));

    private DeathInfoFactory() {}

    public static DeathInfo create(ServerPlayer victim, DamageSource source) {
        Entity killer = source.getEntity();
        if (killer == victim) killer = null; // self-inflicted: no attacker
        Entity direct = source.getDirectEntity();

        ResourceLocation killerType = killer != null ? ForgeRegistries.ENTITY_TYPES.getKey(killer.getType()) : null;
        ResourceLocation directType = direct != null ? ForgeRegistries.ENTITY_TYPES.getKey(direct.getType()) : null;
        String causeKey = source.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("minecraft:generic");

        boolean killerIsPlayer = killer instanceof Player;
        DeathCategory category = classify(source, killer, killerType, directType, killerIsPlayer);

        Component weapon = null;
        if (killer instanceof LivingEntity living) {
            ItemStack held = living.getMainHandItem();
            if (!held.isEmpty()) weapon = held.getDisplayName();
        }

        Component vanilla = victim.getCombatTracker().getDeathMessage();
        Component killerName = killer != null ? killer.getDisplayName() : null;
        return new DeathInfo(victim.getUUID(), victim.getGameProfile().getName(), causeKey, category,
                killerType, killerName, killerIsPlayer, weapon, vanilla, victim.getScore());
    }

    private static DeathCategory classify(DamageSource src, Entity killer, ResourceLocation killerType,
                                          ResourceLocation directType, boolean killerIsPlayer) {
        if (isWitherStormMod(killerType) || isWitherStormMod(directType)
                || src.typeHolder().unwrapKey().map(k -> "witherstormmod".equals(k.location().getNamespace())).orElse(false)
                || src.is(DamageTypes.WITHER) || src.is(DamageTypes.WITHER_SKULL)
                || (killerType != null && WITHER_ENTITIES.contains(killerType))
                || (directType != null && WITHER_ENTITIES.contains(directType))) {
            return DeathCategory.WITHER;
        }
        if (killerIsPlayer) return DeathCategory.PLAYER;
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return DeathCategory.EXPLOSION;
        if (killer != null) return DeathCategory.MOB;
        if (src.is(DamageTypes.FELL_OUT_OF_WORLD)) return DeathCategory.VOID;
        if (src.is(DamageTypes.LAVA)) return DeathCategory.LAVA;
        if (src.is(DamageTypeTags.IS_FIRE)) return DeathCategory.FIRE;
        if (src.is(DamageTypeTags.IS_FALL)) return DeathCategory.FALL;
        if (src.is(DamageTypeTags.IS_DROWNING)) return DeathCategory.DROWNING;
        if (src.is(DamageTypes.STARVE)) return DeathCategory.STARVATION;
        if (src.is(DamageTypeTags.IS_FREEZING)) return DeathCategory.FREEZING;
        if (src.is(DamageTypeTags.IS_LIGHTNING)) return DeathCategory.LIGHTNING;
        if (src.is(DamageTypes.MAGIC) || src.is(DamageTypes.INDIRECT_MAGIC)) return DeathCategory.MAGIC;
        return DeathCategory.OTHER;
    }

    /** Anything from Cracker's Wither Storm Mod (Wither Storm, tentacles, sickened mobs, formidibomb...) counts as Wither. */
    private static boolean isWitherStormMod(ResourceLocation id) {
        return id != null && "witherstormmod".equals(id.getNamespace());
    }

    /** Display name of an entity type (used by test commands). */
    public static Component typeName(EntityType<?> type) {
        return type.getDescription();
    }
}
