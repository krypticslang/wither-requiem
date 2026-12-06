package com.witherrequiem.server;

import com.witherrequiem.MobPower;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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

final class PossessedPowers {
    static boolean use(Mob mob, MobPower power) {
        return switch (power) {
            case FUSE -> {
                Creeper creeper = (Creeper)mob;
                if (creeper.isIgnited()) yield false;
                creeper.ignite();
                yield true;
            }
            case TELEPORT -> teleport((EnderMan)mob);
            case FIREBALL -> fireball(mob);
            case RANGED -> ranged(mob);
            case NONE -> false;
        };
    }

    private static boolean teleport(EnderMan mob) {
        ServerLevel level = (ServerLevel)mob.level();
        Vec3 eye = mob.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(mob.getViewVector(1).scale(32)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        var pos = hit.getBlockPos();
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var top = level.getBlockState(pos).getCollisionShape(level, pos)
                .max(Direction.Axis.Y, .5, .5);
        if (!Double.isFinite(top) || !level.getFluidState(pos).isEmpty()) return false;
        var event = ForgeEventFactory.onEnderTeleport(mob, pos.getX() + .5, pos.getY() + top, pos.getZ() + .5);
        if (event.isCanceled()) return false;
        Vec3 from = mob.position(), to = new Vec3(event.getTargetX(), event.getTargetY(), event.getTargetZ());
        AABB box = mob.getBoundingBox().move(to.subtract(from));
        if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(to)) || !level.getWorldBorder().isWithinBounds(box)
                || !level.noCollision(mob, box) || level.containsAnyLiquid(box)) return false;
        mob.teleportTo(to.x, to.y, to.z);
        mob.fallDistance = 0;
        level.broadcastEntityEvent(mob, (byte)46);
        level.gameEvent(GameEvent.TELEPORT, from, GameEvent.Context.of(mob));
        level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, mob.getSoundSource(), 1, 1);
        mob.playSound(SoundEvents.ENDERMAN_TELEPORT, 1, 1);
        return true;
    }

    private static boolean fireball(Mob mob) {
        Vec3 look = mob.getViewVector(1);
        AbstractHurtingProjectile shot = mob instanceof Ghast ghast
                ? new LargeFireball(mob.level(), mob, look.x, look.y, look.z, ghast.getExplosionPower())
                : new SmallFireball(mob.level(), mob, look.x, look.y, look.z);
        shot.setPos(mob.getEyePosition().add(look.scale(.25)));
        if (!mob.level().addFreshEntity(shot)) return false;
        mob.playSound(mob instanceof Ghast ? SoundEvents.GHAST_SHOOT : SoundEvents.BLAZE_SHOOT, 1, 1);
        return true;
    }

    private static boolean ranged(Mob mob) {
        LivingEntity target = GhostPerks.aim(mob, 32);
        if (target == null || target instanceof Player || target == mob || SpiritCombat.hidden(target)) return false;
        if (!(mob instanceof CrossbowAttackMob crossbowMob)) {
            ((RangedAttackMob)mob).performRangedAttack(target, 1);
            return true;
        }

        // Crossbows ask the shooter for its current target even when the caller supplies one.
        LivingEntity previous = mob.getTarget();
        boolean usesBrain = mob instanceof AbstractPiglin;
        var memory = MemoryModuleType.ATTACK_TARGET;
        long previousExpiry = usesBrain ? mob.getBrain().getTimeUntilExpiry(memory) : 0;
        if (usesBrain) mob.getBrain().setMemory(memory, target);
        else mob.setTarget(target);
        try {
            if (crossbowMob.getTarget() != target) return false;
            ItemStack weapon = mob.getItemInHand(ProjectileUtil.getWeaponHoldingHand(mob, item -> item instanceof CrossbowItem));
            if (!(weapon.getItem() instanceof CrossbowItem crossbow)) return false;
            if (!CrossbowItem.isCharged(weapon)) crossbow.releaseUsing(weapon, mob.level(), mob, 0);
            if (!CrossbowItem.isCharged(weapon)) return false;
            crossbowMob.performRangedAttack(target, 1);
            CrossbowItem.setCharged(weapon, false);
            return true;
        } finally {
            if (!usesBrain) mob.setTarget(previous);
            else if (previous == null) mob.getBrain().eraseMemory(memory);
            else mob.getBrain().setMemoryWithExpiry(memory, previous, previousExpiry);
        }
    }

    private PossessedPowers() {}
}
