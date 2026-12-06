package com.witherrequiem;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.*;

public enum MobPower {
    FUSE("fuse", 30), TELEPORT("teleport", 60), FIREBALL("fireball", 40), RANGED("ranged", 30), NONE("", 0);

    public final String id;
    public final int cooldown;
    MobPower(String id, int cooldown) { this.id = id; this.cooldown = cooldown; }

    public static MobPower of(Mob mob) {
        if (mob instanceof Creeper) return FUSE;
        if (mob instanceof EnderMan) return TELEPORT;
        if (mob instanceof Ghast || mob instanceof Blaze) return FIREBALL;
        if (mob instanceof Drowned && !mob.isHolding(Items.TRIDENT)) return NONE;
        if (mob instanceof AbstractSkeleton && !mob.isHolding(stack -> stack.getItem() instanceof BowItem)) return NONE;
        if (mob instanceof CrossbowAttackMob && !mob.isHolding(stack -> stack.getItem() instanceof CrossbowItem)) return NONE;
        return mob instanceof RangedAttackMob ? RANGED : NONE;
    }
}
