package com.witherrequiem.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

// The sight and the actual projectile use the same discrete trajectory and terrain collision.
public record ToxinFlight(Vec3 start, Vec3 velocity) {
    public static final int LIFETIME = 100;
    static final double GRAVITY = .065;

    public static ToxinFlight aim(Entity camera, float yaw, float pitch) {
        Vec3 eye = camera.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 far = eye.add(look.scale(48));
        BlockHitResult sight = surface(camera, eye, far);
        Vec3 target = sight.getType() == HitResult.Type.MISS ? far : sight.getLocation().add(look.scale(.025));
        Vec3 delta = target.subtract(eye);
        int ticks = 16 + (int)Math.ceil(delta.length() * .45);
        // After n steps the gravity term is g*n*(n-1)/2.
        Vec3 initial = delta.scale(1.0 / ticks).add(0, GRAVITY * (ticks - 1) * .5, 0);
        return new ToxinFlight(eye, initial);
    }

    static Vec3 nextVelocity(Vec3 velocity) { return velocity.subtract(0, GRAVITY, 0); }

    static BlockHitResult surface(Entity context, Vec3 from, Vec3 to) {
        return context.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, context));
    }

    public BlockHitResult landing(Entity camera) {
        Vec3 pos = start, speed = velocity;
        for (int i = 0; i < LIFETIME; i++) {
            Vec3 next = pos.add(speed);
            if (next.y < camera.level().getMinBuildHeight() || !camera.level().hasChunkAt(BlockPos.containing(next))) break;
            BlockHitResult hit = surface(camera, pos, next);
            if (hit.getType() == HitResult.Type.BLOCK) return hit;
            pos = next;
            speed = nextVelocity(speed);
        }
        return null;
    }
}
