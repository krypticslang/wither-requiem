package com.witherrequiem.server;

import com.witherrequiem.net.Net;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Validated spectate targets: living, non-spectating players and the Wither Storm. */
public final class ServerSpectate {
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private ServerSpectate() {}

    public static void handle(ServerPlayer sender, int entityId) {
        if (!sender.isSpectator() || Possession.active(sender)) return;
        long tick = sender.serverLevel().getGameTime();
        Long prev = LAST.put(sender.getUUID(), tick);
        if (prev != null && tick - prev < 4) return; // flood guard
        Entity target = null;
        for (ServerLevel lvl : sender.server.getAllLevels()) { target = lvl.getEntity(entityId); if (target != null) break; }
        if (target == null || target == sender || !target.isAlive()) return;
        boolean ok = Storms.isStorm(target) || (target instanceof ServerPlayer p && !p.isSpectator() && !Possession.active(p));
        if (!ok) return;
        ServerLevel destination = (ServerLevel) target.level();
        // A dimension teleport resets the camera. Finish that move before attaching it.
        if (sender.serverLevel() != destination)
            sender.teleportTo(destination, target.getX(), target.getY(), target.getZ(), sender.getYRot(), sender.getXRot());
        if (sender.serverLevel() == destination) sender.setCamera(target);
    }

    public static void broadcastTargets(net.minecraft.server.MinecraftServer server) {
        List<ServerPlayer> spectators = server.getPlayerList().getPlayers().stream().filter(p -> p.isSpectator() || Possession.active(p)).toList();
        if (spectators.isEmpty()) return;
        List<Net.Target> targets = new ArrayList<>();
        var storm = Storms.find(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || Possession.active(p) || !p.isAlive()) continue;
            int dist = storm != null && storm.level() == p.level() ? (int) Math.sqrt(p.distanceToSqr(storm)) : -1;
            targets.add(new Net.Target(p.getId(), p.getUUID(), p.getGameProfile().getName(), 0, (int) Math.ceil(p.getHealth()), dist, p.level().dimension().location(),
                    (int)Math.ceil(p.getMaxHealth()), (int)Math.ceil(p.getAbsorptionAmount())));
        }
        if (storm != null) {
            int pct = storm.getMaxHealth() > 0 ? Math.round(storm.getHealth() / storm.getMaxHealth() * 100) : 0;
            targets.add(new Net.Target(storm.getId(), storm.getUUID(), "", 1, pct, -1, storm.level().dimension().location(), 100, 0));
        }
        for (ServerPlayer s : spectators) {
            GhostPerks.sync(s);
            Net.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> s),
                    new Net.TargetsMsg(targets));
        }
    }

    public static void forget(UUID id) { LAST.remove(id); }
}
