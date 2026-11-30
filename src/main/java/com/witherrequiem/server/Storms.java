package com.witherrequiem.server;

import com.witherrequiem.net.Net;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Soft integration with Cracker's Wither Storm Mod. It is accessed by reflection only,
 * so this mod loads fine (and does nothing here) when the Storm mod is absent.
 */
public final class Storms {
    private static final Logger LOG = LogUtils.getLogger();
    public static final ResourceLocation STORM = new ResourceLocation("witherstormmod", "wither_storm");
    private static final String EVENT = "nonamecrackers2.witherstormmod.api.common.event.WitherStormChangePhaseEvent";
    private static final String ENTITY = "nonamecrackers2.witherstormmod.common.entity.WitherStormEntity";

    /** Last phase seen per Storm, so loading a world never re-announces what already happened. */
    private static final Map<UUID, Integer> PHASES = new ConcurrentHashMap<>();
    private static LivingEntity cached;
    private static int lastScan = -1000;

    private Storms() {}

    public static void reset() { PHASES.clear(); cached = null; lastScan = -1000; }

    public static boolean isStorm(Entity e) {
        return e != null && STORM.equals(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void hook() {
        if (!ModList.get().isLoaded("witherstormmod")) return;
        try {
            Class<? extends Event> evt = (Class<? extends Event>) Class.forName(EVENT);
            Method toPhase = evt.getMethod("getToPhase");
            Method getEntity = evt.getMethod("getEntity");
            int max = maxPhase();
            Consumer<Object> listener = ev -> {
                try {
                    int phase = (int) toPhase.invoke(ev);
                    Entity storm = (Entity) getEntity.invoke(ev);
                    Integer prev = PHASES.put(storm.getUUID(), phase);
                    if (storm instanceof LivingEntity le) cached = le;
                    RoundStats.stormPhase(phase);
                    // phase restored from a save or set while the Storm is still loading in: remember it, say nothing
                    if (storm.tickCount < 40) return;
                    if (prev != null && phase <= prev) return; // repeats and rollbacks are not advances
                    Net.CHANNEL.send(PacketDistributor.ALL.noArg(), new Net.PhaseMsg(phase, max));
                } catch (ReflectiveOperationException ex) {
                    LOG.warn("Could not read Wither Storm phase", ex);
                }
            };
            MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class) evt, (Consumer) listener);
            LOG.info("Hooked Wither Storm phase events (max phase {})", max);
        } catch (ReflectiveOperationException | LinkageError ex) {
            LOG.warn("Wither Storm mod present but its API could not be hooked: {}", ex.toString());
        }
    }

    public static int maxPhase() {
        try {
            return Class.forName(ENTITY).getField("MAX_PHASE").getInt(null);
        } catch (ReflectiveOperationException | LinkageError ex) {
            return 6;
        }
    }

    public static int phaseOf(Entity storm) {
        try {
            return (int) storm.getClass().getMethod("getPhase").invoke(storm);
        } catch (ReflectiveOperationException | LinkageError ex) {
            return 0;
        }
    }

    /** The living Wither Storm, or null. Cached; a full entity scan runs at most once every 5 s. */
    public static LivingEntity find(MinecraftServer server) {
        if (cached != null && cached.isAlive() && !cached.isRemoved()) return cached;
        int now = server.getTickCount();
        if (now - lastScan < 100) return null;
        lastScan = now;
        cached = null;
        for (ServerLevel level : server.getAllLevels())
            for (Entity e : level.getAllEntities())
                if (isStorm(e) && e instanceof LivingEntity le && le.isAlive()) { cached = le; return le; }
        return null;
    }
}
