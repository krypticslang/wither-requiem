package com.witherrequiem.mixin;

import com.witherrequiem.client.Home;
import net.minecraft.client.GameNarrator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the burnt voice is talking, the real narrator keeps quiet: one voice, not two. */
@Mixin(GameNarrator.class)
public abstract class NarratorMixin {
    @Inject(method = {"sayChat", "say", "sayNow(Lnet/minecraft/network/chat/Component;)V", "sayNow(Ljava/lang/String;)V"}, at = @At("HEAD"), cancellable = true)
    private void witherrequiem$hush(CallbackInfo ci) {
        if (Home.voiceBurning()) ci.cancel();
    }
}
