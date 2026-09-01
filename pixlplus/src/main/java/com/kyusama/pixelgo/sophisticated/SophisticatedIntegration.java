package com.kyusama.pixelgo.sophisticated;

import com.kyusama.pixelgo.pixlplus.PixlPlusBagItem;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagOrganizer;
import com.pixelmonmod.pixelmon.api.battles.BagSection;
import com.pixelmonmod.pixelmon.api.battles.BattleItemScanner;
import com.pixelmonmod.pixelmon.items.ItemData;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

public class SophisticatedIntegration {
    private static final Map<String, Long> LAST_EQUIPPED_BAG_SCAN = new ConcurrentHashMap<>();

    public SophisticatedIntegration() {
        BattleItemScanner.addScanner(new BattleItemScanner.InventoryScanner(
                stack -> !stack.isEmpty(),
                SophisticatedIntegration::scanBackpack,
                SophisticatedIntegration::findItem,
                SophisticatedIntegration::consumeItem));
    }

    private static void scanBackpack(
            ServerPlayer player,
            BagSection bagSection,
            List<ItemStack> ignoredItems,
            ItemStack backpackStack,
            List<ItemData> foundItems) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            BattleItemScanner.addItem(bagSection, backpackStack, foundItems);
            ItemStack equippedBag = findEquippedBag(player);
            if (equippedBag.isEmpty() || !shouldScanEquippedBag(player, bagSection)) {
                return;
            }
            backpackStack = equippedBag;
        }

        PixlPlusBagOrganizer.organize(backpackStack);
        IItemHandlerModifiable inventory = getInventory(backpackStack);
        List<ItemStack> backpackItems = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            backpackItems.add(inventory.getStackInSlot(slot));
        }

        BattleItemScanner.checkInventory(player, bagSection, backpackItems, false, foundItems);
    }

    private static ItemStack findItem(ServerPlayer player, ItemStack backpackStack, ItemStack targetStack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            ItemStack equippedItem = findItemInBag(findEquippedBag(player), targetStack);
            if (!equippedItem.isEmpty()) {
                return equippedItem;
            }
            return BattleItemScanner.findItemFromIterable(targetStack, 1, ignored -> backpackStack);
        }

        return findItemInBag(backpackStack, targetStack);
    }

    private static ItemStack findItemInBag(ItemStack backpackStack, ItemStack targetStack) {
        if (backpackStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        PixlPlusBagOrganizer.organize(backpackStack);
        IItemHandlerModifiable inventory = getInventory(backpackStack);
        return BattleItemScanner.findItemFromIterable(targetStack, inventory.getSlots(), inventory::getStackInSlot);
    }

    private static ItemStack consumeItem(ServerPlayer player, ItemStack backpackStack, ItemStack targetStack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            ItemStack consumedFromEquipped = consumeItemFromBag(findEquippedBag(player), targetStack);
            if (!consumedFromEquipped.isEmpty()) {
                return consumedFromEquipped;
            }
            if (ItemStack.isSameItem(backpackStack, targetStack)
                    && ItemStack.isSameItemSameComponents(backpackStack, targetStack)) {
                ItemStack consumed = backpackStack.copy();
                consumed.setCount(1);
                backpackStack.shrink(1);
                return consumed;
            }
            return ItemStack.EMPTY;
        }

        return consumeItemFromBag(backpackStack, targetStack);
    }

    private static ItemStack consumeItemFromBag(ItemStack backpackStack, ItemStack targetStack) {
        if (backpackStack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        PixlPlusBagOrganizer.organize(backpackStack);
        IItemHandlerModifiable inventory = getInventory(backpackStack);
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (ItemStack.isSameItem(stack, targetStack) && ItemStack.isSameItemSameComponents(stack, targetStack)) {
                return inventory.extractItem(slot, 1, false);
            }
        }

        return ItemStack.EMPTY;
    }

    private static IItemHandlerModifiable getInventory(ItemStack backpackStack) {
        return PixlPlusBagOrganizer.getInventory(backpackStack);
    }

    private static ItemStack findEquippedBag(ServerPlayer player) {
        SlotEntryReference equippedBag = AccessoriesCapability.getOptionally(player)
                .map(capability -> capability.getFirstEquipped(stack -> stack.getItem() instanceof PixlPlusBagItem))
                .orElse(null);
        if (equippedBag != null && equippedBag.stack().getItem() instanceof PixlPlusBagItem) {
            return equippedBag.stack();
        }
        return ItemStack.EMPTY;
    }

    private static boolean shouldScanEquippedBag(ServerPlayer player, BagSection bagSection) {
        String key = player.getUUID() + ":" + bagSection.name();
        long gameTime = player.level().getGameTime();
        Long previous = LAST_EQUIPPED_BAG_SCAN.put(key, gameTime);
        return previous == null || previous != gameTime;
    }
}
