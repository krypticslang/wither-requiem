package com.witherrequiem.mixin;

import com.witherrequiem.client.Home;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The window's name, once the Wither has the menu. */
@Mixin(Minecraft.class)
public abstract class TitleMixin {
    @Inject(method = "createTitle", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$name(CallbackInfoReturnable<String> cir) {
        if (Home.dressed() >= 1) cir.setReturnValue("Wither Requiem");
    }
}
