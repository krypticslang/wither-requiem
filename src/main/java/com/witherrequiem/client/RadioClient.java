package com.witherrequiem.client;

import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** The radio's idle / talking animations live in its textures (animated strips); the hand itself never moves. */
public final class RadioClient implements IClientItemExtensions {
    public static final RadioClient INSTANCE = new RadioClient();

    private RadioClient() {}
}
