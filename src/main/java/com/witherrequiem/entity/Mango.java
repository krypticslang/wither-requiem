package com.witherrequiem.entity;

import com.witherrequiem.server.MangoKeeper;
import com.witherrequiem.server.Storms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Mango, a friend's cockatiel come home. A parrot to look at, and nothing but company: it gives no help, drops nothing,
 * cannot be worn by a ghost and nothing can take it away.
 */
public class Mango extends Parrot {
    public static final int NOTHING = 0, FIRE_POTION = 1, GOLDEN_APPLE = 2, MILK = 3;
    private static final EntityDataAccessor<Boolean> PERCHED = SynchedEntityData.defineId(Mango.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ARMORED = SynchedEntityData.defineId(Mango.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> HOLDING = SynchedEntityData.defineId(Mango.class, EntityDataSerializers.BYTE);
    private int hopOff;
    private boolean diving;
    /** The treat he is about to have, how long he has been at it, and whether he already had his apple for this scare. */
    private int treat, treatTicks;
    private boolean fed;

    public Mango(EntityType<? extends Parrot> type, Level level) {
        super(type, level);
        // A parrot's own flight, except while he is arriving, on a shoulder or having a treat: then he moves by the rules below.
        moveControl = new FlyingMoveControl(this, 10, false) { @Override public void tick() { if (free()) super.tick(); } };
        setPersistenceRequired();
    }
    /** No name over him, not even one an older save or a name tag would give. */
    @Override public void setCustomName(Component name) {}
    private boolean free() { return isTame() && !perched() && treat == NOTHING && !diving; }
    @Override public boolean isPushedByFluid(net.minecraftforge.fluids.FluidType type) { return false; }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(PERCHED, false);
        entityData.define(ARMORED, false);
        entityData.define(HOLDING, (byte) NOTHING);
    }
    /** The goals of a vanilla parrot: float, sit when told, follow and wander. */
    @Override protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(2, new FollowOwnerGoal(this, 1, 5, 1, true) {
            @Override public boolean canUse() { return free() && super.canUse(); }
            @Override public boolean canContinueToUse() { return free() && super.canContinueToUse(); }
        });
        goalSelector.addGoal(3, new WaterAvoidingRandomFlyingGoal(this, 1) {
            @Override public boolean canUse() { return free() && !isOrderedToSit() && super.canUse(); }
        });
    }
    /** On the shoulder his wings stay folded, whatever the movement packets say about the ground. */
    @Override public boolean isFlying() { return !perched() && super.isFlying(); }

    public boolean perched() { return entityData.get(PERCHED); }
    public boolean armored() { return entityData.get(ARMORED); }
    public int holding() { return entityData.get(HOLDING); }

    // --- nothing hurts him, moves him or takes him ---
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isInvulnerableTo(DamageSource source) { return true; }
    @Override public void kill() {}
    @Override public boolean canBeSeenAsEnemy() { return false; }
    @Override public boolean canBeLeashed(Player player) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPickable() { return !perched(); }
    @Override public boolean canDrownInFluidType(net.minecraftforge.fluids.FluidType type) { return false; }
    @Override public void die(DamageSource source) {}
    @Override public void setHealth(float health) { super.setHealth(getMaxHealth()); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean startRiding(Entity vehicle, boolean force) { return false; }
    @Override public void thunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {}
    /** Right click tells him to stay or to come along, as with any parrot. */
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isTame() || !isOwnedBy(player) || perched() || treat != NOTHING || isFlying()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            setOrderedToSit(!isOrderedToSit());
            getNavigation().stop();
            MangoKeeper.sat(this, isOrderedToSit());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    /** A parrot that mimics a creeper would be a warning, and Mango gives no help. */
    @Override public void playSound(SoundEvent sound, float volume, float pitch) {
        if (!sound.getLocation().getPath().startsWith("entity.parrot.imitate")) super.playSound(sound, volume, pitch);
    }

    @Override protected void customServerAiStep() {
        Player owner = getOwnerUUID() == null ? null : level().getPlayerByUUID(getOwnerUUID());
        if (!(owner instanceof ServerPlayer player) || !player.isAlive()) {
            entityData.set(PERCHED, false);
            if (!isTame()) { setNoGravity(true); setDeltaMovement(getDeltaMovement().scale(.5)); }
            return;
        }
        gestures(player);
        if (!isTame()) { setNoGravity(true); arrive(player); return; }
        if (hopOff > 0) hopOff--;
        if (treat != NOTHING) { setNoGravity(true); enjoy(player); return; }
        boolean shoulderFree = !player.isSpectator() && !player.isSleeping();
        diving = false;
        // Worn bodies have no shoulder: he rides on the head, and sneaking there is one of the ghost's own moves.
        if (tocraft.walkers.api.PlayerShape.getCurrentShape(player) != null) {
            getNavigation().stop();
            setNoGravity(true);
            setOrderedToSit(false);
            entityData.set(PERCHED, true);
            return;
        }
        if (perched()) {
            // Water, jumps and blows do not shake him off: he leaves when his friend sneaks.
            if (!shoulderFree || player.isShiftKeyDown()) {
                entityData.set(PERCHED, false);
                setNoGravity(false);
                hopOff = 100;
            }
        } else if (hopOff == 0 && shoulderFree && !isOrderedToSit() && !player.isShiftKeyDown() && getBoundingBox().intersects(player.getBoundingBox())) {
            getNavigation().stop(); // walk into him and up he hops
            setNoGravity(true);
            entityData.set(PERCHED, true);
        } else if (player.isInWater() && !isOrderedToSit()) { // a parrot would float above; he goes under with his friend
            diving = true;
            getNavigation().stop();
            setNoGravity(true);
            flyTo(player.position().add(.9, player.getBbHeight() * .7, .9), .3);
        }
    }
    /** From far away, straight and in the open, to a spot in front of the player; there he waits to be looked at. */
    private void arrive(ServerPlayer player) {
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()).scale(2.2);
        Vec3 goal = player.position().add(ahead.x, 1.1, ahead.z);
        boolean close = distanceToSqr(player) < 6 * 6;
        noPhysics = !close && horizontalCollision; // never stuck behind a leaf
        flyTo(goal, .3);
        getLookControl().setLookAt(player, 60, 60);
        Vec3 toMe = getBoundingBox().getCenter().subtract(player.getEyePosition());
        if (close && toMe.length() < 6 && player.getViewVector(1).dot(toMe.normalize()) > .97 && player.hasLineOfSight(this)) befriend(player);
    }
    private void befriend(ServerPlayer player) {
        noPhysics = false;
        tame(player);
        player.serverLevel().sendParticles(ParticleTypes.HEART, getX(), getY() + .8, getZ(), 9, .4, .3, .4, 0);
        level().playSound(null, blockPosition(), SoundEvents.PARROT_AMBIENT, getSoundSource(), .5F, 1);
        MangoKeeper.befriended(this);
    }
    private void flyTo(Vec3 goal, double speed) {
        Vec3 way = goal.subtract(position());
        double distance = way.length();
        setDeltaMovement(distance < .05 ? Vec3.ZERO : way.scale(Math.min(speed, distance * .4) / distance));
        if (way.horizontalDistanceSqr() > .04) {
            float yaw = (float) (Math.atan2(way.z, way.x) * 180 / Math.PI) - 90;
            setYRot(yaw); setYBodyRot(yaw);
        }
    }

    // --- little gestures, all for show ---
    private void gestures(ServerPlayer player) {
        if (tickCount % 10 != 0) return;
        entityData.set(ARMORED, finalBattle(player));
        if (!isTame() || treat != NOTHING || tocraft.walkers.api.PlayerShape.getCurrentShape(player) != null) return;
        // A new bird takes over in every dimension, so where his friend was last is written on the friend.
        var memory = player.getPersistentData();
        String here = player.level().dimension().location().toString(), before = memory.getString("witherrequiem_mango_dim");
        if (!here.equals(before)) {
            memory.putString("witherrequiem_mango_dim", here);
            if (player.level().dimension() == Level.NETHER) treat(FIRE_POTION);
            else if (player.level().dimension() == Level.OVERWORLD && before.equals(Level.NETHER.location().toString())) treat(MILK);
        }
        if (player.getHealth() > 6) fed = false;
        else if (!fed && treat == NOTHING) { fed = true; treat(GOLDEN_APPLE); }
    }
    private void treat(int what) {
        if (isOrderedToSit()) return; // told to stay, he stays
        getNavigation().stop();
        treat = what;
        treatTicks = 0;
    }
    /** He leaves the shoulder, hovers where his friend can see him, and takes his time: a moment to arrive, then sips or bites. */
    private void enjoy(ServerPlayer player) {
        entityData.set(PERCHED, false);
        noPhysics = false;
        Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()).scale(1.6);
        flyTo(player.position().add(ahead.x, player.getEyeHeight() - .55, ahead.z), .35);
        float face = player.getYRot() + 180;
        setYRot(face); setYBodyRot(face); setYHeadRot(face);
        int tick = ++treatTicks - 40; // the first two seconds are for getting there
        if (tick < 0) return;
        entityData.set(HOLDING, (byte) treat);
        boolean eating = treat == GOLDEN_APPLE;
        if (tick % 4 == 0) level().playSound(null, blockPosition(), eating ? SoundEvents.GENERIC_EAT : SoundEvents.GENERIC_DRINK, getSoundSource(), .15F,
                eating ? 1 + (random.nextFloat() - random.nextFloat()) * .2F : .9F + random.nextFloat() * .1F); // a player's pitch, much quieter
        if (eating && tick % 4 == 0 && level() instanceof net.minecraft.server.level.ServerLevel server)
            server.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE)),
                    getX(), getY() + .45, getZ(), 3, .08, .05, .08, .02);
        if (tick < 32) return; // as long as a player takes
        if (eating) level().playSound(null, blockPosition(), SoundEvents.PLAYER_BURP, getSoundSource(), .12F, .9F + random.nextFloat() * .1F);
        entityData.set(HOLDING, (byte) NOTHING);
        treat = NOTHING;
    }
    private static boolean finalBattle(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() == Level.END) return level.getDragons().stream().anyMatch(d -> d.isAlive() && d.getHealth() > 0);
        var storm = Storms.find(player.server);
        return storm != null && storm.level() == level && storm.distanceToSqr(player) < 200 * 200;
    }

    /** Where the right shoulder is. */
    private Vec3 shoulder(Player owner) {
        float yaw = owner.yBodyRot * (float) Math.PI / 180;
        if (tocraft.walkers.api.PlayerShape.getCurrentShape(owner) != null) {
            // Long bodies carry their heads out in front and lower than their backs; upright ones on top.
            boolean fourLegs = owner.getBbWidth() >= owner.getBbHeight() * .6;
            double ahead = fourLegs ? owner.getBbWidth() * .55 : 0;
            double up = fourLegs ? Math.min(owner.getBbHeight(), owner.getEyeHeight() + .25) : owner.getBbHeight();
            float look = owner.yHeadRot * (float) Math.PI / 180;
            return owner.position().add(-Math.sin(look) * ahead, up, Math.cos(look) * ahead);
        }
        // Swimming or gliding the body lies flat, so the shoulder is far lower.
        double height = owner.isVisuallySwimming() || owner.isFallFlying() ? .45 : owner.isCrouching() ? 1.15 : 1.4;
        return owner.position().add(-Math.cos(yaw) * .38, height, -Math.sin(yaw) * .38);
    }
    /** Runs on both sides, so the bird sits still on the shoulder however the player moves. */
    private void sit() {
        Player owner = perched() && getOwnerUUID() != null ? level().getPlayerByUUID(getOwnerUUID()) : null;
        noPhysics = owner != null || noPhysics && !isTame();
        if (owner == null) return;
        setDeltaMovement(Vec3.ZERO);
        setPos(shoulder(owner));
        setOnGround(true); // wings folded
        setYRot(owner.yBodyRot); yBodyRot = owner.yBodyRot; yHeadRot = owner.yHeadRot; setXRot(0);
    }
    @Override public void tick() {
        super.tick();
        sit();
    }
    @Override public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
        if (!perched()) super.lerpTo(x, y, z, yaw, pitch, steps, teleport);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); }
}
