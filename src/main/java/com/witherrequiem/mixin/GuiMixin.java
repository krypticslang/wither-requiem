package com.witherrequiem.mixin;

import com.witherrequiem.SpiritContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Client only: while the toxin is on you, your hearts are the sickly green ones, or golden while Fortified. The sheet keeps the vanilla layout, so only the picture changes. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    private static boolean witherrequiem$golden(net.minecraft.world.entity.player.Player p) {
        return p.hasEffect(SpiritContent.FORTIFIED.get()) || com.witherrequiem.client.SpiritVisuals.shielded(p.getId()); // as long as the shields orbit
    }
    private static final ResourceLocation TOXIC = new ResourceLocation("witherrequiem", "textures/gui/toxin_icons.png");
    private static final ResourceLocation FORTIFIED = new ResourceLocation("witherrequiem", "textures/gui/fortified_icons.png");

    @Inject(method = "renderHeart", at = @At("HEAD"), cancellable = true)
    private void witherrequiem$toxicHeart(GuiGraphics g, @Coerce Object type, int x, int y, int v, boolean blinking, boolean half, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(type instanceof Enum<?> kind) || !"NORMAL".equals(kind.name()) || !(player.hasEffect(SpiritContent.NEURAL.get()) || witherrequiem$golden(player))) return;
        g.blit(witherrequiem$golden(player) ? FORTIFIED : TOXIC, x, y, 52 + 9 * ((half ? 1 : 0) + (blinking ? 2 : 0)), v + 90 * com.witherrequiem.client.SpiritVisuals.heartFrame(), 9, 9);
        ci.cancel();
    }
}
