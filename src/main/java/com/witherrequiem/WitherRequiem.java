package com.witherrequiem;

import com.witherrequiem.net.Net;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(WitherRequiem.MOD_ID)
public class WitherRequiem {
    public static final String MOD_ID = "witherrequiem";

    public WitherRequiem() {
        ModContent.register(FMLJavaModLoadingContext.get().getModEventBus());
        ModParticles.register(FMLJavaModLoadingContext.get().getModEventBus());
        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> { Net.init(); com.witherrequiem.server.Storms.hook(); com.witherrequiem.server.MorphGuard.register(); }));
    }
}
