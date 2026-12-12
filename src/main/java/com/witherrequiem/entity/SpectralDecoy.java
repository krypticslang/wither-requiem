package com.witherrequiem.entity;

import com.witherrequiem.SpiritContent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import java.util.Optional;
import java.util.UUID;

public final class SpectralDecoy extends PathfinderMob {
    public static final int DURATION = 240;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(SpectralDecoy.class, EntityDataSerializers.OPTIONAL_UUID);
    public SpectralDecoy(EntityType<? extends PathfinderMob> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder attributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20); }
    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(OWNER, Optional.empty()); }
    public UUID ownerId() { return entityData.get(OWNER).orElse(getUUID()); }
    public void copyPlayer(ServerPlayer player) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        setYHeadRot(player.getYHeadRot()); yBodyRot = player.yBodyRot;
        setCustomName(player.getDisplayName().copy()); setCustomNameVisible(false); // a real player shows a name tag, the copy does not
        setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setItemSlot(slot, player.getItemBySlot(slot).copy()); setDropChance(slot, 0);
        }
        addEffect(new MobEffectInstance(SpiritContent.FORCE.get(), DURATION, 0, false, false));
    }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= DURATION) discard();
    }
    @Override public void remove(RemovalReason reason) {
        if (!level().isClientSide && (reason == RemovalReason.DISCARDED || reason == RemovalReason.KILLED)) com.witherrequiem.server.PerkFx.decoyGone(this);
        super.remove(reason);
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
