package com.witherrequiem.mixin;

import com.witherrequiem.client.DragonCinema;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CinemaCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 at);

    @Inject(method = "setup", at = @At("TAIL"))
    private void witherrequiem$film(BlockGetter level, Entity entity, boolean third, boolean mirrored, float partial, CallbackInfo ci) {
        var shot = DragonCinema.shot(partial);
        if (shot == null) return;
        detached = true; // so the player is in the picture
        setRotation(shot.yaw(), shot.pitch());
        setPosition(shot.at());
    }
}
