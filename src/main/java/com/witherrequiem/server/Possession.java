package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.MobPower;
import com.witherrequiem.entity.SpectralDecoy;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class Possession {
    private static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("witherrequiem", "possession_immune"));
    private static final String CURSED = "witherrequiem.possessed", PILOT = "witherrequiem.pilot", PREVIOUS_AI = "witherrequiem.previousNoAI";
    public static final int DURATION = 3 * 60 * 20;
    private static final Map<UUID, Ride> ACTIVE = new HashMap<>();

    private static final class Ride {
        final Mob mob; final long until;
        int keys; long lastInput = -100, nextAttack, nextSpecial;
        float yaw, pitch; double vertical;
        Ride(Mob mob, long now) { this.mob = mob; until = now + DURATION; yaw = mob.getYRot(); pitch = mob.getXRot(); vertical = mob.getDeltaMovement().y; }
    }
    static boolean active(ServerPlayer ghost) { return ACTIVE.containsKey(ghost.getUUID()); }
    static int entityId(ServerPlayer ghost) { Ride r = ACTIVE.get(ghost.getUUID()); return r == null ? -1 : r.mob.getId(); }
    static int remaining(ServerPlayer ghost) {
        Ride ride = ACTIVE.get(ghost.getUUID());
        return ride == null ? 0 : (int)Math.max(0, ride.until - ghost.server.overworld().getGameTime());
    }
    static boolean piloted(Mob mob) { return mob.getPersistentData().hasUUID(PILOT); }
    static boolean cursed(Mob mob) { return mob.getPersistentData().getBoolean(CURSED); }

    static boolean start(ServerPlayer ghost, Mob mob) {
        if (active(ghost) || piloted(mob) || mob instanceof SpectralDecoy || mob.getType().is(IMMUNE) || Storms.isStorm(mob)) return false;
        var data = mob.getPersistentData();
        data.putBoolean(PREVIOUS_AI, mob.isNoAi());
        data.putUUID(PILOT, ghost.getUUID());
        if (!cursed(mob)) { data.putBoolean(CURSED, true); addHunt(mob); }
        mob.getNavigation().stop(); mob.setTarget(null); mob.setNoAi(true);
        ACTIVE.put(ghost.getUUID(), new Ride(mob, ghost.server.overworld().getGameTime()));
        ghost.setCamera(mob);
        return true;
    }
    public static void input(ServerPlayer ghost, int keys, float yaw, float pitch) {
        Ride r = ACTIVE.get(ghost.getUUID());
        if (r == null || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
        if (!GhostPerks.eligible(ghost) || ghost.getCamera() != r.mob || !r.mob.isAlive() || ghost.level() != r.mob.level()) return;
        r.yaw = Mth.wrapDegrees(yaw); r.pitch = Mth.clamp(pitch, -90, 90);
        long now = ghost.server.overworld().getGameTime();
        if (now >= r.until) return;
        if ((keys & 128) != 0) {
            if (now < r.nextSpecial) return;
            r.mob.setYRot(r.yaw);
            r.mob.setXRot(r.pitch);
            r.mob.setYHeadRot(r.yaw);
            MobPower power = MobPower.of(r.mob);
            if (PossessedPowers.use(r.mob, power)) {
                r.nextSpecial = now + power.cooldown;
                if (power == MobPower.TELEPORT) r.vertical = 0;
            } else {
                r.nextSpecial = now + 4;
            }
            return;
        }
        r.keys = keys & 127;
        r.lastInput = now;
    }
    static void release(ServerPlayer ghost) {
        Ride r = ACTIVE.remove(ghost.getUUID());
        if (r == null) return;
        restore(r.mob);
        if (ghost.getCamera() == r.mob) ghost.setCamera(ghost);
        GhostPerks.sync(ghost);
    }
    private static void restore(Mob mob) {
        if (!piloted(mob)) return;
        mob.setNoAi(mob.getPersistentData().getBoolean(PREVIOUS_AI));
        mob.getPersistentData().remove(PILOT); mob.getPersistentData().remove(PREVIOUS_AI);
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.START || ACTIVE.isEmpty()) return;
        MinecraftServer server = e.getServer();
        long now = server.overworld().getGameTime();
        for (UUID id : List.copyOf(ACTIVE.keySet())) {
            ServerPlayer ghost = server.getPlayerList().getPlayer(id);
            Ride r = ACTIVE.get(id);
            if (ghost == null) { restore(r.mob); ACTIVE.remove(id); continue; }
            if (now >= r.until || !r.mob.isAlive() || r.mob.isRemoved() || !GhostPerks.eligible(ghost)
                    || ghost.level() != r.mob.level() || ghost.getCamera() != r.mob) {
                release(ghost); continue;
            }
            drive(r, now);
        }
    }
    private static void drive(Ride r, long now) {
        Mob mob = r.mob;
        int key = now - r.lastInput <= 10 ? r.keys : 0;
        int forward = ((key & 1) != 0 ? 1 : 0) - ((key & 2) != 0 ? 1 : 0);
        int side = ((key & 4) != 0 ? 1 : 0) - ((key & 8) != 0 ? 1 : 0);
        boolean up = (key & 16) != 0;
        boolean flying = mob instanceof FlyingMob || mob instanceof FlyingAnimal || mob.getMoveControl() instanceof FlyingMoveControl || mob.isNoGravity();
        Vec3 move = new Vec3(side, 0, forward).normalize().yRot((float)-Math.toRadians(r.yaw))
                .scale(Mth.clamp(mob.getAttributeValue(Attributes.MOVEMENT_SPEED), .14, .55));
        double vy = (r.vertical - .08) * .98;
        if (flying || mob.isInWater()) vy = up ? .25 : (key & 32) != 0 ? -.25 : 0;
        else if (up && mob.onGround()) vy = .45;
        mob.setYRot(r.yaw); mob.setXRot(r.pitch); mob.setYHeadRot(r.yaw); mob.yBodyRot = r.yaw;
        // NoAI disables vanilla travel for most mobs. Move the body through vanilla collision resolution.
        mob.move(MoverType.SELF, new Vec3(move.x, vy, move.z));
        r.vertical = mob.verticalCollision ? 0 : vy;
        mob.setDeltaMovement(Vec3.ZERO);
        if ((key & 64) != 0 && now >= r.nextAttack) {
            LivingEntity target = GhostPerks.aim(mob, 3.5 + mob.getBbWidth() * .5);
            if (target != null && target != mob && !(target instanceof Player)) {
                strike(mob, target); r.nextAttack = now + 14;
            }
        }
    }
    private static void strike(Mob mob, LivingEntity target) {
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null && mob.getAttributeValue(Attributes.ATTACK_DAMAGE) > 0)
            mob.doHurtTarget(target);
        else target.hurt(mob.damageSources().mobAttack(mob), 3);
    }
    private static void addHunt(Mob mob) {
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof HuntPlayers))
            mob.goalSelector.addGoal(-1, new HuntPlayers(mob));
    }
    private static final class HuntPlayers extends Goal {
        final Mob mob; Player target; int attackDelay;
        HuntPlayers(Mob mob) { this.mob = mob; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            if (piloted(mob) || (mob.getTarget() != null && SpiritCombat.forced(mob.getTarget()))) return false;
            target = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 32,
                    p -> p instanceof Player player && player.isAlive() && !player.isSpectator() && !player.isCreative() && !SpiritCombat.hidden(player));
            return valid();
        }
        private boolean valid() {
            return target != null && target.isAlive() && !target.isCreative() && !target.isSpectator() && !SpiritCombat.hidden(target);
        }
        @Override public boolean canContinueToUse() {
            return !piloted(mob) && valid() && mob.distanceToSqr(target) < 40 * 40 && mob.getTarget() == target;
        }
        @Override public void start() { mob.setTarget(target); }
        @Override public void stop() { if (mob.getTarget() == target) mob.setTarget(null); target = null; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            mob.getLookControl().setLookAt(target, 30, 30);
            if (mob.tickCount % 8 == 0) mob.getNavigation().moveTo(target, 1.2);
            if (--attackDelay <= 0 && mob.distanceToSqr(target) < Math.pow(1.7 + mob.getBbWidth() * .5, 2) && mob.hasLineOfSight(target)) {
                strike(mob, target); attackDelay = 20;
            }
        }
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof Mob mob && cursed(mob)) {
            if (piloted(mob)) restore(mob);
            addHunt(mob);
        }
    }
    @SubscribeEvent public static void drops(LivingDropsEvent e) { if (e.getEntity() instanceof Mob m && cursed(m)) e.setCanceled(true); }
    @SubscribeEvent public static void xp(LivingExperienceDropEvent e) { if (e.getEntity() instanceof Mob m && cursed(m)) e.setDroppedExperience(0); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { if (e.getEntity() instanceof ServerPlayer p) release(p); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { ACTIVE.values().forEach(r -> restore(r.mob)); ACTIVE.clear(); }
    private Possession() {}
}
