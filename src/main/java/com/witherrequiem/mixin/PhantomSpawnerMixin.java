package com.witherrequiem.mixin;

import com.witherrequiem.server.Possession;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The dead do not lose sleep: no phantoms come for a ghost inside an animal. */
@Mixin(PhantomSpawner.class)
public abstract class PhantomSpawnerMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"))
    private boolean witherrequiem$stillDead(ServerPlayer player) {
        return player.isSpectator() || Possession.isPossessing(player);
    }
}
