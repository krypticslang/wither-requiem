package com.witherrequiem.mixin;

import com.witherrequiem.server.Possession;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A ghost inside an animal does not make monsters appear around it. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Redirect(method = "playerIsCloseEnoughForSpawning", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSpectator()Z"))
    private boolean witherrequiem$ghostsDoNotSpawn(ServerPlayer player) {
        return player.isSpectator() || Possession.isPossessing(player);
    }
}
