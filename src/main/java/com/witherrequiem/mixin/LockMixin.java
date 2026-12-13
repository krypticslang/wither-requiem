package com.witherrequiem.mixin;

import com.witherrequiem.client.Locked;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Typing the address by hand does not get anyone in early either. */
@Mixin(ConnectScreen.class)
public abstract class LockMixin {
    @Inject(method = "connect", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$lock(Minecraft mc, ServerAddress address, ServerData data, CallbackInfo ci) {
        if (Locked.refuse(address.getHost())) ci.cancel();
    }
}
