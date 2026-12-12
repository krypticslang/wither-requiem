package com.witherrequiem.server;

import com.witherrequiem.WitherRequiem;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import tocraft.walkers.api.PlayerShape;
import java.util.UUID;

/** Development checks for the possession system. They only run when the dev server enables this namespace. */
@GameTestHolder(WitherRequiem.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PossessionGameTests {
    private static final String T = "empty";

    /** A player with a real (in-memory) network channel, which the morph engine needs to sync its body. */
    private static ServerPlayer player(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test_" + UUID.randomUUID().toString().substring(0, 6)));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        player.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, player);
        BlockPos at = h.absolutePos(new BlockPos(3, 1, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        level.addNewPlayer(player);
        return player;
    }
    private static ServerPlayer ghost(GameTestHelper h) {
        ServerPlayer ghost = player(h);
        ghost.setGameMode(GameType.SPECTATOR);
        return ghost;
    }
    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type) {
        T mob = h.spawnWithNoFreeWill(type, new BlockPos(3, 1, 3));
        return mob;
    }
    private static long near(GameTestHelper h, EntityType<?> type) {
        return h.getLevel().getEntitiesOfClass(Mob.class, new AABB(h.absolutePos(new BlockPos(3, 1, 3))).inflate(3), m -> m.isAlive() && m.getType() == type).size(); // only this test's own room: neighbours may leave animals nearby
    }

    @GameTest(template = T)
    public static void possess_and_release(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        Cow cow = mob(h, EntityType.COW);
        h.assertTrue(Possession.start(ghost, cow), "possession should start");
        h.assertTrue(cow.isRemoved(), "the animal's own body is taken");
        h.assertTrue(ghost.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "adventure while possessing");
        h.assertTrue(PlayerShape.getCurrentShape(ghost) != null && PlayerShape.getCurrentShape(ghost).getType() == EntityType.COW, "body is a cow");
        h.assertTrue(Math.abs(ghost.getBbWidth() - EntityType.COW.getWidth()) < .01, "hitbox is the cow's");
        h.assertTrue(Math.abs(ghost.getMaxHealth() - 10) < .01, "health scales to the cow's");
        h.assertTrue(Possession.isPossessing(ghost), "marked as possessing");
        Possession.release(ghost);
        h.assertTrue(ghost.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "spectator again");
        h.assertTrue(PlayerShape.getCurrentShape(ghost) == null, "no body left");
        h.assertTrue(Math.abs(ghost.getMaxHealth() - 20) < .01, "own health restored");
        h.assertTrue(!Possession.isPossessing(ghost), "no longer possessing");
        h.assertTrue(near(h, EntityType.COW) == 1, "the cow is back in the world");
        h.succeed();
    }

    @GameTest(template = T)
    public static void lethal_damage_destroys_body_not_ghost(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        Zombie zombie = mob(h, EntityType.ZOMBIE);
        h.assertTrue(Possession.start(ghost, zombie), "possession should start");
        ghost.hurt(ghost.damageSources().genericKill(), 1000);
        h.assertTrue(ghost.isAlive(), "the ghost survives");
        h.assertTrue(ghost.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "back to spectator");
        h.assertTrue(PlayerShape.getCurrentShape(ghost) == null, "no body left");
        h.assertTrue(near(h, EntityType.ZOMBIE) == 0, "the body died and left nothing behind");
        h.succeed();
    }

    @GameTest(template = T)
    public static void outside_commands_cannot_morph(GameTestHelper h) {
        ServerPlayer player = player(h);
        Cow cow = mob(h, EntityType.COW);
        h.assertTrue(!PlayerShape.updateShapes(player, cow), "a swap outside possession is refused");
        h.assertTrue(PlayerShape.getCurrentShape(player) == null, "still a normal player");
        h.succeed();
    }

    @GameTest(template = T)
    public static void bosses_and_immune_mobs_are_refused(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        Creeper creeper = mob(h, EntityType.CREEPER);
        h.assertTrue(Possession.start(ghost, creeper), "a creeper is fine");
        Possession.release(ghost);
        Mob dragon = h.spawnWithNoFreeWill(EntityType.ENDER_DRAGON, new BlockPos(3, 1, 3));
        h.assertTrue(!Possession.start(ghost, dragon), "the dragon is immune");
        h.succeed();
    }

    @GameTest(template = T)
    public static void animal_body_cannot_touch_blocks_or_hurt_survivors(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        ServerPlayer survivor = player(h);
        Cow cow = mob(h, EntityType.COW);
        h.assertTrue(Possession.start(ghost, cow), "possession should start");
        BlockPos floor = h.absolutePos(new BlockPos(3, 0, 3));
        var click = new PlayerInteractEvent.RightClickBlock(ghost, InteractionHand.MAIN_HAND, floor,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        MinecraftForge.EVENT_BUS.post(click);
        h.assertTrue(click.isCanceled(), "right click on a block is refused");
        var dig = new BlockEvent.BreakEvent(h.getLevel(), floor, h.getLevel().getBlockState(floor), ghost);
        MinecraftForge.EVENT_BUS.post(dig);
        h.assertTrue(dig.isCanceled(), "breaking a block is refused");
        var place = new BlockEvent.EntityPlaceEvent(net.minecraftforge.common.util.BlockSnapshot.create(h.getLevel().dimension(), h.getLevel(), floor.above()),
                h.getLevel().getBlockState(floor), ghost);
        MinecraftForge.EVENT_BUS.post(place);
        h.assertTrue(place.isCanceled(), "placing a block is refused");
        var hit = new AttackEntityEvent(ghost, survivor);
        MinecraftForge.EVENT_BUS.post(hit);
        h.assertTrue(!hit.isCanceled(), "the animal may hit a player");
        Cow victim = mob(h, EntityType.COW);
        var hurt = new LivingHurtEvent(victim, ghost.damageSources().playerAttack(ghost), 8);
        MinecraftForge.EVENT_BUS.post(hurt);
        h.assertTrue(hurt.getAmount() == 8, "animals take the full hit too");
        var strong = new LivingHurtEvent(survivor, ghost.damageSources().playerAttack(ghost), 8);
        MinecraftForge.EVENT_BUS.post(strong);
        h.assertTrue(strong.getAmount() == 8, "players take the full hit");
        Zombie zombie = mob(h, EntityType.ZOMBIE);
        var aim = new LivingChangeTargetEvent(zombie, ghost, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(aim);
        h.assertTrue(aim.isCanceled(), "hostile mobs leave the possessed body alone");
        Possession.release(ghost);
        var after = new PlayerInteractEvent.RightClickBlock(ghost, InteractionHand.MAIN_HAND, floor,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        MinecraftForge.EVENT_BUS.post(after);
        h.assertTrue(!after.isCanceled(), "once released the ghost is not blocked by us");
        h.succeed();
    }

    @GameTest(template = T)
    public static void pets_named_and_villagers_are_refused(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        Cow named = mob(h, EntityType.COW);
        named.setCustomName(net.minecraft.network.chat.Component.literal("Margarita"));
        h.assertTrue(!Possession.start(ghost, named), "a named animal is refused");
        net.minecraft.world.entity.animal.Wolf wolf = mob(h, EntityType.WOLF);
        wolf.tame(player(h));
        h.assertTrue(!Possession.start(ghost, wolf), "a tamed pet is refused");
        Mob villager = mob(h, EntityType.VILLAGER);
        h.assertTrue(!Possession.start(ghost, villager), "a villager is refused");
        h.succeed();
    }

    @GameTest(template = T)
    public static void animal_survives_a_server_crash(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        Cow cow = mob(h, EntityType.COW);
        h.assertTrue(Possession.start(ghost, cow), "possession should start");
        Possession.dropState(); // the server dies here: only what is on disk remains
        Possession.login(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(ghost));
        h.assertTrue(ghost.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "the ghost is a ghost again");
        h.assertTrue(PlayerShape.getCurrentShape(ghost) == null, "no body left on the ghost");
        h.assertTrue(near(h, EntityType.COW) == 1, "the animal came back");
        h.succeed();
    }

    @GameTest(template = T)
    public static void animal_moves_work_and_recharge(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        net.minecraft.world.entity.animal.Chicken hen = mob(h, EntityType.CHICKEN);
        h.assertTrue(Possession.start(ghost, hen), "possession should start");
        h.assertTrue(com.witherrequiem.MobPower.info((Mob)PlayerShape.getCurrentShape(ghost)) != null, "a chicken has a move to show");
        Possession.input(ghost, 128, 0, 0);
        h.assertTrue(Possession.powerLeft(ghost) > 0, "the move starts recharging");
        int first = Possession.powerLeft(ghost);
        Possession.input(ghost, 128, 0, 0);
        h.assertTrue(Possession.powerLeft(ghost) <= first, "a second use before recharge does nothing");
        Possession.release(ghost);
        Cow cow = mob(h, EntityType.COW);
        h.assertTrue(Possession.start(ghost, cow), "possession should start again");
        Possession.input(ghost, 128, 0, 0);
        h.assertTrue(Possession.powerLeft(ghost) > 0, "a cow's move works too");
        Possession.release(ghost);
        Mob skeleton = mob(h, EntityType.SKELETON);
        h.assertTrue(Possession.start(ghost, skeleton), "possession should start a third time");
        h.assertTrue(com.witherrequiem.MobPower.ability((Mob)PlayerShape.getCurrentShape(ghost)) == null, "no free items from the skeleton");
        h.succeed();
    }

    @GameTest(template = T)
    public static void possessing_ghost_does_not_hold_the_night(GameTestHelper h) {
        ServerPlayer survivor = player(h);
        ServerPlayer ghost = ghost(h);
        var sleep = new net.minecraft.server.players.SleepStatus();
        sleep.update(java.util.List.of(survivor, ghost));
        h.assertTrue(sleep.sleepersNeeded(100) == 1, "a plain ghost is not counted");
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.COW)), "possession should start");
        sleep = new net.minecraft.server.players.SleepStatus();
        sleep.update(java.util.List.of(survivor, ghost));
        h.assertTrue(sleep.sleepersNeeded(100) == 1, "a ghost inside an animal is not counted either");
        Possession.release(ghost);
        h.succeed();
    }

    private static Vec3 hitPush(GameTestHelper h, EntityType<? extends Mob> body) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, body)), "possession should start");
        Zombie victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 4));
        ghost.setPos(victim.getX(), victim.getY(), victim.getZ() - 1);
        victim.setDeltaMovement(Vec3.ZERO);
        ghost.attack(victim);
        Vec3 push = victim.getDeltaMovement();
        Possession.release(ghost);
        victim.discard();
        return push;
    }
    @GameTest(template = T)
    public static void hoglin_hit_throws_its_target(GameTestHelper h) {
        Vec3 normal = hitPush(h, EntityType.PIG);
        boolean tossed = false; // vanilla rolls the strength of the toss, so one weak roll proves nothing
        for (int tries = 0; tries < 10 && !tossed; tries++) {
            Vec3 hoglin = hitPush(h, EntityType.HOGLIN);
            tossed = hoglin.y > normal.y + .05 || Math.hypot(hoglin.x, hoglin.z) > Math.hypot(normal.x, normal.z) + .2;
        }
        h.assertTrue(tossed, "the hoglin tosses harder than a normal hit (normal " + normal + ")");
        h.succeed();
    }

    @GameTest(template = T)
    public static void enderman_picks_up_and_puts_down_blocks(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        var enderman = mob(h, EntityType.ENDERMAN);
        h.assertTrue(Possession.start(ghost, enderman), "possession should start");
        BlockPos dirt = h.absolutePos(new BlockPos(3, 1, 5));
        h.getLevel().setBlock(dirt, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 3);
        BlockPos chest = h.absolutePos(new BlockPos(5, 1, 5));
        h.getLevel().setBlock(chest, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        ghost.setPos(dirt.getX() + .5, dirt.getY(), dirt.getZ() - 1.5);
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(dirt));
        h.assertTrue(Possession.hands(ghost), "right click with the hands works");
        h.assertTrue(h.getLevel().getBlockState(dirt).isAir(), "the dirt is taken");
        var carried = ((net.minecraft.world.entity.monster.EnderMan)PlayerShape.getCurrentShape(ghost)).getCarriedBlock();
        h.assertTrue(carried != null && carried.is(net.minecraft.world.level.block.Blocks.DIRT), "and carried");
        BlockPos floor = h.absolutePos(new BlockPos(3, 0, 5));
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(floor));
        h.assertTrue(Possession.hands(ghost), "and it puts the block down again");
        boolean placed = false;
        for (BlockPos q : BlockPos.betweenClosed(dirt.offset(-2, -1, -2), dirt.offset(2, 1, 2)))
            if (h.getLevel().getBlockState(q).is(net.minecraft.world.level.block.Blocks.DIRT)) { placed = true; dirt = q.immutable(); }
        h.assertTrue(placed, "back on the ground");
        h.assertTrue(((net.minecraft.world.entity.monster.EnderMan)PlayerShape.getCurrentShape(ghost)).getCarriedBlock() == null, "hands empty");
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(dirt));
        Possession.hands(ghost);
        h.assertTrue(((net.minecraft.world.entity.monster.EnderMan)PlayerShape.getCurrentShape(ghost)).getCarriedBlock() != null, "and takes it again");
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(chest));
        // A chest is never taken, even though it looks like something to grab.
        h.assertTrue(h.getLevel().getBlockState(chest).is(net.minecraft.world.level.block.Blocks.CHEST), "chests are left alone");
        Possession.release(ghost);
        long drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(dirt).inflate(6),
                i -> i.getItem().is(net.minecraft.world.item.Items.DIRT)).size();
        h.assertTrue(drops >= 1, "what it carried is dropped when the possession ends, never lost");
        h.succeed();
    }

    @GameTest(template = T)
    public static void held_bow_shoots_where_the_ghost_looks(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        var skeleton = mob(h, EntityType.SKELETON);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        h.assertTrue(Possession.start(ghost, skeleton), "possession should start");
        long before = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, new AABB(ghost.blockPosition()).inflate(8)).size();
        h.assertTrue(PossessedPowers.use(ghost, (Mob)PlayerShape.getCurrentShape(ghost), com.witherrequiem.MobPower.RANGED), "the bow fires with no target at all");
        long after = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, new AABB(ghost.blockPosition()).inflate(8)).size();
        h.assertTrue(after == before + 1, "an arrow flew");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void possession_can_be_chosen_through_walls(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        var cow = mob(h, EntityType.COW);
        cow.setPos(ghost.getX(), ghost.getY(), ghost.getZ() + 6);
        for (int y = 1; y <= 3; y++) for (int x = 2; x <= 4; x++)
            h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, 5)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        GhostPerks.cast(ghost, com.witherrequiem.GhostPerk.POSSESSION, cow.getId(), 0, 0);
        h.assertTrue(Possession.active(ghost), "a wall in between does not stop the possession");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void witch_and_other_mobs_have_their_own_moves(GameTestHelper h) {
        var witch = mob(h, EntityType.WITCH);
        var info = com.witherrequiem.MobPower.info(witch);
        h.assertTrue(info != null && info.id().equals("throw_potion") && "heal".equals(info.secondary()), "the witch throws potions and heals");
        var skeleton = mob(h, EntityType.SKELETON);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        h.assertTrue("shoot_arrow".equals(com.witherrequiem.MobPower.info(skeleton).id()), "a skeleton shoots arrows, not 'ranged attack'");
        h.succeed();
    }

    @GameTest(template = T)
    public static void toxin_reaches_a_possessed_ghost(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.COW)), "possession should start");
        SpiritCombat.infect(ghost);
        h.assertTrue(ghost.hasEffect(com.witherrequiem.SpiritContent.NEURAL.get()), "the toxin can be thrown at another ghost's body");
        Zombie zombie = mob(h, EntityType.ZOMBIE);
        var aim = new LivingChangeTargetEvent(zombie, ghost, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(aim);
        h.assertTrue(!aim.isCanceled(), "and then hostiles may hunt it");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void body_holds_the_animals_gear_and_ghost_inventory_comes_back(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        ghost.getInventory().setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT, 3));
        var skeleton = mob(h, EntityType.SKELETON);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        h.assertTrue(Possession.start(ghost, skeleton), "possession should start");
        h.assertTrue(ghost.getInventory().getItem(0).is(net.minecraft.world.item.Items.BOW), "the bow is in its hand");
        h.assertTrue(ghost.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(net.minecraft.world.item.Items.IRON_HELMET), "and the helmet on its head");
        h.assertTrue(ghost.getInventory().getItem(5).isEmpty(), "the ghost's own things are put aside");
        ghost.getInventory().selected = 4;
        ghost.getInventory().setItem(0, net.minecraft.world.item.ItemStack.EMPTY);
        for (int i = 0; i < 3; i++) Possession.tickFor(ghost);
        h.assertTrue(ghost.getInventory().selected == 0 && ghost.getInventory().getItem(0).is(net.minecraft.world.item.Items.BOW), "the slot is locked and the bow comes back");
        Possession.release(ghost);
        h.assertTrue(ghost.getInventory().getItem(5).is(net.minecraft.world.item.Items.DIRT) && ghost.getInventory().getItem(5).getCount() == 3, "the ghost gets its things back");
        h.assertTrue(ghost.getInventory().getItem(0).isEmpty() && ghost.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "and nothing of the animal's gear stays");
        h.succeed();
    }

    @GameTest(template = T)
    public static void hoglin_real_attack_packet(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.HOGLIN)), "possession should start");
        Zombie victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 4));
        ghost.setPos(victim.getX(), victim.getY(), victim.getZ() - 1.2);
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.getEyePosition());
        float before = victim.getHealth();
        ghost.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket.createAttackPacket(victim, false));
        Vec3 push = victim.getDeltaMovement();
        h.assertTrue(victim.getHealth() < before, "hurt (" + before + " -> " + victim.getHealth() + ")");
        h.assertTrue(push.y > .2 || Math.hypot(push.x, push.z) > .2, "and thrown: " + push); // the toss strength is random in vanilla
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void enderman_real_input_packet(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.ENDERMAN)), "possession should start");
        BlockPos dirt = h.absolutePos(new BlockPos(3, 1, 5));
        h.getLevel().setBlock(dirt, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        ghost.setPos(dirt.getX() + .5, dirt.getY(), dirt.getZ() - 1.5);
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(dirt));
        Possession.input(ghost, 64, ghost.getYRot(), ghost.getXRot());
        h.assertTrue(h.getLevel().getBlockState(dirt).isAir(), "stone is lifted too, like a toy");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void the_body_hits_with_the_mobs_strength(GameTestHelper h) {
        record Case(EntityType<? extends net.minecraft.world.entity.Mob> body, boolean carrying, float atLeast) {}
        for (Case c : new Case[]{new Case(EntityType.ENDERMAN, false, 6), new Case(EntityType.ENDERMAN, true, 6),
                new Case(EntityType.WITHER_SKELETON, false, 6), new Case(EntityType.VINDICATOR, false, 9), new Case(EntityType.IRON_GOLEM, false, 7)}) {
            ServerPlayer ghost = ghost(h);
            net.minecraft.world.entity.Mob body = mob(h, c.body());
            if (c.body() == EntityType.WITHER_SKELETON) body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_SWORD));
            if (c.body() == EntityType.VINDICATOR) body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            h.assertTrue(Possession.start(ghost, body), "possession should start");
            if (c.carrying()) ((net.minecraft.world.entity.monster.EnderMan)PlayerShape.getCurrentShape(ghost)).setCarriedBlock(net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            Possession.tickFor(ghost);
            Cow victim = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 1, 4));
            ghost.setPos(victim.getX(), victim.getY(), victim.getZ() - 1.2);
            ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.getEyePosition());
            float before = victim.getHealth();
            ghost.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket.createAttackPacket(victim, false));
            h.assertTrue(before - victim.getHealth() >= c.atLeast(), c.body().toShortString() + " carrying=" + c.carrying() + " took only " + (before - victim.getHealth()));
            Possession.release(ghost);
            victim.discard();
        }
        h.succeed();
    }

    @GameTest(template = T)
    public static void a_cow_shares_milk_without_giving_a_bucket(GameTestHelper h) {
        ServerPlayer ghost = ghost(h), survivor = player(h);
        survivor.setGameMode(GameType.SURVIVAL);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.COW)), "possession should start");
        survivor.setPos(ghost.getX() + 1, ghost.getY(), ghost.getZ());
        survivor.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 600));
        survivor.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 600));
        Possession.input(ghost, 128, 0, 0);
        h.assertTrue(!survivor.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "the poison is gone");
        h.assertTrue(survivor.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED), "good effects stay");
        h.assertTrue(survivor.getInventory().isEmpty() && ghost.getInventory().isEmpty(), "nobody receives a bucket");
        h.assertTrue(Possession.powerLeft(ghost) > 1500, "with a long cooldown");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void a_tamed_horse_is_borrowed_and_comes_back_unharmed(GameTestHelper h) {
        for (boolean dies : new boolean[]{false, true}) {
            ServerPlayer ghost = ghost(h);
            var horse = mob(h, EntityType.HORSE);
            horse.setTamed(true);
            h.assertTrue(Possession.start(ghost, horse), "a tamed mount can be possessed");
            if (dies) { ghost.setHealth(0); Possession.release(ghost); }
            else Possession.release(ghost);
            var back = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class, ghost.getBoundingBox().inflate(3));
            h.assertTrue(back.size() == 1 && back.get(0).isTamed() && back.get(0).isAlive() && !Possession.cursed(back.get(0)), "back as it was (dies=" + dies + ")");
            back.forEach(net.minecraft.world.entity.Entity::discard);
        }
        h.succeed();
    }

    @GameTest(template = T)
    public static void piglins_come_to_help(GameTestHelper h) {
        for (EntityType<? extends net.minecraft.world.entity.Mob> type : java.util.List.<EntityType<? extends net.minecraft.world.entity.Mob>>of(EntityType.ZOMBIFIED_PIGLIN, EntityType.PIGLIN)) {
            for (boolean attacked : new boolean[]{false, true}) {
                ServerPlayer ghost = ghost(h);
                h.assertTrue(Possession.start(ghost, mob(h, type)), "possession should start");
                net.minecraft.world.entity.Mob ally = h.spawn(type, new BlockPos(2, 1, 2));
                Cow cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 1, 4));
                var event = attacked ? new LivingHurtEvent(ghost, cow.damageSources().mobAttack(cow), 1)
                        : new LivingHurtEvent(cow, ghost.damageSources().playerAttack(ghost), 1);
                MinecraftForge.EVENT_BUS.post(event);
                h.assertTrue(ally.getTarget() == cow || ally.getBrain().checkMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET, net.minecraft.world.entity.ai.memory.MemoryStatus.VALUE_PRESENT),
                        type.toShortString() + " ally should join (attacked=" + attacked + ")");
                Possession.release(ghost);
                ally.discard(); cow.discard();
            }
        }
        h.succeed();
    }

    @GameTest(template = T)
    public static void the_body_has_the_animals_health_and_wings(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.IRON_GOLEM)), "golem");
        h.assertTrue(ghost.getMaxHealth() == 100, "golem health " + ghost.getMaxHealth());
        Possession.release(ghost);
        h.assertTrue(ghost.getMaxHealth() == 20, "back to a person's health");
        for (EntityType<? extends net.minecraft.world.entity.Mob> type : java.util.List.<EntityType<? extends net.minecraft.world.entity.Mob>>of(EntityType.BEE, EntityType.VEX, EntityType.GHAST, EntityType.PARROT)) {
            ServerPlayer flyer = ghost(h);
            h.assertTrue(Possession.start(flyer, mob(h, type)), "possession");
            h.assertTrue(flyer.getAbilities().flying, type.toShortString() + " starts in the air");
            Possession.release(flyer);
        }
        h.succeed();
    }

    @GameTest(template = T)
    public static void natural_enemies_still_come(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.IRON_GOLEM)), "golem");
        var zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        ghost.setPos(zombie.getX() - 2, zombie.getY(), zombie.getZ());
        java.util.List<net.minecraft.world.entity.Mob> hunting = new java.util.ArrayList<>();
        PossessedLife.neighbours(ghost, (net.minecraft.world.entity.Mob)PlayerShape.getCurrentShape(ghost), hunting::add);
        h.assertTrue(hunting.contains(zombie), "a zombie hunts a golem");
        Possession.release(ghost);
        zombie.discard();
        h.succeed();
    }

    @GameTest(template = T)
    public static void the_fox_carries_eats_and_spits(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.FOX)), "fox");
        var shape = (net.minecraft.world.entity.Mob)PlayerShape.getCurrentShape(ghost);
        shape.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
        var berry = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), ghost.getX(), ghost.getY(), ghost.getZ(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SWEET_BERRIES, 3));
        berry.setNoPickUpDelay();
        h.getLevel().addFreshEntity(berry);
        h.assertTrue(PossessedLife.grab(ghost, shape) && shape.getMainHandItem().getCount() == 1 && berry.getItem().getCount() == 2, "takes one");
        ghost.setHealth(3);
        h.assertTrue(PossessedLife.useMouth(ghost, shape) && ghost.getHealth() > 3 && shape.getMainHandItem().isEmpty(), "eats it");
        shape.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        h.assertTrue(PossessedLife.useMouth(ghost, shape) && shape.getMainHandItem().isEmpty(), "spits what it cannot eat");
        Possession.release(ghost);
        berry.discard();
        h.succeed();
    }

    /** Every creature that can be worn gives the body its own vanilla numbers. */
    @GameTest(template = T)
    public static void every_body_has_vanilla_stats(GameTestHelper h) {
        java.util.List<String> wrong = new java.util.ArrayList<>();
        int checked = 0;
        for (EntityType<?> type : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
            var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (!key.getNamespace().equals("minecraft") || !(type.create(h.getLevel()) instanceof net.minecraft.world.entity.Mob mob)) continue;
            var at = h.absolutePos(new BlockPos(3, 1, 3));
            mob.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
            if (!h.getLevel().addFreshEntity(mob)) continue;
            mob.setNoAi(true);
            ServerPlayer ghost = ghost(h);
            if (Possession.start(ghost, mob)) {
                checked++;
                var body = (net.minecraft.world.entity.LivingEntity)PlayerShape.getCurrentShape(ghost);
                if (Math.abs(ghost.getMaxHealth() - body.getMaxHealth()) > .01) wrong.add(key.getPath() + " health " + ghost.getMaxHealth() + "/" + body.getMaxHealth());
                if (Math.abs(ghost.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)
                        - body.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)) > .01) wrong.add(key.getPath() + " knockback");
                Possession.release(ghost);
            }
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(at).inflate(4)).forEach(net.minecraft.world.entity.Entity::discard);
        }
        h.assertTrue(checked > 50 && wrong.isEmpty(), checked + " checked; wrong: " + wrong);
        h.succeed();
    }

    @GameTest(template = T)
    public static void a_possessing_ghost_is_still_dead(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.PIG)), "possession should start");
        h.assertTrue(!ghost.isSpectator() && !ServerEvents.living(ghost), "in adventure mode, yet not counted as alive");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void mango_cannot_be_hurt_killed_or_worn(GameTestHelper h) {
        var mango = h.spawn(com.witherrequiem.SpiritContent.MANGO.get(), new BlockPos(3, 2, 3));
        h.assertTrue(!mango.hurt(mango.damageSources().genericKill(), 1000), "takes no damage");
        mango.kill();
        h.assertTrue(mango.isAlive() && mango.getHealth() == mango.getMaxHealth(), "kill does nothing");
        for (var source : new net.minecraft.world.damagesource.DamageSource[]{mango.damageSources().fellOutOfWorld(), mango.damageSources().lava(), mango.damageSources().drown(),
                mango.damageSources().magic(), mango.damageSources().lightningBolt(), mango.damageSources().explosion(null, null), mango.damageSources().inWall()}) mango.hurt(source, 1000);
        mango.setHealth(0);
        mango.die(mango.damageSources().genericKill());
        h.assertTrue(!mango.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 200, 4)), "no effect sticks");
        mango.thunderHit(h.getLevel(), EntityType.LIGHTNING_BOLT.create(h.getLevel()));
        h.assertTrue(mango.isAlive() && !mango.isDeadOrDying() && mango.getHealth() == mango.getMaxHealth() && !mango.isOnFire(), "nothing gets to him");
        h.assertTrue(!Possession.candidate(mango) && !Possession.start(ghost(h), mango), "no ghost can wear him");
        var friend = ghost(h);
        mango.tame(friend);
        mango.setOnGround(true);
        mango.setCustomName(net.minecraft.network.chat.Component.literal("x"));
        h.assertTrue(!mango.hasCustomName(), "no name over him");
        mango.mobInteract(friend, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(mango.isOrderedToSit(), "told to stay");
        mango.mobInteract(friend, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(!mango.isOrderedToSit(), "told to come");
        mango.discard();
        h.succeed();
    }

    @GameTest(template = T)
    public static void piglins_hunt_a_possessed_hoglin(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.HOGLIN)), "hoglin");
        var piglin = h.spawn(EntityType.PIGLIN, new BlockPos(4, 1, 4));
        piglin.setImmuneToZombification(true);
        ghost.setPos(piglin.getX() - 3, piglin.getY(), piglin.getZ());
        java.util.List<net.minecraft.world.entity.Mob> hunting = new java.util.ArrayList<>();
        PossessedLife.neighbours(ghost, (net.minecraft.world.entity.Mob)PlayerShape.getCurrentShape(ghost), hunting::add);
        h.assertTrue(hunting.contains(piglin), "the piglin hunts");
        h.assertTrue(piglin.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET).orElse(null) == ghost, "and has the ghost as its target");
        Possession.release(ghost);
        piglin.discard();
        h.succeed();
    }

    @GameTest(template = T)
    public static void the_witch_changes_bottles_and_the_hoglin_charges(GameTestHelper h) {
        ServerPlayer witch = ghost(h);
        h.assertTrue(Possession.start(witch, mob(h, EntityType.WITCH)), "witch");
        Possession.tickFor(witch);
        var first = witch.getInventory().getItem(0).copy();
        h.assertTrue(first.is(net.minecraft.world.item.Items.SPLASH_POTION) && witch.getInventory().getItem(7).is(net.minecraft.world.item.Items.SPLASH_POTION), "eight bottles to choose from");
        witch.getInventory().selected = 4;
        Possession.tickFor(witch);
        h.assertTrue(witch.getInventory().selected == 4 && !net.minecraft.world.item.ItemStack.matches(first, witch.getMainHandItem()), "she holds the one chosen");
        witch.setHealth(4);
        Possession.input(witch, 64, 0, 0);
        h.assertTrue(witch.getHealth() > 4, "drinking the healing one heals");
        Possession.release(witch);
        h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Witch.class, witch.getBoundingBox().inflate(5)).forEach(net.minecraft.world.entity.Entity::discard);
        ServerPlayer hoglin = ghost(h);
        h.assertTrue(Possession.start(hoglin, mob(h, EntityType.HOGLIN)), "hoglin");
        var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 1, 4));
        hoglin.setPos(cow.getX(), cow.getY(), cow.getZ() - 1.2);
        hoglin.setYRot(0);
        float before = cow.getHealth();
        Possession.input(hoglin, 128, 0, 0);
        Possession.tickFor(hoglin);
        h.assertTrue(cow.getHealth() < before, "the charge hits what it runs into");
        Possession.release(hoglin);
        cow.discard();
        h.succeed();
    }

    /** Both buttons of every creature: nothing may blow up or leave the ghost stuck, and the kit is written to the log. */
    @GameTest(template = T)
    public static void every_body_can_press_every_button(GameTestHelper h) {
        java.util.List<String> broken = new java.util.ArrayList<>();
        int checked = 0;
        for (EntityType<?> type : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
            var key = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (!key.getNamespace().equals("minecraft") || !(type.create(h.getLevel()) instanceof net.minecraft.world.entity.Mob mob)) continue;
            var at = h.absolutePos(new BlockPos(3, 1, 3));
            mob.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
            mob.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
            if (!h.getLevel().addFreshEntity(mob)) continue;
            mob.setNoAi(true);
            ServerPlayer ghost = ghost(h);
            if (Possession.start(ghost, mob)) {
                checked++;
                var shape = (net.minecraft.world.entity.Mob)PlayerShape.getCurrentShape(ghost);
                var info = com.witherrequiem.MobPower.info(shape);
                System.out.println("KIT " + key.getPath() + " | " + com.witherrequiem.MobPower.of(shape) + " | " + (info == null ? "-" : info.id()) + " | " + (info == null || info.secondary() == null ? "-" : info.secondary()));
                try {
                    Possession.tickFor(ghost);
                    Possession.input(ghost, 128, 0, 0);
                    Possession.input(ghost, 64, 0, 0);
                    for (int i = 0; i < 40; i++) Possession.tickFor(ghost);
                } catch (RuntimeException failure) { broken.add(key.getPath() + " " + failure); }
                Possession.release(ghost);
            }
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(at).inflate(8), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(net.minecraft.world.entity.Entity::discard);
        }
        h.assertTrue(checked > 50 && broken.isEmpty(), checked + " checked; broken: " + broken);
        h.succeed();
    }

    @GameTest(template = T)
    public static void enderman_punch_uses_the_endermans_damage_even_carrying(GameTestHelper h) {
        for (boolean carrying : new boolean[]{false, true}) {
            ServerPlayer ghost = ghost(h);
            h.assertTrue(Possession.start(ghost, mob(h, EntityType.ENDERMAN)), "possession should start");
            if (carrying) ((net.minecraft.world.entity.monster.EnderMan)PlayerShape.getCurrentShape(ghost)).setCarriedBlock(net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            Possession.tickFor(ghost);
            Zombie victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 4));
            victim.setHealth(victim.getMaxHealth());
            ghost.setPos(victim.getX(), victim.getY(), victim.getZ() - 1.2);
            ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, victim.getEyePosition());
            float before = victim.getHealth();
            ghost.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket.createAttackPacket(victim, false));
            h.assertTrue(before - victim.getHealth() >= 6, "an enderman punch takes 7 (carrying=" + carrying + ", took " + (before - victim.getHealth()) + ")");
            Possession.release(ghost);
            victim.discard();
        }
        h.succeed();
    }

    @GameTest(template = T)
    public static void bow_is_drawn_before_it_shoots(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        var skeleton = mob(h, EntityType.SKELETON);
        skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
        h.assertTrue(Possession.start(ghost, skeleton), "possession should start");
        Possession.input(ghost, 128, 0, 0);
        h.assertTrue(ghost.isUsingItem(), "the bow is being drawn (the arm animates)");
        for (int i = 0; i < 21; i++) Possession.tickFor(ghost);
        h.assertTrue(!ghost.isUsingItem(), "and let go");
        h.assertTrue(!h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, new AABB(ghost.blockPosition()).inflate(8)).isEmpty(), "the arrow flew");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void hit_hostiles_hit_back_but_never_the_same_species(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.ZOMBIE)), "possession should start");
        Creeper creeper = mob(h, EntityType.CREEPER);
        var aim = new LivingChangeTargetEvent(creeper, ghost, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(aim);
        h.assertTrue(aim.isCanceled(), "a creeper leaves it alone until it is hit");
        MinecraftForge.EVENT_BUS.post(new LivingHurtEvent(creeper, ghost.damageSources().playerAttack(ghost), 2));
        var again = new LivingChangeTargetEvent(creeper, ghost, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(again);
        h.assertTrue(!again.isCanceled(), "after being hit it answers");
        Zombie brother = mob(h, EntityType.ZOMBIE);
        MinecraftForge.EVENT_BUS.post(new LivingHurtEvent(brother, ghost.damageSources().playerAttack(ghost), 2));
        var same = new LivingChangeTargetEvent(brother, ghost, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        MinecraftForge.EVENT_BUS.post(same);
        h.assertTrue(same.isCanceled(), "never against its own species");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = T)
    public static void enderman_block_shows_as_item_and_soul_sand_is_allowed(GameTestHelper h) {
        ServerPlayer ghost = ghost(h);
        h.assertTrue(Possession.start(ghost, mob(h, EntityType.ENDERMAN)), "possession should start");
        BlockPos sand = h.absolutePos(new BlockPos(3, 1, 5));
        h.getLevel().setBlock(sand, net.minecraft.world.level.block.Blocks.SOUL_SAND.defaultBlockState(), 3);
        ghost.setPos(sand.getX() + .5, sand.getY(), sand.getZ() - 1.5);
        ghost.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(sand));
        Possession.input(ghost, 64, ghost.getYRot(), ghost.getXRot());
        h.assertTrue(h.getLevel().getBlockState(sand).isAir(), "soul sand is lifted");
        h.assertTrue(ghost.getInventory().getItem(0).is(net.minecraft.world.item.Items.SOUL_SAND), "and it is in the hand as an item");
        Possession.release(ghost);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void mango_repeats_a_whole_phrase_later_and_higher(GameTestHelper h) {
        var memory = new Mimicry();
        for (int i = 0; i < 10; i++) memory.hear(new byte[]{1}, 1000 + i * 20);
        h.assertTrue(memory.due(60_000) == null, "a cough is not repeated");
        for (int i = 0; i < 50; i++) memory.hear(new byte[]{1}, 100_000 + i * 20);
        h.assertTrue(memory.due(101_000) == null, "not over his friend");
        h.assertTrue(memory.due(102_000) == null, "not at once");
        var said = memory.due(111_000);
        h.assertTrue(said != null && said.size() == 50, "the whole phrase, a little later");
        h.assertTrue(memory.due(200_000) == null, "once");
        h.assertTrue(Mimicry.parrot(new short[1450]).length == 1000, "higher and quicker");
        h.succeed();
    }



    @GameTest(template = "empty", timeoutTicks = 40)
    public static void a_worn_body_farms_nothing_and_mends_only_when_fed(GameTestHelper h) {
        ServerPlayer golem = ghost(h);
        h.assertTrue(Possession.start(golem, mob(h, EntityType.IRON_GOLEM)), "golem");
        var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 1, 4));
        cow.hurt(golem.damageSources().playerAttack(golem), 1000);
        h.assertTrue(Possession.ghostKill(cow, cow.getLastDamageSource()), "nothing drops from this kill");
        golem.setHealth(20);
        ServerPlayer friend = player(h);
        friend.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
        h.assertTrue(Possession.feed(friend, golem, net.minecraft.world.InteractionHand.MAIN_HAND) && golem.getHealth() == 45, "iron mends it");
        var orb = new net.minecraft.world.entity.ExperienceOrb(h.getLevel(), golem.getX() + 2, golem.getY(), golem.getZ(), 1);
        h.getLevel().addFreshEntity(orb);
        orb.tick();
        h.assertTrue(Possession.wearsBody(golem), "and orbs know it is not to be followed");
        orb.discard();
        Possession.release(golem);
        h.succeed();
    }
}
