package com.witherrequiem.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.loading.ForgeLoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A purple veil over the loading screen. The very first window is drawn before any mod exists and stays as it is. */
@Mixin(ForgeLoadingOverlay.class)
public abstract class PurpleLoadingMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void witherrequiem$veil(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        // Forge draws this screen in its own coordinates: overshoot on every side.
        int w = g.guiWidth() * 8, h = g.guiHeight() * 8;
        g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), -w, -h, w, h, 0xB42A0850);
    }
}
