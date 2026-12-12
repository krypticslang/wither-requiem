package com.witherrequiem.server;

import com.mojang.brigadier.context.CommandContext;
import com.witherrequiem.SpiritContent;
import com.witherrequiem.WitherRequiem;
import com.witherrequiem.entity.Mango;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.UUID;

/**
 * There is one Mango. The world remembers whose he is: if the bird is ever gone (another dimension, an unloaded chunk,
 * a mod that deletes entities) he comes back beside that player, and any old copy is removed.
 */
@Mod.EventBusSubscriber(modid = WitherRequiem.MOD_ID)
public final class MangoKeeper {
    private static final class Home extends SavedData {
        UUID owner, bird; boolean tame, sitting;
        static Home load(CompoundTag tag) {
            Home home = new Home();
            if (tag.hasUUID("Owner")) { home.owner = tag.getUUID("Owner"); home.bird = tag.getUUID("Bird"); home.tame = tag.getBoolean("Tame"); home.sitting = tag.getBoolean("Sitting"); }
            return home;
        }
        @Override public CompoundTag save(CompoundTag tag) {
            if (owner != null) { tag.putUUID("Owner", owner); tag.putUUID("Bird", bird); tag.putBoolean("Tame", tame); tag.putBoolean("Sitting", sitting); }
            return tag;
        }
    }
    private static Home home(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Home::load, Home::new, "witherrequiem_mango");
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("mango").requires(s -> s.hasPermission(2))
                .then(Commands.literal("quitar").executes(MangoKeeper::remove))
                .then(Commands.argument("jugador", EntityArgument.player()).executes(c -> {
                    ServerPlayer player = EntityArgument.getPlayer(c, "jugador");
                    return send(player) == null ? 0 : 1; // no message: he is simply there
                })));
    }
    private static int remove(CommandContext<CommandSourceStack> c) {
        forget(c.getSource().getServer());
        return 1;
    }
    /** Mango stops existing; an unloaded copy is dropped when it loads. */
    private static void forget(MinecraftServer server) {
        friend = null;
        Home home = home(server);
        Mango bird = find(server, home.bird);
        if (bird != null) bird.discard();
        home.owner = null; home.bird = null; home.tame = false; home.sitting = false; home.setDirty();
    }
    @SubscribeEvent public static void gone(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer player && player.getUUID().equals(home(player.server).owner)) forget(player.server);
    }

    /** Releases Mango far away with nothing between him and the player. Any earlier Mango goes. */
    static Mango send(ServerPlayer player) {
        Home home = home(player.server);
        Mango old = find(player.server, home.bird);
        if (old != null) old.discard();
        return spawn(player, farInTheOpen(player), false);
    }
    private static Mango spawn(ServerPlayer player, Vec3 at, boolean tame) {
        Mango bird = SpiritContent.MANGO.get().create(player.serverLevel());
        if (bird == null) return null;
        bird.moveTo(at.x, at.y, at.z, player.getYRot() + 180, 0);
        if (tame) bird.tame(player); else bird.setOwnerUUID(player.getUUID());
        if (!player.serverLevel().addFreshEntity(bird)) return null;
        Home home = home(player.server);
        home.owner = player.getUUID(); home.bird = bird.getUUID(); home.tame = tame; home.sitting = false; home.setDirty();
        return bird;
    }
    public static void befriended(Mango bird) {
        Home home = home(((ServerLevel) bird.level()).getServer());
        if (bird.getUUID().equals(home.bird)) { home.tame = true; home.setDirty(); }
    }
    public static void sat(Mango bird, boolean sitting) {
        Home home = home(((ServerLevel) bird.level()).getServer());
        if (bird.getUUID().equals(home.bird)) { home.sitting = sitting; home.setDirty(); }
    }
    /** Who Mango belongs to, kept for the voice thread, which must not read the world. */
    private static volatile UUID friend;
    static boolean friend(UUID player) { return player.equals(friend); }
    /** Mango, when he is close enough to this player to have heard them. */
    static Mango listening(ServerPlayer player) {
        Home home = home(player.server);
        if (!player.getUUID().equals(home.owner) || !home.tame || player.isSpectator()) return null;
        Mango bird = find(player.server, home.bird);
        return bird != null && bird.level() == player.level() && bird.distanceToSqr(player) < 8 * 8 ? bird : null;
    }
    private static Vec3 farInTheOpen(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eyes = player.getEyePosition();
        for (int distance = 28; distance >= 6; distance -= 4)
            for (int turn = 0; turn < 8; turn++) {
                Vec3 way = Vec3.directionFromRotation(0, player.getYRot() + turn * 45);
                int x = (int) Math.floor(player.getX() + way.x * distance), z = (int) Math.floor(player.getZ() + way.z * distance);
                if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
                int ground = level.dimensionType().hasCeiling() ? player.blockPosition().getY() : level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                for (double y : new double[]{Math.max(ground + 3, player.getY() + 4), player.getY() + 2}) {
                    Vec3 at = new Vec3(x + .5, y, z + .5);
                    if (level.getBlockState(BlockPos.containing(at)).isAir()
                            && level.clip(new ClipContext(at, eyes, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS)
                        return at;
                }
            }
        return player.position().add(0, 3, 0); // boxed in: he appears just overhead
    }
    private static Mango find(MinecraftServer server, UUID id) {
        if (id != null) for (ServerLevel level : server.getAllLevels())
            if (level.getEntity(id) instanceof Mango bird && !bird.isRemoved()) return bird;
        return null;
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.getServer().getTickCount() % 10 == 0) keep(e.getServer());
    }
    static void keep(MinecraftServer server) {
        Home home = home(server);
        friend = home.tame ? home.owner : null;
        ServerPlayer player = home.owner == null ? null : server.getPlayerList().getPlayer(home.owner);
        if (player == null) return;
        // Dead or watching, there is nobody to be with: he stops existing until his friend has a body again, their own or a worn one.
        if (!player.isAlive() || Voice.isGhost(player) && !Possession.active(player)) {
            Mango gone = find(server, home.bird);
            if (gone != null) gone.discard();
            home.bird = UUID.randomUUID(); home.sitting = false; home.setDirty();
            return;
        }
        if (home.sitting) return; // told to stay, he waits there
        Mango bird = find(server, home.bird);
        if (bird != null && bird.level() == player.level()) return;
        if (bird != null) bird.discard();
        spawn(player, home.tame ? player.position().add(0, 1.5, 0) : farInTheOpen(player), home.tame);
    }
    /** A bird the world no longer counts as Mango leaves quietly. */
    @SubscribeEvent public static void join(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
        if (e.loadedFromDisk() && e.getEntity() instanceof Mango bird && e.getLevel() instanceof ServerLevel level
                && !bird.getUUID().equals(home(level.getServer()).bird)) e.setCanceled(true);
    }
    private MangoKeeper() {}
}
