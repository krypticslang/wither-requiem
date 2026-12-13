package com.witherrequiem.mixin;

import com.witherrequiem.client.Backdrop;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Screen.class)
public abstract class BackdropMixin {
    @Redirect(method = "renderDirtBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIIFFIIII)V"))
    private void witherrequiem$backdrop(GuiGraphics g, ResourceLocation dirt, int x, int y, int z, float u, float v, int w, int h, int tw, int th) {
        if (com.witherrequiem.client.Schedule.live()) Backdrop.draw(g);
        else g.blit(dirt, x, y, z, u, v, w, h, tw, th);
    }
}
