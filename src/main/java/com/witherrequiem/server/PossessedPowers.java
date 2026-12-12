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
            case FOX -> shape.getMainHandItem().isEmpty() && shape instanceof net.minecraft.world.entity.animal.Fox ? leap(ghost, .9) : PossessedLife.useMouth(ghost, shape);
            case POUNCE -> leap(ghost, 1.1);
            case BEAM -> beam(ghost);
            case WITCH -> witchThrow(ghost, shape);
            case CHARGE -> leap(ghost, 1.3);
            case PLAY_DEAD -> playDead(ghost);
            case INK -> ink(ghost);
            case TONGUE -> tongue(ghost);
            case ROLL -> leap(ghost, .8);
            case POPPY -> poppy(ghost, shape);
            case ROAR -> roar(ghost);
            case FUSE, DANCE, MILK, NONE -> false; // the creeper fuse is a timer owned by Possession
        };
    }

    /** Any other animal move comes from the morph engine, acting through the ghost's body. */
    static boolean ability(ServerPlayer ghost, Mob shape, tocraft.walkers.ability.ShapeAbility<net.minecraft.world.entity.LivingEntity> ability) {
        try {
            ability.onUse(ghost, shape, ghost.level());
            return true;
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Animal move {} failed", ability.getId(), failure);
            return false;
        }
    }

    /** An axolotl lies still and heals; whatever was after it loses interest. */
    private static boolean playDead(ServerPlayer ghost) {
        ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 200));
        ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 200, 5));
        for (Mob mob : ghost.level().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(16), m -> m.getTarget() == ghost)) mob.setTarget(null);
        return true;
    }
    /** A cloud of ink that blinds whatever creature swims or stands in it. */
    private static boolean ink(ServerPlayer ghost) {
        ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.SQUID_INK, ghost.getX(), ghost.getY() + .4, ghost.getZ(), 40, .5, .4, .5, .03);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.SQUID_SQUIRT, ghost.getSoundSource(), 1, 1);
        for (Mob mob : ghost.level().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(3), m -> m.getTarget() == ghost)) mob.setTarget(null);
        return true;
    }
    /** A frog's tongue takes a small slime or magma cube; with none in reach it makes its long jump. */
    private static boolean tongue(ServerPlayer ghost) {
        LivingEntity target = GhostPerks.aim(ghost, 5);
        if (!(target instanceof Slime slime && slime.getSize() == 1)) return leap(ghost, 1);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.FROG_TONGUE, ghost.getSoundSource(), 1, 1);
        if (slime instanceof MagmaCube) slime.spawnAtLocation(Items.PEARLESCENT_FROGLIGHT);
        slime.discard();
        ghost.heal(2);
        return true;
    }
    /** The golem holds out a poppy. */
    private static boolean poppy(ServerPlayer ghost, Mob shape) {
        var level = ghost.serverLevel();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, ghost.getX(), ghost.getY() + ghost.getBbHeight(), ghost.getZ(), 3, .4, .2, .4, 0);
        level.playSound(null, ghost.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, ghost.getSoundSource(), .6F, 1.3F);
        return true;
    }
    /** The evoker's vexes: they only know the creature the evoker points at, and fade on their own. */
    static boolean vexes(ServerPlayer ghost) {
        LivingEntity target = GhostPerks.aim(ghost, 16);
        if (target == null || target instanceof Player || SpiritCombat.hidden(target)) return false;
        for (int i = 0; i < 3; i++) {
            Vex vex = EntityType.VEX.create(ghost.serverLevel());
            if (vex == null) return false;
            vex.moveTo(ghost.getX() + i - 1, ghost.getY() + 1.5, ghost.getZ(), ghost.getYRot(), 0);
            vex.finalizeSpawn(ghost.serverLevel(), ghost.serverLevel().getCurrentDifficultyAt(ghost.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
            vex.targetSelector.removeAllGoals(goal -> true); // never a survivor
            vex.setTarget(target);
            vex.setLimitedLife(20 * 20);
            vex.setDropChance(EquipmentSlot.MAINHAND, 0);
            ghost.serverLevel().addFreshEntity(vex);
        }
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, ghost.getSoundSource(), 1, 1);
        return true;
    }
    /** A parrot copies the call of a monster close by. */
    static boolean mimic(ServerPlayer ghost) {
        for (Mob mob : ghost.level().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(20), m -> m instanceof Enemy && m.isAlive()))
            if (net.minecraft.world.entity.animal.Parrot.imitateNearbyMobs(ghost.level(), ghost)) return true;
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.PARROT_AMBIENT, ghost.getSoundSource(), 1, 1);
        return false;
    }
    /** The illusioner's two spells: it fades from sight and blinds whoever it points at. */
    static boolean mirror(ServerPlayer ghost) {
        ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 200));
        LivingEntity target = GhostPerks.aim(ghost, 16);
        if (target != null && !(target instanceof Player)) target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.BLINDNESS, 200), ghost);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, ghost.getSoundSource(), 1, 1);
        return true;
    }

    private static boolean leap(ServerPlayer ghost, double force) {
        Vec3 look = ghost.getViewVector(1);
        ghost.setDeltaMovement(look.x * force, Math.max(.4, look.y * force), look.z * force);
        ghost.hurtMarked = true;
        ghost.fallDistance = 0;
        return true;
    }
    /** The goat's charge: a lunge that shoves whatever is in front. */
    static void ram(ServerPlayer ghost) {
        LivingEntity target = GhostPerks.aim(ghost, 5);
        leap(ghost, 1.3);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.GOAT_RAM_IMPACT, ghost.getSoundSource(), 1, 1);
        if (target == null || target instanceof Player || !target.hurt(ghost.damageSources().playerAttack(ghost), 3)) return;
        target.knockback(2.5, ghost.getX() - target.getX(), ghost.getZ() - target.getZ());
    }
    /** The guardian's beam, without the wind-up. */
    private static boolean beam(ServerPlayer ghost) {
        LivingEntity target = GhostPerks.aim(ghost, 24);
        if (target == null || target instanceof Player || SpiritCombat.hidden(target) || !target.hurt(ghost.damageSources().indirectMagic(ghost, ghost), 6)) return false;
        Vec3 from = ghost.getEyePosition(), to = target.getBoundingBox().getCenter();
        for (double step = .05; step < 1; step += .05) {
            Vec3 at = from.lerp(to, step);
            ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.GUARDIAN_ATTACK, ghost.getSoundSource(), 1, 1);
        return true;
    }
    /** What a witch carries: the four she throws and the four she drinks, any of them for either. */
    static final java.util.List<net.minecraft.world.item.alchemy.Potion> BOTTLES = java.util.List.of(
            net.minecraft.world.item.alchemy.Potions.POISON, net.minecraft.world.item.alchemy.Potions.SLOWNESS,
            net.minecraft.world.item.alchemy.Potions.WEAKNESS, net.minecraft.world.item.alchemy.Potions.HARMING,
            net.minecraft.world.item.alchemy.Potions.HEALING, net.minecraft.world.item.alchemy.Potions.FIRE_RESISTANCE,
            net.minecraft.world.item.alchemy.Potions.SWIFTNESS, net.minecraft.world.item.alchemy.Potions.WATER_BREATHING);
    static ItemStack bottle(int slot) {
        return net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), BOTTLES.get(slot));
    }
    /** She throws the bottle in her hand. */
    private static boolean witchThrow(ServerPlayer ghost, Mob shape) {
        ThrownPotion thrown = new ThrownPotion(ghost.level(), ghost);
        thrown.setItem(ghost.getMainHandItem().is(Items.SPLASH_POTION) ? ghost.getMainHandItem().copy() : bottle(0));
        thrown.shootFromRotation(ghost, ghost.getXRot() - 10, ghost.getYRot(), 0, .9F, 4);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.WITCH_THROW, ghost.getSoundSource(), 1, 1);
        return ghost.level().addFreshEntity(thrown);
    }
    /** The ravager's roar: everything around is hurt and thrown back. */
    private static boolean roar(ServerPlayer ghost) {
        for (LivingEntity victim : ghost.level().getEntitiesOfClass(LivingEntity.class, ghost.getBoundingBox().inflate(4),
                v -> v != ghost && v.isAlive() && !(v instanceof Player) && !(v instanceof Ravager) && !SpiritCombat.hidden(v))) {
            victim.hurt(ghost.damageSources().playerAttack(ghost), 6);
            double dx = victim.getX() - ghost.getX(), dz = victim.getZ() - ghost.getZ(), d = Math.max(dx * dx + dz * dz, .001);
            victim.push(dx / d * 4, .2, dz / d * 4);
            victim.hurtMarked = true;
        }
        ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, ghost.getX(), ghost.getY() + 1, ghost.getZ(), 30, 1.5, .5, 1.5, .05);
        ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.RAVAGER_ROAR, ghost.getSoundSource(), 1, 1);
        return true;
    }
    /** Or she drinks it. Returns the wait before the next sip. */
    static int drink(ServerPlayer ghost) {
        for (var effect : net.minecraft.world.item.alchemy.PotionUtils.getMobEffects(ghost.getMainHandItem())) {
            if (effect.getEffect().isInstantenous()) effect.getEffect().applyInstantenousEffect(ghost, ghost, ghost, effect.getAmplifier(), 1);
            else ghost.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect));
        }
        ghost.serverLevel().playSound(null, ghost.blockPosition(), SoundEvents.WITCH_DRINK, ghost.getSoundSource(), 1, 1);
        ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH, ghost.getX(), ghost.getY() + ghost.getBbHeight(), ghost.getZ(), 8, .3, .2, .3, 0);
        return 300;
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
        if (!(shape instanceof Ghast)) for (int i = -1; i <= 1; i += 2) { // a blaze volley is three
            Vec3 side = look.yRot(i * .12F);
            SmallFireball extra = new SmallFireball(ghost.level(), ghost, side.x, side.y, side.z);
            extra.setPos(ghost.getEyePosition().add(side.scale(.25)));
            ghost.level().addFreshEntity(extra);
        }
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
