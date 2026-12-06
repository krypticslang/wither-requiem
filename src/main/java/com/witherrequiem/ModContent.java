package com.witherrequiem;

import com.witherrequiem.item.RadioItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Items and blocks of the mod. */
public final class ModContent {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WitherRequiem.MOD_ID);

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, WitherRequiem.MOD_ID);
    public static final RegistryObject<SoundEvent> RADIO_OPEN = sound("radio_open");
    public static final RegistryObject<SoundEvent> RADIO_CLOSE = sound("radio_close");
    public static final RegistryObject<SoundEvent> RADIO_PRESS = sound("radio_press");

    public static final RegistryObject<SoundEvent> DRAGON_SONG = sound("dragon_battle");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(WitherRequiem.MOD_ID, name)));
    }

    /** Spirit-box radio: toggled on/off; while on it links the living and the dead. */
    public static final RegistryObject<Item> RADIO = ITEMS.register("radio", RadioItem::new);

    private ModContent() {}

    public static void register(IEventBus bus) {
        SpiritContent.register(bus);
        ITEMS.register(bus);
        SOUNDS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(RADIO);
            }
        });
    }
}
