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
        long nextSpecial, nextHit, nextHands; int fuse = -1, powerTotal, draw = -1;
        boolean dance;
        Ride(EntityType<?> type, CompoundTag saved, Mob shape, GameType returnMode, long now) {
            this.type = type; this.saved = saved; this.shape = shape; this.returnMode = returnMode; until = now + DURATION;
        }
    }

    public static boolean isPossessing(Player player) { return player instanceof ServerPlayer p && ACTIVE.containsKey(p.getUUID()); }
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
        var key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (key != null && BLOCKED_MODS.contains(key.getNamespace())) return false;
        if (mob.hasCustomName() || mob.isPassenger() || mob.isVehicle() || mob.isLeashed() || mob instanceof AbstractVillager) return false;
        if (mob instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame()) return false;
        if (mob instanceof AbstractHorse horse && horse.isTamed()) return false;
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
        if (ghost.getInventory().selected != 0) {
            ghost.getInventory().selected = 0;
            ghost.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        }
        for (var slot : GEAR) {
            ItemStack want = slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND && shape instanceof net.minecraft.world.entity.monster.EnderMan em && em.getCarriedBlock() != null
                    ? new ItemStack(em.getCarriedBlock().getBlock()) : shape.getItemBySlot(slot), have = slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND
                    ? ghost.getInventory().getItem(0) : ghost.getItemBySlot(slot);
            if (!ItemStack.matches(want, have) && have.getItem() != want.getItem()) { put(ghost, slot, want.copy()); changed = true; }
        }
        for (int i = 1; i < 9; i++) if (!ghost.getInventory().getItem(i).isEmpty()) { ghost.getInventory().setItem(i, ItemStack.EMPTY); changed = true; }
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
        } else {
            var ability = MobPower.ability(r.shape);
            if (ability == null) { r.nextSpecial = now + 4; return; }
            used = PossessedPowers.ability(ghost, r.shape, ability); cooldown = ability.getCooldown(r.shape);
        }
        r.nextSpecial = now + (used ? cooldown : 4);
        r.powerTotal = used ? cooldown : 0;
        if (used) { animate(ghost); GhostPerks.sync(ghost); }
    }
    /** Tells everyone who sees the body to play its move's animation on their copy of the animal. */
    private static void animate(ServerPlayer ghost) {
        com.witherrequiem.net.Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> ghost), new com.witherrequiem.net.Net.SpiritVisual(ghost.getId(), 4, 1));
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
        float yaw = ghost.getYRot();
        internal = true;
        try {
            PlayerShape.updateShapes(ghost, null);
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
        mob.getPersistentData().putBoolean(CURSED, true);
        addHunt(mob);
        if (!level.addFreshEntity(mob)) return;
        if (died) mob.kill();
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
            ghost.getFoodData().setFoodLevel(20);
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
        keepGear(ghost, r.shape);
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
    /** Returns how many ticks until the second move can be used again. */
    private static int secondary(ServerPlayer ghost, Ride r) {
        if (r.shape instanceof net.minecraft.world.entity.monster.EnderMan ender) return enderHands(ghost, ender) ? 8 : 6;
        if (r.shape instanceof net.minecraft.world.entity.monster.Witch && ghost.getHealth() < ghost.getMaxHealth()) { // the witch drinks a healing potion
            ghost.heal(8);
            ghost.serverLevel().playSound(null, ghost.blockPosition(), SoundEvents.WITCH_DRINK, ghost.getSoundSource(), 1, 1);
            ghost.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, ghost.getX(), ghost.getY() + ghost.getBbHeight() * .8, ghost.getZ(), 5, .3, .3, .3, 0);
            return 400;
        }
        if (r.shape instanceof net.minecraft.world.entity.monster.Witch) GhostPerks.feedback(ghost, "healthy");
        return 10;
    }
    static boolean hands(ServerPlayer p) {
        Ride r = ACTIVE.get(p.getUUID());
        return r != null && r.shape instanceof net.minecraft.world.entity.monster.EnderMan ender && enderHands(p, ender);
    }
    @SubscribeEvent public static void rightItem(PlayerInteractEvent.RightClickItem e) { if (mine(e.getEntity()) && !(e.getItemStack().getItem() instanceof ShieldItem)) e.setCanceled(true); }
    @SubscribeEvent public static void leftBlock(PlayerInteractEvent.LeftClickBlock e) { if (mine(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void entityUse(PlayerInteractEvent.EntityInteract e) { if (mine(e.getEntity())) e.setCanceled(true); }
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
        if (r != null) e.setAmount(Math.max(e.getAmount(), strength(r.shape, e.getEntity())));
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
    @SubscribeEvent public static void drops(LivingDropsEvent e) { if (e.getEntity() instanceof Mob m && cursed(m)) e.setCanceled(true); }
    @SubscribeEvent public static void xpDrop(LivingExperienceDropEvent e) { if (e.getEntity() instanceof Mob m && cursed(m)) e.setDroppedExperience(0); }
    private Possession() {}
}
