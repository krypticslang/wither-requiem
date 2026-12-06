package com.witherrequiem.entity;

import com.witherrequiem.server.SpiritCombat;
import net.minecraft.core.particles.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

public final class ToxinProjectile extends Projectile {
    public static final int RADIUS = 4, DURATION = 15 * 20;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(new Vector3f(.51F, 1, .12F), .8F);
    private static final DustParticleOptions GAS = new DustParticleOptions(new Vector3f(.32F, .88F, .09F), 2.4F);

    public ToxinProjectile(EntityType<? extends ToxinProjectile> type, Level level) { super(type, level); }
    @Override protected void defineSynchedData() {}
    public void launch(Entity owner, ToxinFlight flight) {
        setOwner(owner);
        setPos(flight.start());
        setDeltaMovement(flight.velocity());
    }
    @Override public void tick() {
        super.tick();
        Vec3 from = position(), velocity = getDeltaMovement(), to = from.add(velocity);
        if (level() instanceof ServerLevel level) {
            BlockHitResult surface = ToxinFlight.surface(this, from, to);
            HitResult hit = impact(from, surface, velocity);
            if (hit != null) {
                setPos(hit.getLocation());
                if (hit instanceof EntityHitResult direct && SpiritCombat.root(direct.getEntity()) instanceof LivingEntity victim)
                    SpiritCombat.infect(victim);
                splash(level, hit.getLocation());
                discard();
                return;
            }
            if (tickCount >= ToxinFlight.LIFETIME) { discard(); return; }
        } else {
            level().addParticle(TRAIL, from.x, from.y, from.z, 0, .01, 0);
            Vec3 mid = from.lerp(to, .5);
            level().addParticle(TRAIL, mid.x, mid.y, mid.z, 0, 0, 0);
        }
        setPos(to);
        setDeltaMovement(ToxinFlight.nextVelocity(velocity));
    }

    private HitResult impact(Vec3 from, BlockHitResult surface, Vec3 velocity) {
        if (velocity.y <= 0 && tickCount > 4) {
            Vec3 end = surface.getLocation();
            EntityHitResult creature = ProjectileUtil.getEntityHitResult(this, from, end,
                    getBoundingBox().expandTowards(velocity).inflate(1),
                    e -> canHitEntity(e) && SpiritCombat.root(e) instanceof LivingEntity living
                            && living.isAlive() && !living.isSpectator() && !SpiritCombat.hidden(living),
                    from.distanceToSqr(end));
            if (creature != null && !ForgeEventFactory.onProjectileImpact(this, creature)) return creature;
        }
        return surface.getType() == HitResult.Type.BLOCK && !ForgeEventFactory.onProjectileImpact(this, surface) ? surface : null;
    }

    private void splash(ServerLevel level, Vec3 center) {
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RADIUS))) {
            if (entity != getOwner() && entity.getBoundingBox().distanceToSqr(center) <= RADIUS * RADIUS)
                SpiritCombat.infect(entity);
        }
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.1F, .86F);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, .8F, 1.22F);
        level.sendParticles(ParticleTypes.ITEM_SLIME, center.x, center.y + .12, center.z, 36, .55, .18, .55, .18);
        level.sendParticles(GAS, center.x, center.y + .55, center.z, 45, 1.45, .48, 1.45, .06);
        for (int i = 0; i < 16; i++) {
            double a = 2 * Math.PI * i / 16;
            level.sendParticles(GAS, center.x + 1.5 * Math.cos(a), center.y + .22, center.z + 1.5 * Math.sin(a),
                    0, Math.cos(a), .3, Math.sin(a), .19);
        }
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
