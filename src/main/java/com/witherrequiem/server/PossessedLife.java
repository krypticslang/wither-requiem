package com.witherrequiem.server;

import com.witherrequiem.mixin.AvoidGoalAccessor;
import com.witherrequiem.mixin.TargetGoalAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.item.ItemStack;
import tocraft.walkers.traits.TraitRegistry;
import tocraft.walkers.traits.impl.FlyingTrait;

/** What being that animal means beyond its moves: its life, its wings, its enemies and what it carries in its mouth. */
final class PossessedLife {
    /** The animal's real health (the morph engine stops at 40) and how little it is pushed around. */
    static void health(ServerPlayer ghost, Mob shape) {
        var max = ghost.getAttribute(Attributes.MAX_HEALTH);
        if (max != null) max.setBaseValue(shape.getMaxHealth());
        knockback(ghost, shape.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
    }

    static void knockback(ServerPlayer ghost, double resistance) {
        var attribute = ghost.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (attribute != null) attribute.setBaseValue(resistance);
    }

    /** Creatures that never walk stay in the air; the rest that can fly only start there. */
    static boolean alwaysFlies(Mob shape) {
        return shape instanceof FlyingMob || shape instanceof Vex || shape instanceof Bee || shape instanceof Bat || shape instanceof Allay;
    }
    static void takeOff(ServerPlayer ghost, Mob shape) {
        if (!alwaysFlies(shape) && !TraitRegistry.has(shape, FlyingTrait.ID)) return;
        var abilities = ghost.getAbilities();
        abilities.mayfly = true;
        abilities.flying = true;
        ghost.onUpdateAbilities();
    }

    /** Whoever hunts or flees this kind of animal in vanilla does the same with the ghost wearing it. */
    static void neighbours(ServerPlayer ghost, Mob shape, java.util.function.Consumer<Mob> hunts) {
        for (Mob mob : ghost.serverLevel().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(16, 6, 16), m -> m.isAlive() && !m.isNoAi() && !Possession.cursed(m)))
            if (preys(mob, shape) && mob.getTarget() == null) {
                var brain = mob.getBrain();
                if (brain.checkMemory(MemoryModuleType.ANGRY_AT, MemoryStatus.REGISTERED)) brain.setMemoryWithExpiry(MemoryModuleType.ANGRY_AT, ghost.getUUID(), 600);
                if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) brain.setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET, ghost, 200);
                hunts.accept(mob);
            }
        for (Mob mob : ghost.serverLevel().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(16, 6, 16),
                m -> m.isAlive() && !m.isNoAi() && m.getType() != shape.getType() && !Possession.cursed(m)
                        && !(m instanceof TamableAnimal pet && pet.isTame()))) {
            if (mob.getTarget() == null) for (var wrapped : mob.targetSelector.getAvailableGoals())
                if (wrapped.getGoal() instanceof NearestAttackableTargetGoal<?> goal) {
                    var seek = (TargetGoalAccessor)goal;
                    if (seek.witherrequiem$type().isInstance(shape) && seek.witherrequiem$conditions().test(mob, shape)) { hunts.accept(mob); break; }
                }
            if (mob instanceof PathfinderMob runner && mob.distanceToSqr(ghost) < 64) for (var wrapped : mob.goalSelector.getAvailableGoals())
                if (wrapped.getGoal() instanceof AvoidEntityGoal<?> goal && ((AvoidGoalAccessor)goal).witherrequiem$avoided() != net.minecraft.world.entity.player.Player.class
                        && ((AvoidGoalAccessor)goal).witherrequiem$avoided().isInstance(shape)) {
                    var away = DefaultRandomPos.getPosAway(runner, 14, 7, ghost.position());
                    if (away != null) runner.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
                    break;
                }
        }
    }

    /** Rivalries that live in a mob's brain instead of its goals, which the search above cannot read. */
    private static boolean preys(Mob hunter, Mob prey) {
        if (hunter.getType() == prey.getType()) return false;
        if (hunter instanceof AbstractPiglin) return prey instanceof Hoglin hoglin && !hoglin.isBaby() || prey instanceof WitherSkeleton || prey instanceof WitherBoss;
        if (hunter instanceof Zoglin) return !(prey instanceof Creeper);
        if (hunter instanceof Axolotl) return prey.getType().is(EntityTypeTags.AXOLOTL_HUNT_TARGETS) || prey.getType().is(EntityTypeTags.AXOLOTL_ALWAYS_HOSTILES);
        if (hunter instanceof Frog) return prey instanceof Slime slime && slime.getSize() == 1;
        return false;
    }

    // --- The fox carries one thing in its mouth, as in vanilla. ---
    /** Picks up what lies against the fox; true when the mouth changed. */
    static boolean grab(ServerPlayer ghost, Mob shape) {
        if (!(shape instanceof Fox || shape instanceof Allay) || !shape.getMainHandItem().isEmpty()) return false;
        for (ItemEntity item : ghost.serverLevel().getEntitiesOfClass(ItemEntity.class, ghost.getBoundingBox().inflate(.7, .3, .7), i -> i.isAlive() && !i.hasPickUpDelay())) {
            ItemStack stack = item.getItem().copy();
            shape.setItemSlot(EquipmentSlot.MAINHAND, stack.split(1));
            ghost.take(item, 1);
            if (stack.isEmpty()) item.discard(); else item.setItem(stack);
            ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.FOX_BITE, ghost.getSoundSource(), 1, 1);
            return true;
        }
        return false;
    }
    static boolean drop(ServerPlayer ghost, Mob shape) {
        ItemStack held = shape.getMainHandItem();
        if (held.isEmpty()) return false;
        var look = ghost.getViewVector(1);
        var item = new ItemEntity(ghost.level(), ghost.getX() + look.x * .6, ghost.getEyeY() - .2, ghost.getZ() + look.z * .6, held.copy());
        item.setDeltaMovement(look.scale(.3));
        item.setPickUpDelay(40);
        ghost.level().addFreshEntity(item);
        shape.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.FOX_SPIT, ghost.getSoundSource(), 1, 1);
        return true;
    }
    /** Eats what is in the mouth; anything that is not food is spat out. */
    static boolean useMouth(ServerPlayer ghost, Mob shape) {
        ItemStack held = shape.getMainHandItem();
        var food = held.getItem().getFoodProperties(held, ghost);
        if (held.isEmpty() || food == null) return drop(ghost, shape);
        ghost.heal(food.getNutrition());
        for (var effect : food.getEffects())
            if (ghost.getRandom().nextFloat() < effect.getSecond()) ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect.getFirst()));
        shape.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.FOX_EAT, ghost.getSoundSource(), 1, 1);
        return true;
    }
    /** What the animal holds now is what it walks away with. */
    static void rememberMouth(CompoundTag saved, Mob shape) {
        if (!(shape instanceof Fox || shape instanceof Allay)) return;
        var hands = new ListTag();
        hands.add(shape.getMainHandItem().save(new CompoundTag()));
        hands.add(shape.getOffhandItem().save(new CompoundTag()));
        saved.put("HandItems", hands);
    }
    private PossessedLife() {}
}
