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
    FUSE("fuse", 30), TELEPORT("teleport", 60), FIREBALL("fireball", 40), RANGED("ranged", 30), DANCE("dance", 10), MILK("milk", 1800), FOX("fox", 10), POUNCE("pounce", 60), BEAM("beam", 80), WITCH("throw_potion", 60), CHARGE("charge", 100), ROAR("roar", 200), PLAY_DEAD("play_dead", 400), INK("ink", 120), TONGUE("tongue", 40), ROLL("roll", 60), POPPY("poppy", 100), NONE("", 0);

    public final String id;
    public final int cooldown;
    MobPower(String id, int cooldown) { this.id = id; this.cooldown = cooldown; }

    public static MobPower of(Mob mob) {
        if (mob instanceof Creeper) return FUSE;
        if (mob instanceof net.minecraft.world.entity.animal.IronGolem) return POPPY;
        if (mob instanceof net.minecraft.world.entity.animal.Parrot) return DANCE;
        if (mob instanceof net.minecraft.world.entity.animal.goat.Goat
                || mob instanceof net.minecraft.world.entity.animal.Cow && !(mob instanceof net.minecraft.world.entity.animal.MushroomCow)) return MILK;
        if (mob instanceof EnderMan) return TELEPORT;
        if (mob instanceof Ghast || mob instanceof Blaze) return FIREBALL;
        if (mob instanceof Witch) return WITCH;
        if (mob instanceof net.minecraft.world.entity.animal.Fox) return FOX;
        if (mob instanceof Guardian) return BEAM;
        if (mob instanceof net.minecraft.world.entity.monster.hoglin.Hoglin || mob instanceof Zoglin) return CHARGE;
        if (mob instanceof Ravager) return ROAR;
        if (mob instanceof net.minecraft.world.entity.animal.allay.Allay) return FOX;
        if (mob instanceof net.minecraft.world.entity.animal.axolotl.Axolotl) return PLAY_DEAD;
        if (mob instanceof net.minecraft.world.entity.animal.Squid) return INK;
        if (mob instanceof net.minecraft.world.entity.animal.frog.Frog) return TONGUE;
        if (mob instanceof net.minecraft.world.entity.animal.Panda) return ROLL;
        if (mob instanceof Slime || mob instanceof net.minecraft.world.entity.animal.Dolphin
                || mob instanceof net.minecraft.world.entity.animal.camel.Camel) return POUNCE;
        if (mob instanceof net.minecraft.world.entity.animal.Wolf || mob instanceof Spider || mob instanceof Vex || mob instanceof Phantom
                || mob instanceof net.minecraft.world.entity.animal.Cat || mob instanceof net.minecraft.world.entity.animal.Ocelot) return POUNCE;
        if (mob instanceof net.minecraft.world.entity.animal.SnowGolem) return NONE; // their own moves fire where you look
        if (mob instanceof Drowned && !mob.isHolding(Items.TRIDENT)) return NONE;
        if (mob instanceof AbstractSkeleton && !mob.isHolding(stack -> stack.getItem() instanceof BowItem)) return NONE;
        if (mob instanceof CrossbowAttackMob && !mob.isHolding(stack -> stack.getItem() instanceof CrossbowItem)) return NONE;
        return mob instanceof RangedAttackMob ? RANGED : NONE;
    }

    /** The animal's own special move for the animals the powers above do not cover. Handing out items is not allowed. */
    public static ShapeAbility<LivingEntity> ability(Mob shape) {
        ShapeAbility<LivingEntity> ability = AbilityRegistry.get(shape);
        // "Get angry" does nothing for a possessed body: rage is the pack answering (see Possession.rally).
        if (ability instanceof tocraft.walkers.ability.impl.specific.AngerAbility<?>) return null;
        return ability instanceof GetItemAbility<?> ? null : ability;
    }

    /** What the HUD shows for this animal: a name key, the vanilla item that stands for the move, and an optional second move (sneak + use). */
    public record Info(String id, ItemStack icon, String secondary) {}
    private static Info info(String id, ItemStack icon) { return new Info(id, icon, null); }
    private static Info info(String id, Item icon) { return new Info(id, new ItemStack(icon), null); }
    private static ItemStack potion(Item base, net.minecraft.world.item.alchemy.Potion type) { return PotionUtils.setPotion(new ItemStack(base), type); }

    public static Info info(Mob shape) {
        MobPower power = of(shape);
        if (shape instanceof net.minecraft.world.entity.animal.IronGolem) return new Info("poppy", new ItemStack(Items.POPPY), null);
        if (shape instanceof net.minecraft.world.entity.animal.Parrot) return new Info("dance", new ItemStack(Items.JUKEBOX), "mimic");
        if (shape instanceof Illusioner) return new Info("shoot_arrow", new ItemStack(Items.BOW), "mirror");
        switch (power) {
            case FUSE: return info("fuse", Items.TNT);
            case DANCE: return info("dance", Items.JUKEBOX);
            case MILK: return shape instanceof net.minecraft.world.entity.animal.goat.Goat ? new Info("milk", new ItemStack(Items.MILK_BUCKET), "ram") : info("milk", Items.MILK_BUCKET);
            case FOX: return new Info("fox", shape.getMainHandItem().isEmpty() ? new ItemStack(Items.SWEET_BERRIES) : shape.getMainHandItem().copy(), "drop");
            case POUNCE: return info("pounce", Items.FEATHER);
            case CHARGE: return info("charge", Items.CRIMSON_FUNGUS);
            case PLAY_DEAD: return info("play_dead", Items.AXOLOTL_BUCKET);
            case INK: return info("ink", Items.INK_SAC);
            case TONGUE: return info("tongue", Items.SLIME_BALL);
            case ROLL: return info("roll", Items.BAMBOO);
            case ROAR: return info("roar", Items.GOAT_HORN);
            case BEAM: return info("beam", Items.PRISMARINE_CRYSTALS);
            case WITCH: return new Info("throw_potion", shape.getMainHandItem().is(Items.SPLASH_POTION) ? shape.getMainHandItem().copy()
                    : potion(Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.POISON), "heal");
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
        String second = shape instanceof Evoker ? "vex" : null;
        return new Info(id, new ItemStack(icon), second);
    }
}
