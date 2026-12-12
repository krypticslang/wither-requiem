package com.witherrequiem.server;

import com.witherrequiem.SpiritContent;
import com.witherrequiem.WitherRequiem;
import com.witherrequiem.entity.SpectralDecoy;
import com.witherrequiem.entity.ToxinProjectile;
import com.witherrequiem.net.Net;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;

@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class SpiritCombat {
    private static final int RANGE = 50;
    private static final String SHIELDS = "witherrequiem.orangeShieldsUntil";
    private static final Map<ServerLevel, Set<LivingEntity>> MARKED = new HashMap<>();
    public static Entity root(Entity e) { return e instanceof PartEntity<?> part ? part.getParent() : e; }
    public static boolean hidden(LivingEntity e) { return e.hasEffect(SpiritContent.HIDDEN.get()); }
    static boolean forced(LivingEntity e) { return e.hasEffect(SpiritContent.FORCE.get()) || e.hasEffect(SpiritContent.NEURAL.get()); }
    private static void track(LivingEntity entity) {
        if (entity.level() instanceof ServerLevel level) MARKED.computeIfAbsent(level, k -> new HashSet<>()).add(entity);
    }
    public static void infect(LivingEntity target) {
        if (!(target instanceof Mob || target instanceof Player) || !target.isAlive() || target.isSpectator() || target instanceof SpectralDecoy) return;
        applyMark(target, SpiritContent.NEURAL.get(), ToxinProjectile.DURATION);
        applyMark(target, SpiritContent.FORCE.get(), ToxinProjectile.DURATION);
    }
    // Bosses such as the dragon override addEffect. These custom effects have no attribute modifiers.
    private static void applyMark(LivingEntity target, MobEffect effect, int duration) {
        MobEffectInstance existing = target.getEffect(effect);
        if (existing != null && (existing.isInfiniteDuration() || duration >= 0 && existing.getDuration() >= duration)) return;
        MobEffectInstance instance = new MobEffectInstance(effect, duration, 0, false, false, true);
        if (target.addEffect(instance)) return; // Forge posts Added on the ordinary path.
        target.forceAddEffect(instance, null);
        if (target.getEffect(effect) != instance) target.getActiveEffectsMap().put(effect, instance);
        markAdded(target, effect, duration);
    }
    static void shields(ServerPlayer player) {
        player.getPersistentData().putLong(SHIELDS, player.level().getGameTime() + 100);
        visual(player, 0, 100);
    }
    private static void visual(LivingEntity entity, int kind, int ticks) {
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), new Net.SpiritVisual(entity.getId(), kind, ticks));
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer) || !(event.getTarget() instanceof LivingEntity target)) return;
        int shields = (int)Math.max(0, target.getPersistentData().getLong(SHIELDS) - target.level().getGameTime());
        if (shields > 0) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Net.SpiritVisual(target.getId(), 0, shields));
        var hiding = target.getEffect(SpiritContent.HIDDEN.get());
        if (hiding != null) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Net.SpiritVisual(target.getId(), 2, hiding.getDuration()));
        var toxin = target.getEffect(SpiritContent.NEURAL.get());
        if (toxin != null) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Net.SpiritVisual(target.getId(), 1, toxin.getDuration()));
    }
    @SubscribeEvent public static void added(MobEffectEvent.Added e) {
        if (e.getEntity().level().isClientSide) return;
        MobEffectInstance incoming = e.getEffectInstance();
        MobEffectInstance existing = e.getEntity().getEffect(incoming.getEffect());
        int duration = incoming.getDuration();
        if (existing != null) duration = existing.isInfiniteDuration() || incoming.isInfiniteDuration()
                ? -1 : Math.max(duration, existing.getDuration());
        markAdded(e.getEntity(), incoming.getEffect(), duration);
    }
    private static void markAdded(LivingEntity target, MobEffect effect, int duration) {
        if (effect == SpiritContent.HIDDEN.get()) visual(target, 2, duration);
        if (effect != SpiritContent.FORCE.get() && effect != SpiritContent.NEURAL.get()) return;
        track(target);
        if (effect == SpiritContent.NEURAL.get()) {
            applyMark(target, SpiritContent.FORCE.get(), duration);
            visual(target, 1, duration);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void removed(MobEffectEvent.Remove e) {
        if (e.getEntity().level().isClientSide) return;
        if (e.getEffect()==SpiritContent.NEURAL.get()) visual(e.getEntity(),1,0);
        if (e.getEffect()==SpiritContent.HIDDEN.get()) visual(e.getEntity(),2,0);
    }
    @SubscribeEvent public static void joined(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof LivingEntity living && forced(living)) track(living);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        Set<LivingEntity> set = MARKED.get(e.getLevel());
        if (set != null && e.getEntity() instanceof LivingEntity living) set.remove(living);
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { MARKED.clear(); }

    private static boolean hostile(Mob mob) {
        return (mob instanceof Enemy || mob.isAggressive() || Possession.cursed(mob));
    }
    private static LivingEntity preferred(Mob mob) {
        if (!hostile(mob)) return null;
        var set = MARKED.get(mob.level());
        if (set == null) return null;
        LivingEntity best = null; double nearest = Double.MAX_VALUE; int priority = -1;
        for (LivingEntity candidate : set) {
            if (candidate == mob || !candidate.isAlive() || candidate.isRemoved() || candidate.isSpectator() || !forced(candidate) || hidden(candidate)) continue;
            double distance = mob.distanceToSqr(candidate);
            int rank = candidate instanceof Player && candidate.hasEffect(SpiritContent.NEURAL.get()) ? 1 : 0;
            if (distance <= RANGE * RANGE && (rank > priority || rank == priority && distance < nearest)) {
                best = candidate; nearest = distance; priority = rank;
            }
        }
        return best;
    }
    @SubscribeEvent public static void changeTarget(LivingChangeTargetEvent e) {
        if (!(e.getEntity() instanceof Mob mob) || mob.level().isClientSide) return;
        LivingEntity preferred = preferred(mob);
        if (preferred != null) e.setNewTarget(preferred);
        else if (e.getNewTarget() != null && hidden(e.getNewTarget())) {
            if (e.getTargetType() == LivingChangeTargetEvent.LivingTargetType.BEHAVIOR_TARGET) e.setCanceled(true);
            else e.setNewTarget(null);
        }
    }
    @SubscribeEvent public static void mobTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level) || (mob.tickCount + mob.getId()) % 5 != 0) return;
        LivingEntity target = mob.getTarget();
        boolean wasForced = mob.getPersistentData().hasUUID("witherrequiem.forcedTarget");
        boolean marked = !MARKED.getOrDefault(level, Collections.emptySet()).isEmpty();
        LivingEntity chosen = marked ? preferred(mob) : null;
        if (chosen != null) {
            if (target != chosen) mob.setTarget(chosen);
            if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED))
                mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, chosen);
            if (!wasForced || !mob.getPersistentData().getUUID("witherrequiem.forcedTarget").equals(chosen.getUUID()))
                mob.getPersistentData().putUUID("witherrequiem.forcedTarget", chosen.getUUID());
        } else {
            var brain = mob.getBrain();
            if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.VALUE_PRESENT)) {
                LivingEntity remembered = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
                if (forget(mob, remembered, wasForced)) brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
            if (forget(mob, target, wasForced)) { mob.setTarget(null); mob.getNavigation().stop(); }
            if (wasForced) mob.getPersistentData().remove("witherrequiem.forcedTarget");
        }
    }
    private static boolean forget(Mob mob, LivingEntity entity, boolean wasForced) {
        return entity != null && (hidden(entity) || wasForced && entity.getUUID().equals(mob.getPersistentData().getUUID("witherrequiem.forcedTarget")));
    }
    @SubscribeEvent public static void visibility(LivingEvent.LivingVisibilityEvent event) {
        if (hidden(event.getEntity())) event.modifyVisibility(0);
    }
    @SubscribeEvent public static void playerAttack(AttackEntityEvent event) {
        if (root(event.getTarget()) instanceof LivingEntity target && hidden(target)) event.setCanceled(true);
    }
    @SubscribeEvent public static void projectile(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && root(hit.getEntity()) instanceof LivingEntity target && hidden(target))
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }
    @SubscribeEvent public static void clean(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.level.isClientSide || e.level.getGameTime() % 5 != 0) return;
        var set = MARKED.get(e.level);
        if (set != null) set.removeIf(target -> !target.isAlive() || target.isRemoved() || !forced(target));
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void attack(LivingAttackEvent e) {
        if (e.getEntity().level().isClientSide) return;
        if (e.getEntity().hasEffect(SpiritContent.FORTIFIED.get()) || hidden(e.getEntity())
                && (e.getSource().getEntity() != null || e.getSource().getDirectEntity() != null)) e.setCanceled(true);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void death(LivingDeathEvent e) {
        if (!e.getEntity().level().isClientSide && e.getEntity().hasEffect(SpiritContent.FORTIFIED.get())) {
            if (e.getEntity().getHealth() <= 0) e.getEntity().setHealth(1);
            e.setCanceled(true);
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGH) public static void damage(LivingDamageEvent e) {
        if (!e.getEntity().level().isClientSide && e.getEntity().hasEffect(SpiritContent.NEURAL.get())) e.setAmount(e.getAmount() * 1.15F);
    }
    private SpiritCombat() {}
}
