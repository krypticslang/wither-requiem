package com.witherrequiem.server;

import com.witherrequiem.*;
import com.witherrequiem.entity.*;
import com.witherrequiem.net.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;

@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class GhostPerks {
    private static final String AFTER_FORTIFIED = "witherrequiem.afterFortified";
    private static final String ACTIVE_DECOY = "witherrequiem.activeDecoy";

    private static CompoundTag data(ServerPlayer p) {
        CompoundTag tag = p.getPersistentData();
        if (!tag.contains(Player.PERSISTED_NBT_TAG, CompoundTag.TAG_COMPOUND)) tag.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return tag.getCompound(Player.PERSISTED_NBT_TAG);
    }
    @SubscribeEvent public static void migrateShield(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        var tag = player.getPersistentData();
        String oldShield = "witherrequiem.deadHardShieldUntil";
        if (!tag.contains(oldShield)) return;
        long left = tag.getLong(oldShield) - player.server.overworld().getGameTime();
        if (left > 0) player.addEffect(new MobEffectInstance(SpiritContent.FORTIFIED.get(), (int)Math.min(30, left), 0, false, false, true));
        tag.remove(oldShield);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mode(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (e.getCurrentGameMode() != GameType.SPECTATOR && e.getNewGameMode() != GameType.SPECTATOR) return;
        if (Possession.changingBody()) return;
        if (e.getNewGameMode() != GameType.SPECTATOR) Possession.release(p);
        // Forge posts this event before the new mode is applied.
        p.server.tell(new net.minecraft.server.TickTask(p.server.getTickCount(), () -> {
            if (p.server.getPlayerList().getPlayer(p.getUUID()) == p) sync(p);
        }));
    }
    static boolean eligible(ServerPlayer p) {
        return (p.isSpectator() || Possession.active(p)) && p.isAlive();
    }
    static int[] remainingSeconds(ServerPlayer player) {
        long now = player.server.overworld().getGameTime();
        CompoundTag timers = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        int[] seconds = new int[GhostPerk.values().length];
        for (GhostPerk perk : GhostPerk.values()) {
            long ticks = Math.max(0, timers.getLong(perk.timerKey) - now);
            seconds[perk.ordinal()] = (int)Math.min(Integer.MAX_VALUE, ticks / 20 + (ticks % 20 == 0 ? 0 : 1));
        }
        return seconds;
    }

    static void setCooldown(ServerPlayer player, Collection<GhostPerk> perks, int seconds) {
        long readyAt = player.server.overworld().getGameTime() + 20L * seconds;
        CompoundTag timers = data(player);
        for (GhostPerk perk : perks) {
            if (seconds == 0) timers.remove(perk.timerKey);
            else timers.putLong(perk.timerKey, readyAt);
        }
        sync(player);
    }

    static void sync(ServerPlayer p) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new Net.PerkState(eligible(p), remainingSeconds(p), Possession.entityId(p), Possession.remaining(p), Possession.powerLeft(p), Possession.powerMax(p)));
    }
    static LivingEntity aim(Entity camera, double range) {
        Vec3 start = camera.getEyePosition(), ray = camera.getViewVector(1).scale(range);
        Vec3 end = camera.level().clip(new ClipContext(start, start.add(ray), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, camera)).getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(camera, start, end,
                camera.getBoundingBox().expandTowards(ray).inflate(1), e -> !e.isSpectator() && e.isPickable() && SpiritCombat.root(e) instanceof LivingEntity,
                start.distanceToSqr(end));
        return hit != null && SpiritCombat.root(hit.getEntity()) instanceof LivingEntity target && target.isAlive() ? target : null;
    }
    private static LivingEntity select(ServerPlayer p, GhostPerk perk, int selected) {
        Entity camera = p.getCamera();
        if (perk == GhostPerk.DEAD_HARD || perk == GhostPerk.DECOY)
            return p.serverLevel().getEntity(selected) instanceof ServerPlayer player && player != p
                    && player.isAlive() && !player.isSpectator() && !Possession.active(player) ? player : null;
        // Chosen on the ghost's screen among the creatures around it, walls or not.
        return p.serverLevel().getEntity(selected) instanceof Mob mob && mob.isAlive() && mob.distanceToSqr(camera) <= 40 * 40 ? mob : null;
    }
    public static void cast(ServerPlayer ghost, GhostPerk perk, int selected, float yaw, float pitch) {
        if (!eligible(ghost)) return;
        if (Possession.active(ghost)) {
            if (perk == GhostPerk.POSSESSION) Possession.release(ghost);
            return;
        }
        long now = ghost.server.overworld().getGameTime();
        if (data(ghost).getLong(perk.timerKey) > now) return;
        if (perk != GhostPerk.POSSESSION && insideBlock(ghost)) { feedback(ghost, "inside_wall"); return; }
        LivingEntity target = perk == GhostPerk.NEURALIZED ? null : select(ghost, perk, selected);
        if (perk != GhostPerk.NEURALIZED && (target == null || selected != target.getId())) {
            feedback(ghost, perk == GhostPerk.DEAD_HARD || perk == GhostPerk.DECOY ? "select_player" : "select_mob"); return;
        }
        boolean used = switch (perk) {
            case DEAD_HARD -> fortify(ghost, (ServerPlayer)target);
            case DECOY -> decoy((ServerPlayer)target);
            case POSSESSION -> target instanceof Mob mob && Possession.start(ghost, mob);
            case NEURALIZED -> launch(ghost, yaw, pitch);
        };
        if (!used) { feedback(ghost, "unavailable"); return; }
        setCooldown(ghost, List.of(perk), perk.cooldown);
        if (target == null) feedback(ghost, "toxin_launched");
        else Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> ghost), new Net.PerkFeedback(Component.translatable(
                "witherrequiem.perks.used", Component.translatable("witherrequiem.ability." + perk.id), target.getDisplayName())));
    }
    static boolean insideBlock(ServerPlayer ghost) {
        return ghost.level().getBlockCollisions(ghost, ghost.getBoundingBox().deflate(.001)).iterator().hasNext();
    }

    private static boolean fortify(ServerPlayer ghost, ServerPlayer target) {
        if (target.hasEffect(SpiritContent.FORTIFIED.get())) return false;
        if (!target.addEffect(new MobEffectInstance(SpiritContent.FORTIFIED.get(), 30, 0, false, false, true))) return false;
        target.addEffect(new MobEffectInstance(SpiritContent.HEAVY.get(), 1200, 0, false, false, true));
        target.getPersistentData().putBoolean(AFTER_FORTIFIED, true);
        SpiritCombat.shields(target);
        PerkFx.shield(target);
        target.displayClientMessage(Component.translatable("witherrequiem.perk.protected", ghost.getDisplayName()), true);
        return true;
    }
    private static boolean decoy(ServerPlayer target) {
        if (target.getPersistentData().hasUUID(ACTIVE_DECOY)) return false;
        SpectralDecoy copy = SpiritContent.DECOY.get().create(target.serverLevel());
        if (copy == null) return false;
        copy.copyPlayer(target);
        if (!target.serverLevel().addFreshEntity(copy)) return false;
        target.addEffect(new MobEffectInstance(SpiritContent.HIDDEN.get(), SpectralDecoy.DURATION, 0, false, false, true));
        target.getPersistentData().putUUID(ACTIVE_DECOY, copy.getUUID());
        PerkFx.decoy(copy);
        return true;
    }
    @SubscribeEvent public static void afterEffects(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer player) finishProtection(player);
    }
    static void finishProtection(ServerPlayer player) {
        var tag = player.getPersistentData();
        if (!player.isAlive() || player.isSpectator() || Possession.active(player)) {
            tag.remove(AFTER_FORTIFIED);
            tag.remove(ACTIVE_DECOY);
            return;
        }
        if (tag.getBoolean(AFTER_FORTIFIED) && !player.hasEffect(SpiritContent.FORTIFIED.get())) {
            tag.remove(AFTER_FORTIFIED);
            player.addEffect(new MobEffectInstance(SpiritContent.HIDDEN.get(), 400, 0, false, false, true));
        }
        if (!tag.hasUUID(ACTIVE_DECOY)) return;
        UUID id = tag.getUUID(ACTIVE_DECOY);
        // The survivor can leave the dimension before the copy disappears.
        for (var level : player.server.getAllLevels())
            if (level.getEntity(id) instanceof SpectralDecoy copy && copy.isAlive()) return;
        tag.remove(ACTIVE_DECOY);
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 600));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600));
    }

    private static boolean launch(ServerPlayer ghost, float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90) return false;
        ToxinProjectile toxin = SpiritContent.TOXIN.get().create(ghost.serverLevel());
        if (toxin == null) return false;
        toxin.launch(ghost, ToxinFlight.aim(ghost.getCamera(), yaw, pitch));
        boolean added = ghost.serverLevel().addFreshEntity(toxin);
        if (added) PerkFx.toxinLaunch(ghost);
        return added;
    }
    static void feedback(ServerPlayer p, String key) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.PerkFeedback(Component.translatable("witherrequiem.perks." + key)));
    }
    private GhostPerks() {}
}
