package com.witherrequiem.mixin;

import com.witherrequiem.server.Possession;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Experience orbs do not notice a ghost inside an animal: they neither follow it nor ignore the living because of it. */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z"))
    private boolean witherrequiem$notFollowed(Player player) {
        return player.isSpectator() || Possession.wearsBody(player);
    }
    @Redirect(method = "scanForEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/Entity;D)Lnet/minecraft/world/entity/player/Player;"))
    private Player witherrequiem$theLiving(Level level, Entity orb, double reach) {
        return level.getNearestPlayer(orb.getX(), orb.getY(), orb.getZ(), reach, e -> e instanceof Player p && !p.isSpectator() && !Possession.wearsBody(p));
    }
}
