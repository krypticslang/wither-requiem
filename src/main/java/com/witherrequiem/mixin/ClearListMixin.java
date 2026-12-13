package com.witherrequiem.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lists paint their own dirt over the screen; here they only shade the backdrop. Their rows are already clipped. */
@Mixin(AbstractSelectionList.class)
public abstract class ClearListMixin {
    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V"))
    private void witherrequiem$shade(GuiGraphics g, ResourceLocation dirt, int x, int y, float u, float v, int w, int h, int tw, int th) {
        // The middle panel sits between header and footer; those two start at the top edge or run to the bottom one.
        if (!com.witherrequiem.client.Schedule.live()) g.blit(dirt, x, y, u, v, w, h, tw, th);
        else if (y > 0 && y + h < g.guiHeight()) g.fill(x, y, x + w, y + h, 0x70000000);
    }
}
