package com.witherrequiem.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Every button and slider in the game wears the Wither's purple. Only the colour changes. */
@Mixin({AbstractButton.class, AbstractSliderButton.class})
public abstract class PurpleButtonMixin {
    /** Once the Wither has the menu, plain buttons are drawn anew; sliders keep the tint. */
    @Redirect(method = "renderWidget", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitNineSliced(Lnet/minecraft/resources/ResourceLocation;IIIIIIIIII)V"))
    private void witherrequiem$style(GuiGraphics g, net.minecraft.resources.ResourceLocation sheet, int x, int y, int w, int h,
                                     int sliceW, int sliceH, int u, int v, int uOffset, int state) {
        if ((Object) this instanceof AbstractButton && com.witherrequiem.client.Home.corruption() >= .6F) {
            g.setColor(1, 1, 1, 1);
            com.witherrequiem.client.ButtonStyle.draw(g, x, y, w, h, state);
        } else g.blitNineSliced(sheet, x, y, w, h, sliceW, sliceH, u, v, uOffset, state);
    }
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;setColor(FFFF)V", ordinal = 0))
    private void witherrequiem$purple(GuiGraphics g, float r, float green, float b, float alpha) {
        float taken = com.witherrequiem.client.Home.corruption();
        g.setColor(r * (1 - .2F * taken), green * (1 - .44F * taken), b, alpha);
    }
}
