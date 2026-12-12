package com.witherrequiem;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;
import tocraft.walkers.ability.AbilityRegistry;
import tocraft.walkers.ability.ShapeAbility;
import tocraft.walkers.ability.impl.generic.GetItemAbility;

public enum MobPower {
    FUSE("fuse", 30), TELEPORT("teleport", 60), FIREBALL("fireball", 40), RANGED("ranged", 30), DANCE("dance", 10), NONE("", 0);

    public final String id;
    public final int cooldown;
    MobPower(String id, int cooldown) { this.id = id; this.cooldown = cooldown; }

    public static MobPower of(Mob mob) {
        if (mob instanceof Creeper) return FUSE;
        if (mob instanceof net.minecraft.world.entity.animal.Parrot) return DANCE;
        if (mob instanceof EnderMan) return TELEPORT;
        if (mob instanceof Ghast || mob instanceof Blaze) return FIREBALL;
        if (mob instanceof Witch || mob instanceof net.minecraft.world.entity.animal.SnowGolem) return NONE; // their own moves fire where you look
        if (mob instanceof Drowned && !mob.isHolding(Items.TRIDENT)) return NONE;
        if (mob instanceof AbstractSkeleton && !mob.isHolding(stack -> stack.getItem() instanceof BowItem)) return NONE;
        if (mob instanceof CrossbowAttackMob && !mob.isHolding(stack -> stack.getItem() instanceof CrossbowItem)) return NONE;
        return mob instanceof RangedAttackMob ? RANGED : NONE;
    }

    /** The animal's own special move for the animals the powers above do not cover. Handing out items is not allowed. */
    public static ShapeAbility<LivingEntity> ability(Mob shape) {
        ShapeAbility<LivingEntity> ability = AbilityRegistry.get(shape);
        return ability instanceof GetItemAbility<?> ? null : ability;
    }

    /** What the HUD shows for this animal: a name key, the vanilla item that stands for the move, and an optional second move (sneak + use). */
    public record Info(String id, ItemStack icon, String secondary) {}
    private static Info info(String id, ItemStack icon) { return new Info(id, icon, null); }
    private static Info info(String id, Item icon) { return new Info(id, new ItemStack(icon), null); }
    private static ItemStack potion(Item base, net.minecraft.world.item.alchemy.Potion type) { return PotionUtils.setPotion(new ItemStack(base), type); }

    public static Info info(Mob shape) {
        MobPower power = of(shape);
        switch (power) {
            case FUSE: return info("fuse", Items.TNT);
            case DANCE: return info("dance", Items.JUKEBOX);
            case TELEPORT: return new Info("teleport", new ItemStack(Items.ENDER_PEARL), "hands");
            case FIREBALL: return shape instanceof Ghast ? info("fireball", Items.FIRE_CHARGE) : info("blaze_fire", Items.BLAZE_POWDER);
            case RANGED:
                if (shape instanceof Drowned) return info("throw_trident", Items.TRIDENT);
                if (shape instanceof Stray) return info("shoot_slow_arrow", potion(Items.TIPPED_ARROW, net.minecraft.world.item.alchemy.Potions.SLOWNESS));
                if (shape instanceof WitherSkeleton) return info("shoot_flame_arrow", Items.FLINT_AND_STEEL);
                if (shape instanceof AbstractSkeleton) return info("shoot_arrow", Items.BOW);
                if (shape instanceof CrossbowAttackMob) return info("shoot_crossbow", Items.CROSSBOW);
                return info("ranged", shape.getMainHandItem().isEmpty() ? new ItemStack(Items.BOW) : shape.getMainHandItem().copy());
            default: break;
        }
        ShapeAbility<LivingEntity> ability = ability(shape);
        if (ability == null) return null;
        String id = ability.getId().getPath();
        if (shape instanceof Witch) return new Info("throw_potion", potion(Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.POISON), "heal");
        Item icon = switch (id) {
            case "jump" -> shape instanceof net.minecraft.world.entity.animal.Rabbit ? Items.RABBIT_FOOT : Items.SADDLE;
            case "rabbit" -> Items.RABBIT_FOOT;
            case "raid" -> Items.GOAT_HORN;
            case "evoker" -> Items.TOTEM_OF_UNDYING;
            case "llama" -> Items.WHITE_CARPET;
            case "shulker" -> Items.SHULKER_SHELL;
            case "eat_grass", "sheep" -> Items.GRASS_BLOCK;
            case "chicken" -> Items.EGG;
            case "sniffer" -> Items.TORCHFLOWER_SEEDS;
            case "saturate" -> Items.MUSHROOM_STEW;
            case "turtle" -> Items.SCUTE;
            case "pufferfish" -> Items.PUFFERFISH;
            case "clear_effects" -> Items.MILK_BUCKET;
            case "random_teleportation" -> Items.ENDER_EYE;
            case "shoot_snowball" -> Items.SNOWBALL;
            case "anger" -> shape instanceof net.minecraft.world.entity.animal.Wolf ? Items.BONE
                    : shape instanceof net.minecraft.world.entity.animal.Bee ? Items.HONEY_BOTTLE
                    : shape instanceof ZombifiedPiglin ? Items.GOLDEN_SWORD : Items.RED_DYE;
            default -> ability.getIcon() == null ? Items.PAPER : ability.getIcon();
        };
        return info(id, icon);
    }
}
