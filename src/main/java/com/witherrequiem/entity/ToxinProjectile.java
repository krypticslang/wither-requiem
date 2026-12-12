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
            level().addParticle(com.witherrequiem.ModParticles.TOXIN_SPORE.get(), from.x, from.y, from.z, 0, .01, 0);
            Vec3 mid = from.lerp(to, .5);
            if (tickCount % 2 == 0) level().addParticle(com.witherrequiem.ModParticles.TOXIN_DRIP.get(), mid.x, mid.y - .1, mid.z, 0, -.01, 0);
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
        com.witherrequiem.server.PerkFx.toxinRange(level, center, RADIUS);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, .7F, .86F);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, .45F, 1.22F);
        var burst = com.witherrequiem.ModParticles.TOXIN_BURST.get();
        var spore = com.witherrequiem.ModParticles.TOXIN_SPORE.get();
        var drip = com.witherrequiem.ModParticles.TOXIN_DRIP.get();
        level.sendParticles(burst, center.x, center.y + .4, center.z, 14, .7, .3, .7, .05);
        level.sendParticles(spore, center.x, center.y + .6, center.z, 40, 1.6, .5, 1.6, .02);
        level.sendParticles(drip, center.x, center.y + 1.1, center.z, 22, 1.3, .3, 1.3, .0);
        for (int i = 0; i < 16; i++) { // a first ring leaps outwards from the landing point
            double a = 2 * Math.PI * i / 16;
            level.sendParticles(burst, center.x + .6 * Math.cos(a), center.y + .2, center.z + .6 * Math.sin(a), 0, Math.cos(a), .25, Math.sin(a), .22);
        }
        // The area marker the survivors and ghosts see on the ground, the size of the real splash.
        net.minecraftforge.network.PacketDistributor.TargetPoint target = new net.minecraftforge.network.PacketDistributor.TargetPoint(center.x, center.y, center.z, 96, level.dimension());
        com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.NEAR.with(() -> target),
                new com.witherrequiem.net.Net.ToxinZone(center.x, center.y, center.z, RADIUS, 100));
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
