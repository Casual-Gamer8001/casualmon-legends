package com.kyusama.pixelgo.pixlplus;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class PixlPlusBagItem extends Item {
    public PixlPlusBagItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            PixlPlusBagOrganizer.organize(stack);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(new SimpleMenuProvider(
                        (containerId, inventory, menuPlayer) -> new PixlPlusMenu(containerId, inventory, stack),
                        Component.translatable("item.pixlplus.bag")));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide && entity.tickCount % 20 == 0) {
            if (entity instanceof Player player) {
                PixlPlusBagOrganizer.depositApplicableItems(stack, player);
            }
            PixlPlusBagOrganizer.organize(stack);
        }
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            java.util.List<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal(PixlPlusBagOrganizer.getStoredItemCount(stack)
                        + " items in "
                        + PixlPlusBagOrganizer.getUsedSlotCount(stack)
                        + "/"
                        + PixlPlusBagOrganizer.OLD_BAG_SLOT_COUNT
                        + " slots")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Right-click applicable Pixelmon items onto the bag to stash them.")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Sections: TM/HM, Poke Balls, Heal, Battle, Misc")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return PixlPlusBagOrganizer.getUsedSlotCount(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * PixlPlusBagOrganizer.getUsedSlotCount(stack)
                / PixlPlusBagOrganizer.OLD_BAG_SLOT_COUNT);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xD23F3F;
    }

    @Override
    public boolean overrideOtherStackedOnMe(
            ItemStack bagStack,
            ItemStack carriedStack,
            Slot slot,
            ClickAction action,
            Player player,
            SlotAccess carriedSlot) {
        if (action != ClickAction.SECONDARY || carriedStack.isEmpty()) {
            return super.overrideOtherStackedOnMe(bagStack, carriedStack, slot, action, player, carriedSlot);
        }

        ItemStack remainder = PixlPlusBagOrganizer.stashApplicableItem(bagStack, carriedStack);
        if (remainder.getCount() == carriedStack.getCount()) {
            return super.overrideOtherStackedOnMe(bagStack, carriedStack, slot, action, player, carriedSlot);
        }

        carriedSlot.set(remainder);
        return true;
    }
}
