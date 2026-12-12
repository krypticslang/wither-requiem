package com.witherrequiem.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import com.witherrequiem.net.Net;
import net.minecraft.client.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.settings.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import java.io.IOException;
import java.nio.file.Files;

@Mod.EventBusSubscriber(modid="witherrequiem", value=Dist.CLIENT)
public final class GhostControls {
    private static final IKeyConflictContext SPECTATOR = new IKeyConflictContext() {
        public boolean isActive() { return Minecraft.getInstance().screen == null && (SpectatorUi.spectating() || GhostHud.piloting()); }
        public boolean conflicts(IKeyConflictContext other) { return other == this; }
    };
    static KeyMapping binding(String name, int number) {
        return new KeyMapping("key.witherrequiem." + name, SPECTATOR, InputConstants.Type.KEYSYM, number, "key.categories.witherrequiem");
    }

    @SubscribeEvent public static void login(ClientPlayerNetworkEvent.LoggingIn e) {
        var marker = FMLPaths.CONFIGDIR.get().resolve("witherrequiem-controls-v2");
        if (Files.exists(marker)) return;
        int[] former = {InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_J, InputConstants.KEY_K};
        boolean changed = false;
        for (int i = 0; i < former.length; i++) {
            KeyMapping key = GhostHud.KEYS[i];
            if (key.getKey().equals(InputConstants.Type.KEYSYM.getOrCreate(former[i])) && key.getKeyModifier() == KeyModifier.NONE) {
                key.setToDefault();
                changed = true;
            }
        }
        if (changed) {
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        }
        try { Files.createFile(marker); }
        catch (IOException ex) { LogUtils.getLogger().warn("Could not record ghost control migration", ex); }
    }

    @SubscribeEvent public static void key(InputEvent.Key e) {
        input(InputConstants.getKey(e.getKey(), e.getScanCode()), e.getAction());
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Post e) {
        input(InputConstants.Type.MOUSE.getOrCreate(e.getButton()), e.getAction());
    }
    private static void input(InputConstants.Key input, int action) {
        var mc = Minecraft.getInstance();
        if (action == InputConstants.RELEASE && mc.options.keyUse.isActiveAndMatches(input)) AimGuide.release(); // letting go does the aimed move
        if (action == InputConstants.RELEASE || !SPECTATOR.isActive()) return;
        if (action == InputConstants.PRESS && mc.options.keyAttack.isActiveAndMatches(input) && AimGuide.cancel()) {
            while (mc.options.keyAttack.consumeClick()) {} // a hit while aiming only calls it off
            return;
        }
        for (int i = 0; i < GhostHud.KEYS.length; i++) {
            KeyMapping mapping = GhostHud.KEYS[i];
            if (!mapping.isActiveAndMatches(input)) continue;
            // Forge queues all matching bindings. Strip only the spectator hotbar click for this binding.
            for (KeyMapping slot : mc.options.keyHotbarSlots)
                if (slot.isActiveAndMatches(input)) while (slot.consumeClick()) {}
            while (mapping.consumeClick()) {}
            if (action == InputConstants.PRESS) GhostHud.press(i);
            return;
        }
        if (GhostHud.armed() && (mc.options.keyAttack.isActiveAndMatches(input) || mc.options.keyUse.isActiveAndMatches(input))) {
            while (mc.options.keyAttack.consumeClick()) {}
            while (mc.options.keyUse.consumeClick()) {}
            if (action == InputConstants.PRESS) {
                if (mc.options.keyUse.isActiveAndMatches(input) && GhostHud.armedCycles()) SurvivorTarget.cycle(); // right click picks the next survivor
                else GhostHud.fireArmed(); // a click confirms what the key armed
            }
            return;
        }
        if (!mc.options.keyUse.isActiveAndMatches(input)) return;
        while (mc.options.keyUse.consumeClick()) {}
        if (action != InputConstants.PRESS) return;
        if (GhostHud.piloting() && AimGuide.press(mc.player.isShiftKeyDown() && GhostHud.hasSecondMove())) return;
        if (GhostHud.piloting()) Net.CHANNEL.sendToServer(new Net.PilotInput(mc.player.isShiftKeyDown() && GhostHud.hasSecondMove() ? 64 : 128, mc.player.getYRot(), mc.player.getXRot()));
        else SurvivorTarget.cycle();
    }

    private GhostControls() {}
}
