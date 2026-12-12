package com.witherrequiem.server;

import com.witherrequiem.MobPower;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;

/** Special abilities of the animal a ghost is inside. The ghost's body acts; the animal supplies the rules. */
final class PossessedPowers {
    static boolean use(ServerPlayer ghost, Mob shape, MobPower power) {
        return switch (power) {
            case TELEPORT -> teleport(ghost);
            case FIREBALL -> fireball(ghost, shape);
            case RANGED -> ranged(ghost, shape);
            case FUSE, DANCE, NONE -> false; // the creeper fuse is a timer owned by Possession
        };
    }

    /** Any other animal move comes from the morph engine, acting through the ghost's body. */
    static boolean ability(ServerPlayer ghost, Mob shape, tocraft.walkers.ability.ShapeAbility<net.minecraft.world.entity.LivingEntity> ability) {
        try {
            ability.onUse(ghost, shape, ghost.level());
            if (shape instanceof ZombifiedPiglin piglin) { // a zombified piglin's anger is a real battle rage; calming down mends it a little
                if (piglin.isAngry()) {
                    ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 400, 0));
                    ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 400, 0));
                } else ghost.heal(4);
            }
            return true;
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Animal move {} failed", ability.getId(), failure);
            return false;
        }
    }

    private static boolean teleport(ServerPlayer ghost) {
        ServerLevel level = ghost.serverLevel();
        Vec3 eye = ghost.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(ghost.getViewVector(1).scale(32)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ghost));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        var pos = hit.getBlockPos();
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var top = level.getBlockState(pos).getCollisionShape(level, pos)
                .max(Direction.Axis.Y, .5, .5);
        if (!Double.isFinite(top) || !level.getFluidState(pos).isEmpty()) return false;
        var event = ForgeEventFactory.onEnderTeleport(ghost, pos.getX() + .5, pos.getY() + top, pos.getZ() + .5);
        if (event.isCanceled()) return false;
        Vec3 from = ghost.position(), to = new Vec3(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        AABB box = ghost.getBoundingBox().move(to.subtract(from));
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(to)) || !level.getWorldBorder().isWithinBounds(box)
                || !level.noCollision(ghost, box) || level.containsAnyLiquid(box)) return false;
        ghost.teleportTo(to.x, to.y, to.z);
        ghost.fallDistance = 0;
        level.gameEvent(GameEvent.TELEPORT, from, GameEvent.Context.of(ghost));
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, ghost.getSoundSource(), 1, 1);
        level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, ghost.getSoundSource(), 1, 1);
        return true;
    }

    private static boolean fireball(ServerPlayer ghost, Mob shape) {
        Vec3 look = ghost.getViewVector(1);
        AbstractHurtingProjectile shot = shape instanceof Ghast big
                ? new LargeFireball(ghost.level(), ghost, look.x, look.y, look.z, big.getExplosionPower())
                : new SmallFireball(ghost.level(), ghost, look.x, look.y, look.z);
        shot.setPos(ghost.getEyePosition().add(look.scale(.25)));
        if (!ghost.level().addFreshEntity(shot)) return false;
        ghost.level().playSound(null, ghost.blockPosition(), shape instanceof Ghast ? SoundEvents.GHAST_SHOOT : SoundEvents.BLAZE_SHOOT,
                ghost.getSoundSource(), 1, 1);
        return true;
    }

    /** A bow, a crossbow or a trident in the animal's hand shoots where the ghost looks. It never needs a target and never uses ammo. */
    private static boolean shootHeld(ServerPlayer ghost, Mob shape) {
        ItemStack held = shape.getMainHandItem();
        Vec3 look = ghost.getViewVector(1), from = ghost.getEyePosition().add(look.scale(.3));
        AbstractArrow shot;
        if (held.getItem() instanceof TridentItem) {
            shot = new ThrownTrident(ghost.level(), ghost, held.copy());
            shot.shoot(look.x, look.y, look.z, 2.5F, 1);
            ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.TRIDENT_THROW, ghost.getSoundSource(), 1, 1);
        } else if (held.getItem() instanceof BowItem || held.getItem() instanceof CrossbowItem) {
            Arrow arrow = new Arrow(ghost.level(), ghost);
            if (shape instanceof Stray) arrow.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 600));
            if (shape instanceof WitherSkeleton) arrow.setSecondsOnFire(100);
            shot = arrow;
            shot.shoot(look.x, look.y, look.z, held.getItem() instanceof CrossbowItem ? 3.15F : 2.4F, 1);
            ghost.level().playSound(null, ghost.blockPosition(), held.getItem() instanceof CrossbowItem ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.SKELETON_SHOOT, ghost.getSoundSource(), 1, 1);
        } else return false;
        shot.setPos(from);
        shot.pickup = AbstractArrow.Pickup.DISALLOWED; // nothing to pick up: the animal keeps its weapon, nobody gains one
        return ghost.level().addFreshEntity(shot);
    }

    private static boolean ranged(ServerPlayer ghost, Mob shape) {
        if (shootHeld(ghost, shape)) return true;
        LivingEntity target = GhostPerks.aim(ghost, 32);
        if (target == null || target instanceof Player || SpiritCombat.hidden(target)) return false;
        if (!(shape instanceof CrossbowAttackMob crossbowMob)) {
            ((RangedAttackMob)shape).performRangedAttack(target, 1);
            return true;
        }

        // Crossbows ask the shooter for its current target even when the caller supplies one.
        LivingEntity previous = shape.getTarget();
        boolean usesBrain = shape instanceof AbstractPiglin;
        var memory = MemoryModuleType.ATTACK_TARGET;
        long previousExpiry = usesBrain ? shape.getBrain().getTimeUntilExpiry(memory) : 0;
        if (usesBrain) shape.getBrain().setMemory(memory, target);
        else shape.setTarget(target);
        try {
            if (crossbowMob.getTarget() != target) return false;
            ItemStack weapon = shape.getItemInHand(ProjectileUtil.getWeaponHoldingHand(shape, item -> item instanceof CrossbowItem));
            if (!(weapon.getItem() instanceof CrossbowItem crossbow)) return false;
            if (!CrossbowItem.isCharged(weapon)) crossbow.releaseUsing(weapon, shape.level(), shape, 0);
            if (!CrossbowItem.isCharged(weapon)) return false;
            crossbowMob.performRangedAttack(target, 1);
            CrossbowItem.setCharged(weapon, false);
            return true;
        } finally {
            if (!usesBrain) shape.setTarget(previous);
            else if (previous == null) shape.getBrain().eraseMemory(memory);
            else shape.getBrain().setMemoryWithExpiry(memory, previous, previousExpiry);
        }
    }

    private PossessedPowers() {}
}
