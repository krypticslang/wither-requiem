package com.witherrequiem.mixin;

import com.witherrequiem.server.Possession;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A ghost inside an animal is still a ghost: it must not hold the night back. */
@Mixin(SleepStatus.class)
public abstract class SleepStatusMixin {
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"))
    private boolean witherrequiem$ghostsDoNotCount(ServerPlayer player) {
        return player.isSpectator() || Possession.isPossessing(player);
    }
}
