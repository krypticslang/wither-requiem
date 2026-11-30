package com.witherrequiem.item;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Spirit-box radio. Right-click toggles it; while ON anywhere in the inventory it carries voices across the veil. */
public class RadioItem extends Item {
    public RadioItem() { super(new Item.Properties().stacksTo(1)); }

    public static boolean isOn(ItemStack s) {
        CompoundTag t = s.getTag();
        return t != null && t.getBoolean("On");
    }

    public static boolean isSpeaking(ItemStack s) {
        CompoundTag t = s.getTag();
        return t != null && t.getBoolean("Speaking");
    }

    /** NBT flips constantly (speaking glow); that must never replay the equip animation. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(com.witherrequiem.client.RadioClient.INSTANCE);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean on = !isOn(stack);
        stack.getOrCreateTag().putBoolean("On", on);
        if (!level.isClientSide) {
            BlockPos p = player.blockPosition();
            level.playSound(null, p, (on ? com.witherrequiem.ModContent.RADIO_OPEN : com.witherrequiem.ModContent.RADIO_CLOSE).get(), SoundSource.PLAYERS, 0.8f, 1f);
            if (!on) stack.getOrCreateTag().putBoolean("Speaking", false);
            player.displayClientMessage(Component.literal(on ? "§dLa radio crepita... alguien escucha." : "§8La radio guarda silencio."), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag f) {
        tip.add(Component.literal(isOn(s) ? "§dEncendida" : "§8Apagada"));
        tip.add(Component.literal("§7Clic derecho para encender o apagar."));
    }
}
