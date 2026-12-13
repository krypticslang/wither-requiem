package com.witherrequiem.mixin;

import com.witherrequiem.client.Heap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The loading screen is held up on purpose until the heads cover it; then they fall away with the menu already behind. */
@Mixin(LoadingOverlay.class)
public abstract class HeapMixin {
    @Shadow private long fadeOutStart;
    @Unique private long witherrequiem$falling;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$hold(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        if (!Heap.pending() || fadeOutStart < 0) return;
        long now = Util.getMillis();
        if (witherrequiem$falling == 0) {
            if (!Heap.full()) {
                fadeOutStart = now; // as far as the game knows, its fade has only just begun
                return;
            }
            witherrequiem$falling = now;
        }
        var mc = Minecraft.getInstance();
        float fading = (now - witherrequiem$falling) / 1000F;
        if (mc.screen != null) mc.screen.render(g, 0, 0, partial);
        Heap.draw(g, mouseX, mouseY, fading);
        if (fading > 2.2F) {
            Heap.done();
            mc.setOverlay(null);
        }
        ci.cancel();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void witherrequiem$heads(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        Heap.draw(g, mouseX, mouseY, -1);
    }
}
