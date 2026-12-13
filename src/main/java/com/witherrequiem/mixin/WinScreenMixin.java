package com.witherrequiem.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

/** The credits no longer pause a lone world: a paused game stops moving sounds, and theirs has to break. */
@Mixin(WinScreen.class)
public abstract class WinScreenMixin extends Screen {
    private WinScreenMixin(Component title) { super(title); }
    @Override public boolean isPauseScreen() { return false; }
}
