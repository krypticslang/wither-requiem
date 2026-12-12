package com.witherrequiem.client;

import com.witherrequiem.mixin.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;
import tocraft.walkers.mixin.accessor.SheepAccessor;
import java.util.HashMap;
import java.util.Map;

/**
 * The animal a ghost is inside is only a picture on each client and is never ticked, so whatever its move changes on the
 * server never shows. When the move happens, the same animation is played here, tick by tick.
 */
@Mod.EventBusSubscriber(modid = "witherrequiem", value = Dist.CLIENT)
public final class ShapeActions {
    private static final Map<Integer, Integer> AGES = new HashMap<>(); // player entity id -> ticks since the move

    static void play(int player) { AGES.put(player, 0); }
    static void reset() { AGES.clear(); }
    /** A melee blow only moves the bodies that have a swing of their own. */
    static void swing(int player) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(player) instanceof Player p)) return;
        LivingEntity shape = PlayerShape.getCurrentShape(p);
        if (shape instanceof net.minecraft.world.entity.animal.IronGolem || shape instanceof Ravager || shape instanceof net.minecraft.world.entity.monster.warden.Warden) shape.handleEntityEvent((byte) 4);
        else if (shape instanceof Hoglin || shape instanceof Zoglin || shape instanceof net.minecraft.world.entity.animal.PolarBear) play(player);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || AGES.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) { AGES.clear(); return; }
        for (var it = AGES.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            LivingEntity shape = level.getEntity(entry.getKey()) instanceof Player p ? PlayerShape.getCurrentShape(p) : null;
            if (shape == null || !step(shape, entry.getValue())) it.remove();
            else entry.setValue(entry.getValue() + 1);
        }
    }
    /** Applies one tick of the animation; false once it is over (the last call puts the animal back at rest). */
    private static boolean step(LivingEntity shape, int age) {
        if (shape instanceof net.minecraft.world.entity.animal.IronGolem golem) { // holds out the poppy
            if (age == 0) golem.handleEntityEvent((byte) 11);
            if (age == 80) golem.handleEntityEvent((byte) 34);
            return age < 80;
        }
        if (shape instanceof net.minecraft.world.entity.animal.Panda panda) {
            panda.roll(age < 30);
            return age < 30;
        }
        if (shape instanceof net.minecraft.world.entity.animal.axolotl.Axolotl axolotl) {
            axolotl.setPlayingDead(age < 200);
            return age < 200;
        }
        if (shape instanceof Ravager ravager) { // the roar
            if (age == 0) ravager.handleEntityEvent((byte) 4);
            return false;
        }
        if (shape instanceof net.minecraft.world.entity.animal.PolarBear bear) { // rears up to swipe
            bear.setStanding(age < 12);
            return age < 12;
        }
        if (shape instanceof net.minecraft.world.entity.animal.goat.Goat goat) { // head low for the charge
            if (age == 0) goat.handleEntityEvent((byte) 58);
            if (age == 14) goat.handleEntityEvent((byte) 59);
            return age < 14;
        }
        if (shape instanceof Sheep sheep) { // head down, munch, head up
            ((SheepAccessor) sheep).setEatAnimationTick(Math.max(0, 40 - age));
            return age < 40;
        }
        if (shape instanceof Pufferfish fish) {
            if (age == 0) fish.setPuffState(1);
            if (age == 6) fish.setPuffState(2);
            if (age == 90) fish.setPuffState(1);
            if (age == 96) fish.setPuffState(0);
            return age < 96;
        }
        if (shape instanceof Sniffer sniffer) {
            if (age == 0) sniffer.transitionTo(Sniffer.State.DIGGING);
            if (age == 120) sniffer.transitionTo(Sniffer.State.IDLING);
            return age < 120;
        }
        if (shape instanceof SpellcasterIllager caster) { // arms up, casting
            if (age == 0) caster.getEntityData().set(SpellcasterAccessor.castingData(), (byte) 2);
            if (age == 40) caster.getEntityData().set(SpellcasterAccessor.castingData(), (byte) 0);
            return age < 40;
        }
        if (shape instanceof Ghast ghast) { // the shooting face
            ghast.setCharging(age < 20);
            return age < 20;
        }
        if (shape instanceof Hoglin hoglin) { // the head toss
            ((HoglinAttackAccessor) hoglin).setAttackAnimationRemainingTicks(Math.max(0, 10 - age));
            return age < 10;
        }
        if (shape instanceof Zoglin zoglin) {
            ((ZoglinAttackAccessor) zoglin).setAttackAnimationRemainingTicks(Math.max(0, 10 - age));
            return age < 10;
        }
        if (shape instanceof Creeper creeper) { // swells and flashes while the fuse burns
            ((CreeperSwellAccessor) creeper).setOldSwell(Math.min(30, Math.max(0, age - 1)));
            ((CreeperSwellAccessor) creeper).setSwell(age <= 34 ? Math.min(30, age) : 0);
            return age <= 34;
        }
        return false;
    }
    private ShapeActions() {}
}
