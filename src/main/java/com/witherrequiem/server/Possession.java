package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.witherrequiem.MobPower;
import com.witherrequiem.entity.SpectralDecoy;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import tocraft.walkers.api.PlayerShape;
import tocraft.walkers.api.blacklist.EntityBlacklist;
import java.util.*;

/**
 * Ghost possession. The ghost becomes the animal: it takes its body, hitbox, movement and attacks,
 * walks around in adventure mode (so it cannot place or break blocks) and returns to spectator
 * when the time runs out, it is released, or the body is destroyed.
 */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class Possession {
    private static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation("witherrequiem", "possession_immune"));
    private static final String CURSED = "witherrequiem.possessed", MARK = "witherrequiem.morphReturnMode", BODY = "witherrequiem.morphBody", CARRY = "witherrequiem.morphCarry", STASH = "witherrequiem.morphStash";
    /** Boss-fight mods whose creatures must never be possessed, whatever their type. */
    private static final Set<String> BLOCKED_MODS = Set.of("witherstormmod", "wither_storm_tweaks");
    public static final int DURATION = 3 * 60 * 20;
    private static final int FUSE_TICKS = 30;
    private static final Map<UUID, Ride> ACTIVE = new HashMap<>();
    /** True only while this class itself changes the game mode or the body, so the guards let it through. */
    private static boolean internal;

    private static final class Ride {
        final EntityType<?> type; final CompoundTag saved; final Mob shape; final GameType returnMode; final long until;
        long nextSpecial, nextHit, nextHands; int fuse = -1, powerTotal, draw = -1, charge;
        boolean dance;
        Ride(EntityType<?> type, CompoundTag saved, Mob shape, GameType returnMode, long now) {
            this.type = type; this.saved = saved; this.shape = shape; this.returnMode = returnMode; until = now + DURATION;
        }
    }

    public static boolean isPossessing(Player player) { return player instanceof ServerPlayer p && ACTIVE.containsKey(p.getUUID()); }
    /** The body a ghost is wearing, or null. */
    static Mob shapeOf(ServerPlayer ghost) { Ride r = ACTIVE.get(ghost.getUUID()); return r == null ? null : r.shape; }
    static boolean active(ServerPlayer ghost) { return ACTIVE.containsKey(ghost.getUUID()); }
    /** The client only needs to know that the body is its own; it renders itself as the animal. */
    static int entityId(ServerPlayer ghost) { return active(ghost) ? ghost.getId() : -1; }
    static int remaining(ServerPlayer ghost) {
        Ride ride = ACTIVE.get(ghost.getUUID());
        return ride == null ? 0 : (int)Math.max(0, ride.until - ghost.server.overworld().getGameTime());
    }
    public static boolean changingBody() { return internal; }
    static boolean cursed(Mob mob) { return mob.getPersistentData().getBoolean(CURSED); }

    /** Pets, named animals, villagers, raiders and anything attached to something else stay out of reach. */
    static boolean possessable(Mob mob) {
        if (mob instanceof com.witherrequiem.entity.Mango) return false; // not for anything in the world
        var key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (key != null && BLOCKED_MODS.contains(key.getNamespace())) return false;
        if (mob.hasCustomName() || mob.isPassenger() || mob.isVehicle() || mob.isLeashed() || mob instanceof AbstractVillager) return false;
        if (mob instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame()) return false;
        return !(mob instanceof Raider raider && raider.getCurrentRaid() != null);
    }
    /** What the ghost's screen may offer as a body: the same rules start() applies, without the ones only the server can know. */
    public static boolean candidate(Mob mob) {
        return mob.isAlive() && !(mob instanceof SpectralDecoy) && possessable(mob) && !mob.getType().is(IMMUNE) && !Storms.isStorm(mob);
    }
    static boolean start(ServerPlayer ghost, Mob mob) {
        if (active(ghost) || !ghost.isSpectator() || !mob.isAlive() || mob instanceof SpectralDecoy || !possessable(mob)
                || mob.getType().is(IMMUNE) || Storms.isStorm(mob) || EntityBlacklist.isBlacklisted(mob.getType())) return false;
        ServerLevel level = ghost.serverLevel();
        if (mob.level() != level) return false;
        mob.ejectPassengers();
        mob.stopRiding();
        CompoundTag saved = new CompoundTag();
        mob.saveWithoutId(saved);
        if (!(mob.getType().create(level) instanceof Mob shape)) return false;
        shape.load(saved);
        shape.setUUID(UUID.randomUUID());
        if (shape instanceof net.minecraft.world.entity.monster.EnderMan em) em.setCarriedBlock(null); // the animal's own block returns with its body
        GameType returnMode = ghost.gameMode.getGameModeForPlayer();
        boolean ok;
        internal = true;
        try {
            ghost.setCamera(ghost);
            ghost.teleportTo(level, mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0);
            ok = ghost.setGameMode(GameType.ADVENTURE);
            if (ok && !PlayerShape.updateShapes(ghost, shape)) {
                ghost.setGameMode(returnMode);
                ok = false;
            }
        } finally { internal = false; }
        if (!ok) return false;
        PossessedLife.health(ghost, shape);
        if (PossessedLife.alwaysFlies(shape)) ghost.teleportTo(level, ghost.getX(), ghost.getY() + 1, ghost.getZ(), ghost.getYRot(), ghost.getXRot()); // airborne, not sunk into the floor
        PossessedLife.takeOff(ghost, shape);
        float ratio = mob.getMaxHealth() > 0 ? mob.getHealth() / mob.getMaxHealth() : 1;
        ghost.setHealth(Math.max(1, ghost.getMaxHealth() * ratio));
        markPersisted(ghost, returnMode);
        keepBody(ghost, mob.getType(), saved);
        giveGear(ghost, shape);
        // Achievements are for the living: nothing is earned from inside an animal.
        ghost.getAdvancements().stopListening();
        PerkFx.possession(mob, true);
        mob.discard();
        ACTIVE.put(ghost.getUUID(), new Ride(mob.getType(), saved, shape, returnMode, level.getServer().overworld().getGameTime()));
        return true;
    }
    private static final net.minecraft.world.entity.EquipmentSlot[] GEAR = net.minecraft.world.entity.EquipmentSlot.values();
    static void tickFor(ServerPlayer ghost) { Ride r = ACTIVE.get(ghost.getUUID()); if (r != null) ride(ghost, r, ghost.server.overworld().getGameTime()); }
    private static void put(ServerPlayer ghost, net.minecraft.world.entity.EquipmentSlot slot, ItemStack stack) {
        if (slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND) ghost.getInventory().setItem(0, stack);
        else ghost.setItemSlot(slot, stack);
    }
    /**
     * The animal's own equipment (weapon, bow, trident, armor) becomes what the body wears and holds, so everybody sees it and
     * it works like in vanilla. The ghost's own inventory is kept aside and comes back when the possession ends.
     */
    private static void giveGear(ServerPlayer ghost, Mob shape) {
        var saved = persisted(ghost);
        if (!saved.contains(STASH)) saved.put(STASH, ghost.getInventory().save(new net.minecraft.nbt.ListTag()));
        ghost.getInventory().clearContent();
        ghost.getInventory().selected = 0;
        for (var slot : GEAR) put(ghost, slot, shape.getItemBySlot(slot).copy());
        ghost.inventoryMenu.broadcastChanges();
    }
    /** The slot is locked: whatever the player scrolls, swaps or drops, the body keeps holding what the animal holds. */
    private static void keepGear(ServerPlayer ghost, Mob shape) {
        boolean changed = false;
        // A witch's hotbar is her bag of bottles: whichever is picked is the one in her hand.
        int bag = shape instanceof net.minecraft.world.entity.monster.Witch ? PossessedPowers.BOTTLES.size() : 1;
        for (int i = 0; bag > 1 && i < bag; i++)
            if (!ItemStack.matches(ghost.getInventory().getItem(i), PossessedPowers.bottle(i))) { ghost.getInventory().setItem(i, PossessedPowers.bottle(i)); changed = true; }
        if (bag > 1) shape.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, PossessedPowers.bottle(Math.min(ghost.getInventory().selected, bag - 1)));
        if (ghost.getInventory().selected >= bag) {
            ghost.getInventory().selected = 0;
            ghost.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        }
        for (var slot : GEAR) {
            if (bag > 1 && slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND) continue;
            ItemStack want = slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND && shape instanceof net.minecraft.world.entity.monster.EnderMan em && em.getCarriedBlock() != null
                    ? new ItemStack(em.getCarriedBlock().getBlock()) : shape.getItemBySlot(slot), have = slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND
                    ? ghost.getInventory().getItem(0) : ghost.getItemBySlot(slot);
            if (!ItemStack.matches(want, have) && (have.getItem() != want.getItem() || shape instanceof net.minecraft.world.entity.monster.Witch)) { put(ghost, slot, want.copy()); changed = true; }
        }
        for (int i = bag; i < 9; i++) if (!ghost.getInventory().getItem(i).isEmpty()) { ghost.getInventory().setItem(i, ItemStack.EMPTY); changed = true; }
        if (changed) ghost.inventoryMenu.broadcastChanges();
    }
    private static void restoreInventory(ServerPlayer ghost) {
        var saved = persisted(ghost);
        if (!saved.contains(STASH)) return;
        ghost.getInventory().clearContent();
        ghost.getInventory().load(saved.getList(STASH, net.minecraft.nbt.Tag.TAG_COMPOUND));
        saved.remove(STASH);
        ghost.inventoryMenu.broadcastChanges();
    }
    private static CompoundTag persisted(ServerPlayer ghost) {
        var tag = ghost.getPersistentData();
        if (!tag.contains(Player.PERSISTED_NBT_TAG, CompoundTag.TAG_COMPOUND)) tag.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return tag.getCompound(Player.PERSISTED_NBT_TAG);
    }
    /** The animal lives on disk with the ghost, so a crash or a stopped server cannot lose it. */
    private static void keepBody(ServerPlayer ghost, EntityType<?> type, CompoundTag saved) {
        CompoundTag body = new CompoundTag();
        body.putString("id", String.valueOf(EntityType.getKey(type)));
        body.put("data", saved.copy());
        persisted(ghost).put(BODY, body);
    }
    private static void markPersisted(ServerPlayer ghost, GameType mode) {
        var tag = ghost.getPersistentData();
        if (!tag.contains(Player.PERSISTED_NBT_TAG, CompoundTag.TAG_COMPOUND)) tag.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        tag.getCompound(Player.PERSISTED_NBT_TAG).putInt(MARK, mode.getId());
    }

    /** Only the special key travels now: walking, jumping, swimming, flying and attacking are the body's own. */
    public static void input(ServerPlayer ghost, int keys, float yaw, float pitch) {
        Ride r = ACTIVE.get(ghost.getUUID());
        if (r == null || (keys & 192) == 0 || !GhostPerks.eligible(ghost) || !ghost.isAlive()) return;
        long now = ghost.server.overworld().getGameTime();
        if (now >= r.until) return;
        r.shape.moveTo(ghost.getX(), ghost.getY(), ghost.getZ(), ghost.getYRot(), ghost.getXRot());
        r.shape.setYHeadRot(ghost.getYHeadRot());
        if ((keys & 64) != 0) { // the second move: sneak + use
            if (now >= r.nextHands) { r.nextHands = now + secondary(ghost, r); keepGear(ghost, r.shape); }
            return;
        }
        if ((keys & 128) == 0 || now < r.nextSpecial) return;
        MobPower power = MobPower.of(r.shape);
        if (power == MobPower.FUSE) {
            if (r.fuse < 0) { r.fuse = FUSE_TICKS; r.nextSpecial = now + FUSE_TICKS; r.powerTotal = FUSE_TICKS; animate(ghost); GhostPerks.sync(ghost); ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.CREEPER_PRIMED, net.minecraft.sounds.SoundSource.HOSTILE, 1, .5F); }
            return;
        }
        if (power == MobPower.DANCE) { // the parrot dances, like next to a jukebox
            r.dance = !r.dance; r.nextSpecial = now + 10; r.powerTotal = 0;
            com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> ghost), new com.witherrequiem.net.Net.SpiritVisual(ghost.getId(), 3, r.dance ? 1 : 0));
            return;
        }
        if (power == MobPower.MILK) {
            boolean shared = shareMilk(ghost);
            r.nextSpecial = now + (shared ? power.cooldown : 10); r.powerTotal = shared ? power.cooldown : 0;
            if (shared) GhostPerks.sync(ghost); else GhostPerks.feedback(ghost, "milk_none");
            return;
        }
        int drawTime = power == MobPower.RANGED ? drawTime(r.shape) : 0;
        if (drawTime > 0) { // bows, crossbows and tridents are drawn first, so the arm and the item animate
            if (r.draw >= 0) return;
            drawing = true;
            try { ghost.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND); } finally { drawing = false; }
            r.draw = drawTime; r.nextSpecial = now + drawTime + 20; r.powerTotal = drawTime + 20;
            GhostPerks.sync(ghost);
            return;
        }
        boolean used; int cooldown;
        if (power != MobPower.NONE) {
            used = PossessedPowers.use(ghost, r.shape, power); cooldown = power.cooldown;
            if (power == MobPower.FOX) { PossessedLife.rememberMouth(r.saved, r.shape); keepBody(ghost, r.type, r.saved); keepGear(ghost, r.shape); }
        } else {
            var ability = MobPower.ability(r.shape);
            if (ability == null) { r.nextSpecial = now + 4; return; }
            used = PossessedPowers.ability(ghost, r.shape, ability); cooldown = ability.getCooldown(r.shape);
        }
        if (used && power == MobPower.CHARGE) r.charge = 14;
        r.nextSpecial = now + (used ? cooldown : 4);
        r.powerTotal = used ? cooldown : 0;
        if (used) { animate(ghost); GhostPerks.sync(ghost); }
    }
    /**
     * What a bucket of milk would do, poured straight onto the survivors next to the animal: no bucket, so no iron changes hands.
     * Only bad effects that milk cures go away; the price of a ghost ability stays.
     */
    private static boolean shareMilk(ServerPlayer ghost) {
        var milk = new ItemStack(net.minecraft.world.item.Items.MILK_BUCKET);
        boolean helped = false;
        for (ServerPlayer p : ghost.serverLevel().getPlayers(p -> p != ghost && p.isAlive() && !p.isSpectator() && !active(p) && p.distanceToSqr(ghost) <= 16)) {
            var bad = p.getActiveEffects().stream().filter(e -> e.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL
                    && e.isCurativeItem(milk) && !"witherrequiem".equals(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect()).getNamespace()))
                    .map(net.minecraft.world.effect.MobEffectInstance::getEffect).toList();
            if (bad.isEmpty()) continue;
            bad.forEach(p::removeEffect);
            ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 8, .35, .5, .35, 0);
            helped = true;
        }
        if (helped) ghost.level().playSound(null, ghost.blockPosition(), SoundEvents.COW_MILK, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
        return helped;
    }
    /** Piglins stick together: a blow taken or given calls every nearby relative of the body onto the other side of it. */
    @SubscribeEvent public static void pack(LivingHurtEvent e) {
        if (e.getEntity().level().isClientSide) return;
        var attacker = e.getSource().getEntity();
        if (e.getEntity() instanceof ServerPlayer ghost && ACTIVE.containsKey(ghost.getUUID())) {
            if (attacker instanceof LivingEntity foe) rally(ghost, ACTIVE.get(ghost.getUUID()), foe);
        } else if (attacker instanceof ServerPlayer ghost && ACTIVE.containsKey(ghost.getUUID())) rally(ghost, ACTIVE.get(ghost.getUUID()), e.getEntity());
        else if (attacker instanceof Mob body) // an empty-handed swing is dealt by the worn body itself
            for (var entry : ACTIVE.entrySet()) {
                var ghost = body.level().getServer().getPlayerList().getPlayer(entry.getKey());
                if (ghost != null && entry.getValue().shape == body) rally(ghost, entry.getValue(), e.getEntity());
            }
    }
    private static void rally(ServerPlayer ghost, Ride r, LivingEntity foe) {
        boolean undead = r.shape instanceof net.minecraft.world.entity.monster.ZombifiedPiglin;
        boolean herd = r.shape instanceof net.minecraft.world.entity.raid.Raider || r.shape instanceof net.minecraft.world.entity.monster.Silverfish
                || r.shape instanceof net.minecraft.world.entity.animal.Wolf || r.shape instanceof net.minecraft.world.entity.animal.Bee || r.shape instanceof net.minecraft.world.entity.animal.PolarBear;
        if (herd) { if (foe.getType() != r.type && !(r.shape instanceof net.minecraft.world.entity.raid.Raider && foe instanceof net.minecraft.world.entity.raid.Raider)) herd(ghost, r, foe); return; }
        if (!undead && !(r.shape instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin)) return;
        if (foe == ghost || !foe.isAlive() || foe instanceof Player p && (p.isCreative() || p.isSpectator()) || SpiritCombat.hidden(foe)
                || (undead ? foe instanceof net.minecraft.world.entity.monster.ZombifiedPiglin : foe instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin)) return;
        Class<? extends Mob> kin = undead ? net.minecraft.world.entity.monster.ZombifiedPiglin.class : net.minecraft.world.entity.monster.piglin.AbstractPiglin.class;
        for (Mob ally : ghost.serverLevel().getEntitiesOfClass(kin, ghost.getBoundingBox().inflate(undead ? 32 : 20, 10, undead ? 32 : 20), m -> m.isAlive() && !m.isNoAi())) {
            if (ally instanceof net.minecraft.world.entity.monster.ZombifiedPiglin angry) { angry.setPersistentAngerTarget(foe.getUUID()); angry.startPersistentAngerTimer(); }
            ally.setTarget(foe);
            if (ally.getBrain().checkMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET, net.minecraft.world.entity.ai.memory.MemoryStatus.REGISTERED))
                ally.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET, foe);
        }
    }
    private static void herd(ServerPlayer ghost, Ride r, LivingEntity foe) {
        if (foe == ghost || !foe.isAlive() || foe instanceof Player p && (p.isCreative() || p.isSpectator()) || SpiritCombat.hidden(foe)) return;
        for (Mob ally : ghost.serverLevel().getEntitiesOfClass(Mob.class, ghost.getBoundingBox().inflate(20, 8, 20),
                m -> (m.getType() == r.type || r.shape instanceof net.minecraft.world.entity.raid.Raider && m instanceof net.minecraft.world.entity.raid.Raider) && m.isAlive() && !m.isNoAi() && !(m instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame()))) {
            if (ally instanceof net.minecraft.world.entity.NeutralMob angry) { angry.setPersistentAngerTarget(foe.getUUID()); angry.startPersistentAngerTimer(); }
            ally.setTarget(foe);
        }
    }
    /** Tells everyone who sees the body to play its move's animation on their copy of the animal. */
    private static void animate(ServerPlayer ghost) { animate(ghost, 4); }
    private static void animate(ServerPlayer ghost, int kind) {
        com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> ghost), new com.witherrequiem.net.Net.SpiritVisual(ghost.getId(), kind, 1));
    }
    /**
     * Like a vanilla enderman: it may only carry what endermen carry (dirt, sand, flowers, mushrooms and so on, never anything with
     * contents), and it sets the block down where vanilla would allow it. The block is kept with the ghost, so it is never lost.
     */
    private static boolean enderHands(ServerPlayer ghost, net.minecraft.world.entity.monster.EnderMan shape) {
        ServerLevel level = ghost.serverLevel();
        Vec3 eye = ghost.getEyePosition(), end = eye.add(ghost.getViewVector(1).scale(4.5));
        var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, ghost));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) { GhostPerks.feedback(ghost, "grab_aim"); return false; }
        var pos = hit.getBlockPos(); var state = level.getBlockState(pos); var carried = shape.getCarriedBlock();
        if (carried == null) {
            // What vanilla endermen carry, plus any plain solid block that is easy to break: this is a toy, so stone and planks are fair game.
            boolean plain = net.minecraft.world.level.block.Block.isShapeFullBlock(state.getShape(level, pos)) && state.getDestroySpeed(level, pos) >= 0 && state.getDestroySpeed(level, pos) <= 3 && !state.is(net.minecraft.tags.BlockTags.WITHER_IMMUNE);
            if (!(state.is(net.minecraft.tags.BlockTags.ENDERMAN_HOLDABLE) || plain) || level.getBlockEntity(pos) != null || !level.mayInteract(ghost, pos)) { GhostPerks.feedback(ghost, "cannot_grab"); return false; }
            level.removeBlock(pos, false);
            level.playSound(null, pos, state.getSoundType().getBreakSound(), net.minecraft.sounds.SoundSource.BLOCKS, .7F, 1F);
            shape.setCarriedBlock(state);
            persisted(ghost).put(CARRY, net.minecraft.nbt.NbtUtils.writeBlockState(state));
        } else {
            var at = pos.relative(hit.getDirection());
            var placed = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(carried, level, at);
            if (!level.getBlockState(at).canBeReplaced() || !placed.canSurvive(level, at) || !level.mayInteract(ghost, at)
                    || !level.isUnobstructed(placed, at, net.minecraft.world.phys.shapes.CollisionContext.empty())) { GhostPerks.feedback(ghost, "cannot_place"); return false; }
            level.setBlock(at, placed, 3);
            level.playSound(null, at, placed.getSoundType().getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, .7F, 1F);
            shape.setCarriedBlock(null);
            persisted(ghost).remove(CARRY);
        }
        PlayerShape.sync(ghost);
        return true;
    }
    private static void dropCarried(ServerLevel level, net.minecraft.world.level.block.state.BlockState state, Vec3 at) {
        net.minecraft.world.level.block.Block.popResource(level, net.minecraft.core.BlockPos.containing(at), new net.minecraft.world.item.ItemStack(state.getBlock()));
    }
    static int powerLeft(ServerPlayer ghost) {
        Ride r = ACTIVE.get(ghost.getUUID());
        return r == null ? 0 : (int)Math.max(0, r.nextSpecial - ghost.server.overworld().getGameTime());
    }
    static int powerMax(ServerPlayer ghost) { Ride r = ACTIVE.get(ghost.getUUID()); return r == null ? 0 : r.powerTotal; }

    static void release(ServerPlayer ghost) { release(ghost, false, true); }
    /** @param died the body was destroyed; @param restoreMode false when an outside command is already changing the mode */
    private static void release(ServerPlayer ghost, boolean died, boolean restoreMode) {
        Ride r = ACTIVE.remove(ghost.getUUID());
        if (r == null) return;
        ServerLevel level = ghost.serverLevel();
        float ratio = ghost.getMaxHealth() > 0 ? ghost.getHealth() / ghost.getMaxHealth() : 1;
        Vec3 pos = ghost.position();
        if (died && r.shape instanceof net.minecraft.world.entity.animal.Fox) PossessedLife.drop(ghost, r.shape);
        PossessedLife.rememberMouth(r.saved, r.shape);
        float yaw = ghost.getYRot();
        internal = true;
        try {
            PlayerShape.updateShapes(ghost, null);
            PossessedLife.knockback(ghost, 0);
            if (restoreMode) ghost.setGameMode(r.returnMode);
            ghost.setHealth(ghost.getMaxHealth());
        } finally { internal = false; }
        persisted(ghost).remove(MARK);
        persisted(ghost).remove(BODY);
        persisted(ghost).remove(CARRY);
        ghost.stopUsingItem();
        if (r.dance) com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> ghost), new com.witherrequiem.net.Net.SpiritVisual(ghost.getId(), 3, 0));
        restoreInventory(ghost);
        if (r.shape instanceof net.minecraft.world.entity.monster.EnderMan em && em.getCarriedBlock() != null) dropCarried(level, em.getCarriedBlock(), pos);
        ghost.getAdvancements().reload(ghost.server.getAdvancements());
        giveBodyBack(level, r.type, r.saved, pos, yaw, ratio, died);
        if (!died) PerkFx.possession(ghost, false);
        GhostPerks.sync(ghost);
    }
    private static void giveBodyBack(ServerLevel level, EntityType<?> type, CompoundTag saved, Vec3 pos, float yaw, float ratio, boolean died) {
        if (!(type.create(level) instanceof Mob mob)) return;
        mob.load(saved.copy());
        mob.setUUID(UUID.randomUUID());
        mob.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        mob.setHealth(Math.max(1, mob.getMaxHealth() * ratio));
        // Somebody's mount is only borrowed: it never turns on the players, keeps its saddle and survives losing the body.
        boolean owned = mob instanceof AbstractHorse horse && horse.isTamed();
        if (owned) { if (died) mob.setHealth(1); }
        else { mob.getPersistentData().putBoolean(CURSED, true); addHunt(mob); }
        if (!level.addFreshEntity(mob)) return;
        if (died && !owned) mob.kill();
    }

    private static void explode(ServerPlayer ghost, Ride r) {
        ServerLevel level = ghost.serverLevel();
        Vec3 at = ghost.position().add(0, ghost.getBbHeight() * .5, 0);
        float power = r.shape instanceof Creeper creeper && creeper.isPowered() ? 6 : 3;
        release(ghost, true, true);
        level.explode(null, at.x, at.y, at.z, power, Level.ExplosionInteraction.MOB);
    }

    private static boolean live(ServerPlayer ghost, Ride r, long now) {
        return now < r.until && ghost.isAlive() && GhostPerks.eligible(ghost) && ghost.gameMode.getGameModeForPlayer() == GameType.ADVENTURE;
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.START || ACTIVE.isEmpty()) return;
        MinecraftServer server = e.getServer();
        long now = server.overworld().getGameTime();
        for (UUID id : List.copyOf(ACTIVE.keySet())) {
            ServerPlayer ghost = server.getPlayerList().getPlayer(id);
            Ride r = ACTIVE.get(id);
            if (r == null) continue;
            if (ghost == null) { ACTIVE.remove(id); continue; }
            if (!live(ghost, r, now)) { release(ghost, false, ghost.isAlive()); continue; }
            // Fed enough to run, never enough to heal on its own: a body mends only the way that animal would.
            ghost.getFoodData().setFoodLevel(17);
            ghost.setCamera(ghost);
            ride(ghost, r, now);
        }
    }

    // --- The body is an animal: no blocks, no items, no hurting survivors, and mobs leave it alone. ---
    private static boolean mine(Player p) { return isPossessing(p); }
    @SubscribeEvent public static void rightBlock(PlayerInteractEvent.RightClickBlock e) { if (mine(e.getEntity())) e.setCanceled(true); }
    private static boolean drawing;
    private static int drawTime(Mob shape) {
        var item = shape.getMainHandItem().getItem();
        return item instanceof net.minecraft.world.item.TridentItem ? 10 : item instanceof net.minecraft.world.item.CrossbowItem ? 25 : item instanceof net.minecraft.world.item.BowItem ? 20 : 0;
    }
    /** Everything that runs every tick while a body is ridden. */
    private static void ride(ServerPlayer ghost, Ride r, long now) {
        if (PossessedLife.grab(ghost, r.shape)) { PossessedLife.rememberMouth(r.saved, r.shape); keepBody(ghost, r.type, r.saved); GhostPerks.sync(ghost); }
        // The library starts the body using what the ghost uses but never stops it: a body left mid-sip slurps forever.
        if (!ghost.isUsingItem() && r.shape.isUsingItem()) r.shape.stopUsingItem();
        if (r.charge > 0) charge(ghost, r);
        passives(ghost, r, now);
        keepGear(ghost, r.shape);
        if (PossessedLife.alwaysFlies(r.shape) && !ghost.getAbilities().flying) PossessedLife.takeOff(ghost, r.shape);
        if (now % 20 == 0) {
            r.shape.moveTo(ghost.getX(), ghost.getY(), ghost.getZ(), ghost.getYRot(), ghost.getXRot());
            PossessedLife.neighbours(ghost, r.shape, hunter -> { REVENGE.put(hunter.getUUID(), now + 100); hunter.setTarget(ghost); });
        }
        if (r.fuse >= 0) {
            PerkFx.fuse(ghost.serverLevel(), ghost.position(), r.shape instanceof Creeper c && c.isPowered() ? 6 : 3, r.fuse);
            if (--r.fuse < 0) explode(ghost, r);
        }
        if (r.draw > 0 && --r.draw == 0) {
            ghost.stopUsingItem(); r.draw = -1;
            PossessedPowers.use(ghost, r.shape, MobPower.RANGED);
        }
        if (now % 200 == 0) REVENGE.values().removeIf(until -> until <= now); // forget old grudges
        if (r.dance && now % 40 == 0) com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> ghost), new com.witherrequiem.net.Net.SpiritVisual(ghost.getId(), 3, 1));
    }
    /** What the animal does without being asked: a dolphin lends its grace to swimmers, a snow golem leaves snow behind. */
    private static void passives(ServerPlayer ghost, Ride r, long now) {
        if (r.shape instanceof net.minecraft.world.entity.animal.Dolphin && ghost.isInWater() && now % 40 == 0)
            for (ServerPlayer swimmer : ghost.serverLevel().getPlayers(p -> p != ghost && p.isSwimming() && !p.isSpectator() && p.distanceToSqr(ghost) < 100))
                swimmer.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DOLPHINS_GRACE, 100));
        if (r.shape instanceof net.minecraft.world.entity.animal.SnowGolem && ghost.onGround()
                && ghost.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            var at = ghost.blockPosition();
            var snow = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState();
            if (ghost.level().getBlockState(at).isAir() && ghost.level().getBiome(at).value().getBaseTemperature() < .8F && snow.canSurvive(ghost.level(), at))
                ghost.level().setBlockAndUpdate(at, snow);
        }
    }
    /** A guardian's spikes prick whoever strikes it by hand. */
    @SubscribeEvent public static void spikes(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getSource().getDirectEntity() instanceof LivingEntity attacker) || attacker == p) return;
        Ride r = ACTIVE.get(p.getUUID());
        if (r != null && r.shape instanceof net.minecraft.world.entity.monster.Guardian) attacker.hurt(p.damageSources().thorns(p), 2);
    }
    /** While the charge lasts, the first creature run into is tossed like a hoglin tosses it. */
    private static void charge(ServerPlayer ghost, Ride r) {
        r.charge--;
        Vec3 ahead = Vec3.directionFromRotation(0, ghost.getYRot()).scale(.8);
        for (LivingEntity victim : ghost.level().getEntitiesOfClass(LivingEntity.class, ghost.getBoundingBox().move(ahead).inflate(.3),
                v -> v != ghost && v.isAlive() && !(v instanceof Player) && !SpiritCombat.hidden(v))) {
            strike(ghost, r, victim, true);
            r.charge = 0;
            return;
        }
    }
    /** Returns how many ticks until the second move can be used again. */
    private static int secondary(ServerPlayer ghost, Ride r) {
        if (r.shape instanceof net.minecraft.world.entity.animal.Fox) { PossessedLife.drop(ghost, r.shape); PossessedLife.rememberMouth(r.saved, r.shape); keepBody(ghost, r.type, r.saved); return 10; }
        if (r.shape instanceof net.minecraft.world.entity.animal.goat.Goat) { PossessedPowers.ram(ghost); animate(ghost); return 200; }
        if (r.shape instanceof net.minecraft.world.entity.monster.Witch) return PossessedPowers.drink(ghost);
        if (r.shape instanceof net.minecraft.world.entity.monster.Evoker) { boolean cast = PossessedPowers.vexes(ghost); if (cast) animate(ghost); return cast ? 600 : 10; }
        if (r.shape instanceof net.minecraft.world.entity.animal.Parrot) { PossessedPowers.mimic(ghost); return 40; }
        if (r.shape instanceof net.minecraft.world.entity.monster.Illusioner) { PossessedPowers.mirror(ghost); animate(ghost); return 600; }
        if (r.shape instanceof net.minecraft.world.entity.monster.EnderMan ender) return enderHands(ghost, ender) ? 8 : 6;
        return 10;
    }
    static boolean hands(ServerPlayer p) {
        Ride r = ACTIVE.get(p.getUUID());
        return r != null && r.shape instanceof net.minecraft.world.entity.monster.EnderMan ender && enderHands(p, ender);
    }
    @SubscribeEvent public static void rightItem(PlayerInteractEvent.RightClickItem e) { if (mine(e.getEntity()) && !(e.getItemStack().getItem() instanceof ShieldItem)) e.setCanceled(true); }
    @SubscribeEvent public static void leftBlock(PlayerInteractEvent.LeftClickBlock e) { if (mine(e.getEntity())) e.setCanceled(true); }
    /** Either side: whether this player is inside an animal (the client only sees the shape). */
    public static boolean wearsBody(Player p) {
        return p instanceof ServerPlayer ? isPossessing(p) : tocraft.walkers.api.PlayerShape.getCurrentShape(p) instanceof Mob;
    }
    @SubscribeEvent public static void entityUse(PlayerInteractEvent.EntityInteract e) {
        if (mine(e.getEntity())) e.setCanceled(true);
        else if (e.getEntity() instanceof ServerPlayer friend && e.getTarget() instanceof ServerPlayer ghost && feed(friend, ghost, e.getHand())) {
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }
    /** Iron for an iron golem, its own food for an animal: the same way the real one is healed. */
    static boolean feed(ServerPlayer friend, ServerPlayer ghost, net.minecraft.world.InteractionHand hand) {
        Ride r = ACTIVE.get(ghost.getUUID());
        if (r == null || friend.isSpectator() || ghost.getHealth() >= ghost.getMaxHealth()) return false;
        ItemStack held = friend.getItemInHand(hand);
        float heal;
        if (r.shape instanceof net.minecraft.world.entity.animal.IronGolem) heal = held.is(net.minecraft.world.item.Items.IRON_INGOT) ? 25 : 0;
        else if (r.shape instanceof net.minecraft.world.entity.animal.Animal animal && animal.isFood(held)) {
            var food = held.getItem().getFoodProperties(held, ghost);
            heal = food == null ? 2 : food.getNutrition();
        } else heal = 0;
        if (heal <= 0) return false;
        ghost.heal(heal);
        if (!friend.getAbilities().instabuild) held.shrink(1);
        ghost.level().playSound(null, ghost.blockPosition(), r.shape instanceof net.minecraft.world.entity.animal.IronGolem ? SoundEvents.IRON_GOLEM_REPAIR : SoundEvents.GENERIC_EAT, ghost.getSoundSource(), 1, 1);
        return true;
    }
    @SubscribeEvent public static void entityUseAt(PlayerInteractEvent.EntityInteractSpecific e) { if (mine(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void place(BlockEvent.EntityPlaceEvent e) { if (e.getEntity() instanceof Player p && mine(p)) e.setCanceled(true); }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e) { if (mine(e.getPlayer())) e.setCanceled(true); }
    @SubscribeEvent public static void pickup(EntityItemPickupEvent e) { if (mine(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void xp(PlayerXpEvent.PickupXp e) { if (mine(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void useItem(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start e) {
        if (e.getEntity() instanceof Player p && mine(p) && !drawing && !(e.getItem().getItem() instanceof ShieldItem)) e.setCanceled(true);
    }
    @SubscribeEvent public static void toss(ItemTossEvent e) { if (mine(e.getPlayer())) e.setCanceled(true); }
    /** A blow from inside an animal is worth the animal's own strength plus its weapon, never just a person's fist. */
    @SubscribeEvent(priority = EventPriority.HIGH) public static void inherited(LivingHurtEvent e) {
        if (!(e.getSource().getDirectEntity() instanceof ServerPlayer p) || p == e.getEntity() || !e.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;
        Ride r = ACTIVE.get(p.getUUID());
        if (r == null) return;
        e.setAmount(Math.max(e.getAmount(), strength(r.shape, e.getEntity())));
        if (r.shape instanceof net.minecraft.world.entity.monster.WitherSkeleton)
            e.getEntity().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 200), p);
    }
    /** A witch shrugs off most magic. */
    @SubscribeEvent public static void witchSkin(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !e.getSource().is(net.minecraft.tags.DamageTypeTags.WITCH_RESISTANT_TO)) return;
        Ride r = ACTIVE.get(p.getUUID());
        if (r != null && r.shape instanceof net.minecraft.world.entity.monster.Witch) e.setAmount(e.getAmount() * .15F);
    }
    /** The animal's attack damage with what it holds (a sword, an axe, sharpness included); 0 for one that never attacks. */
    private static float strength(Mob shape, LivingEntity victim) {
        var attribute = shape.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        double damage = attribute == null ? 0 : attribute.getValue();
        var weapon = shape.getMainHandItem();
        for (var modifier : weapon.getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).get(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE))
            if (modifier.getOperation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION) damage += modifier.getAmount();
        return (float)damage + net.minecraft.world.item.enchantment.EnchantmentHelper.getDamageBonus(weapon, victim.getMobType());
    }
    /**
     * Empty-handed the body uses its natural attack (a hoglin's toss, a zombie's hit); with the animal's own weapon in the hand it
     * hits like that weapon. Never faster than a creature could.
     */
    @SubscribeEvent(priority = EventPriority.HIGH) public static void attack(net.minecraftforge.event.entity.player.AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !active(p)) return;
        Ride r = ACTIVE.get(p.getUUID());
        if (r == null) return;
        long now = p.server.overworld().getGameTime();
        if (now < r.nextHit) { e.setCanceled(true); return; }
        r.nextHit = now + 12;
        animate(p, 5);
        // A hoglin hits like a hoglin (damage and the toss of vanilla), and an enderman with a block in its hands still punches like an enderman.
        boolean hoglin = r.shape instanceof net.minecraft.world.entity.monster.hoglin.Hoglin || r.shape instanceof net.minecraft.world.entity.monster.Zoglin;
        boolean carrying = r.shape instanceof net.minecraft.world.entity.monster.EnderMan em && em.getCarriedBlock() != null;
        if ((hoglin || carrying) && e.getTarget() instanceof LivingEntity target) {
            e.setCanceled(true);
            strike(p, r, target, hoglin && !r.shape.isBaby());
        }
    }
    /** The body's natural attack, credited to the ghost: the animal's own damage and, for hoglins, vanilla's random upward toss. */
    private static void strike(ServerPlayer ghost, Ride r, LivingEntity target, boolean toss) {
        float damage = (float)r.shape.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (toss && (int)damage > 0) damage = damage / 2 + ghost.getRandom().nextInt((int)damage);
        if (damage <= 0) damage = 1;
        if (!target.hurt(ghost.damageSources().playerAttack(ghost), damage)) return;
        ghost.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        animate(ghost);
        if (!toss) return;
        double d2 = r.shape.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (d2 <= 0) return;
        var rnd = ghost.getRandom();
        Vec3 push = new Vec3(target.getX() - ghost.getX(), 0, target.getZ() - ghost.getZ()).normalize().scale(d2 * (rnd.nextFloat() * .5F + .2F)).yRot((float)Math.toRadians(rnd.nextInt(21) - 10));
        target.push(push.x, d2 * rnd.nextFloat() * .5, push.z);
        target.hurtMarked = true;
        ghost.level().playSound(null, target.blockPosition(), SoundEvents.HOGLIN_ATTACK, ghost.getSoundSource(), 1, 1);
    }
    /** A hostile or neutral creature that gets hit by a possessed body fights back for a while, unless it is the same species. */
    private static final java.util.Map<UUID, Long> REVENGE = new java.util.HashMap<>();
    @SubscribeEvent public static void revenge(LivingHurtEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || !mine(p) || !(e.getEntity() instanceof Mob victim)) return;
        Ride r = ACTIVE.get(p.getUUID());
        if (r == null || victim.getType() == r.type) return;
        if (!(victim instanceof net.minecraft.world.entity.monster.Enemy || victim instanceof net.minecraft.world.entity.NeutralMob)) return;
        REVENGE.put(victim.getUUID(), p.server.overworld().getGameTime() + 300);
        victim.setTarget(p);
    }
    @SubscribeEvent public static void changeTarget(LivingChangeTargetEvent e) {
        if (e.getNewTarget() instanceof Player p && mine(p) && !SpiritCombat.forced(p)) {
            Long until = REVENGE.get(e.getEntity().getUUID());
            if (until != null && p instanceof ServerPlayer sp && until > sp.server.overworld().getGameTime()) return; // it was hit: it may answer
            e.setCanceled(true);
        } // the toxin is the one thing that makes hostiles notice a possessed ghost
    }
    /** Lethal damage destroys the body, not the ghost. */
    @SubscribeEvent(priority = EventPriority.HIGH) public static void damage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !active(p)) return;
        if (e.getAmount() < p.getHealth() + p.getAbsorptionAmount()) return;
        e.setCanceled(true);
        release(p, true, true);
    }

    @SubscribeEvent public static void modeChange(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (internal || !(e.getEntity() instanceof ServerPlayer p) || !active(p)) return;
        release(p, false, false);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || active(p)) return;
        var saved = persisted(p);
        if (!saved.contains(MARK) && !saved.contains(BODY) && PlayerShape.getCurrentShape(p) == null) return;
        // The server went down while this ghost was still inside an animal. Give the ghost back its own body.
        GameType back = saved.contains(MARK) ? GameType.byId(saved.getInt(MARK)) : p.gameMode.getGameModeForPlayer();
        saved.remove(MARK);
        CompoundTag body = saved.getCompound(BODY);
        saved.remove(BODY);
        if (saved.contains(CARRY)) { // a block it was carrying when the server went down
            dropCarried(p.serverLevel(), net.minecraft.nbt.NbtUtils.readBlockState(p.level().holderLookup(net.minecraft.core.registries.Registries.BLOCK), saved.getCompound(CARRY)), p.position());
            saved.remove(CARRY);
        }
        restoreInventory(p);
        internal = true;
        try {
            PlayerShape.updateShapes(p, null);
            PossessedLife.knockback(p, 0);
            if (back == GameType.SPECTATOR) p.setGameMode(GameType.SPECTATOR);
            p.setHealth(p.getMaxHealth());
        } finally { internal = false; }
        p.getAdvancements().reload(p.server.getAdvancements());
        if (!body.isEmpty()) {
            EntityType.byString(body.getString("id")).ifPresent(type ->
                    giveBodyBack(p.serverLevel(), type, body.getCompound("data"), p.position(), p.getYRot(), 1, false));
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { if (e.getEntity() instanceof ServerPlayer p) release(p, false, true); }
    @SubscribeEvent public static void stop(ServerStoppedEvent e) { dropState(); }
    static void dropState() { ACTIVE.clear(); REVENGE.clear(); }

    // --- A released animal keeps hunting survivors, and gives nothing back when it dies. ---
    private static void addHunt(Mob mob) {
        if (mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof HuntPlayers))
            mob.goalSelector.addGoal(-1, new HuntPlayers(mob));
    }
    private static final class HuntPlayers extends Goal {
        final Mob mob; Player target; int attackDelay;
        HuntPlayers(Mob mob) { this.mob = mob; setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() {
            if (mob.getTarget() != null && SpiritCombat.forced(mob.getTarget())) return false;
            target = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 32,
                    p -> p instanceof Player player && player.isAlive() && !player.isSpectator() && !player.isCreative()
                            && !isPossessing(player) && !SpiritCombat.hidden(player));
            return valid();
        }
        private boolean valid() {
            return target != null && target.isAlive() && !target.isCreative() && !target.isSpectator()
                    && !isPossessing(target) && !SpiritCombat.hidden(target);
        }
        @Override public boolean canContinueToUse() {
            return valid() && mob.distanceToSqr(target) < 40 * 40 && mob.getTarget() == target;
        }
        @Override public void start() { mob.setTarget(target); }
        @Override public void stop() { if (mob.getTarget() == target) mob.setTarget(null); target = null; }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() {
            mob.getLookControl().setLookAt(target, 30, 30);
            if (mob.tickCount % 8 == 0) mob.getNavigation().moveTo(target, 1.2);
            if (--attackDelay <= 0 && mob.distanceToSqr(target) < Math.pow(1.7 + mob.getBbWidth() * .5, 2) && mob.hasLineOfSight(target)) {
                strike(mob, target); attackDelay = 20;
            }
        }
    }
    private static void strike(Mob mob, LivingEntity target) {
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        var damage = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (damage != null && damage.getValue() > 0) mob.doHurtTarget(target);
        else target.hurt(mob.damageSources().mobAttack(mob), 3);
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof Mob mob && cursed(mob)) addHunt(mob);
    }
    @SubscribeEvent public static void drops(LivingDropsEvent e) { if (e.getEntity() instanceof Mob m && (cursed(m) || ghostKill(m, e.getSource()))) e.setCanceled(true); }
    @SubscribeEvent public static void xpDrop(LivingExperienceDropEvent e) {
        if (e.getEntity() instanceof Mob m && (cursed(m) || ghostKill(m, m.getLastDamageSource()))) e.setDroppedExperience(0);
    }
    /** Nothing can be farmed from inside an animal. Bosses still drop: their loot is the run's, whoever lands the last blow. */
    static boolean ghostKill(Mob victim, net.minecraft.world.damagesource.DamageSource source) {
        if (victim.getType().is(IMMUNE) || Storms.isStorm(victim)) return false;
        if (victim.getKillCredit() instanceof Player p && isPossessing(p)) return true;
        var killer = source == null ? null : source.getEntity();
        return killer instanceof Player player && isPossessing(player)
                || killer != null && ACTIVE.values().stream().anyMatch(r -> r.shape == killer);
    }
    private Possession() {}
}
