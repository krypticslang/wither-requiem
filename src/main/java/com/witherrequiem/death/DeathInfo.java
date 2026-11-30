package com.witherrequiem.death;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Immutable snapshot of a death, built on the server and shipped to clients.
 * Names are {@link Component}s so that translations resolve in each client's own language.
 */
public final class DeathInfo {
    private static final int MAX_NAME = 128;

    public final UUID victimId;
    public final String victimName;
    /** Damage type id, e.g. {@code minecraft:fall}. */
    public final String causeKey;
    public final DeathCategory category;
    @Nullable public final ResourceLocation killerType;
    @Nullable public final Component killerName;
    public final boolean killerIsPlayer;
    @Nullable public final Component weaponName;
    /** The real vanilla death message, authoritative fallback text. */
    public final Component vanillaMessage;
    public final int score;

    public DeathInfo(UUID victimId, String victimName, String causeKey, DeathCategory category,
                     @Nullable ResourceLocation killerType, @Nullable Component killerName, boolean killerIsPlayer,
                     @Nullable Component weaponName, Component vanillaMessage, int score) {
        this.victimId = victimId;
        this.victimName = victimName;
        this.causeKey = causeKey;
        this.category = category;
        this.killerType = killerType;
        this.killerName = killerName;
        this.killerIsPlayer = killerIsPlayer;
        this.weaponName = weaponName;
        this.vanillaMessage = vanillaMessage;
        this.score = score;
    }

    public boolean hasKiller() {
        return killerName != null;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(victimId);
        buf.writeUtf(victimName, MAX_NAME);
        buf.writeUtf(causeKey, MAX_NAME);
        buf.writeEnum(category);
        buf.writeBoolean(killerName != null);
        if (killerName != null) {
            buf.writeBoolean(killerType != null);
            if (killerType != null) buf.writeResourceLocation(killerType);
            buf.writeComponent(killerName);
            buf.writeBoolean(killerIsPlayer);
        }
        buf.writeBoolean(weaponName != null);
        if (weaponName != null) buf.writeComponent(weaponName);
        buf.writeComponent(vanillaMessage);
        buf.writeVarInt(score);
    }

    public static DeathInfo read(FriendlyByteBuf buf) {
        UUID victimId = buf.readUUID();
        String victimName = buf.readUtf(MAX_NAME);
        String causeKey = buf.readUtf(MAX_NAME);
        DeathCategory category = buf.readEnum(DeathCategory.class);
        ResourceLocation killerType = null;
        Component killerName = null;
        boolean killerIsPlayer = false;
        if (buf.readBoolean()) {
            if (buf.readBoolean()) killerType = buf.readResourceLocation();
            killerName = buf.readComponent();
            killerIsPlayer = buf.readBoolean();
        }
        Component weapon = buf.readBoolean() ? buf.readComponent() : null;
        Component vanilla = buf.readComponent();
        int score = buf.readVarInt();
        return new DeathInfo(victimId, victimName, causeKey, category, killerType, killerName, killerIsPlayer, weapon, vanilla, score);
    }
}
