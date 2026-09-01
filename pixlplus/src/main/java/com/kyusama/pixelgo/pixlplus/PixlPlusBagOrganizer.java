package com.kyusama.pixelgo.pixlplus;

import com.pixelmonmod.pixelmon.api.battles.BagSection;
import com.pixelmonmod.pixelmon.items.PokeBallItem;
import com.pixelmonmod.pixelmon.items.TechnicalMoveItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

public final class PixlPlusBagOrganizer {
    public static final int OLD_BAG_SLOT_COUNT = 256;

    private PixlPlusBagOrganizer() {
    }

    public static IItemHandlerModifiable getInventory(ItemStack backpackStack) {
        return new PixlPlusInventory(backpackStack);
    }

    public static void organize(ItemStack backpackStack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            return;
        }

        IItemHandlerModifiable inventory = getInventory(backpackStack);
        int slotCount = Math.min(inventory.getSlots(), OLD_BAG_SLOT_COUNT);
        List<ItemStack> storedStacks = new ArrayList<>();
        for (int slot = 0; slot < slotCount; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                storedStacks.add(stack.copy());
            }
        }

        ItemStack[] arrangedStacks = arrangeStacks(storedStacks, slotCount);

        for (int slot = 0; slot < slotCount; slot++) {
            inventory.setStackInSlot(slot, arrangedStacks[slot]);
        }
    }

    public static ItemStack[] arrangeStacks(List<ItemStack> storedStacks, int slotCount) {
        ItemStack[] arrangedStacks = new ItemStack[slotCount];
        for (int slot = 0; slot < slotCount; slot++) {
            arrangedStacks[slot] = ItemStack.EMPTY;
        }

        storedStacks.sort(PixlPlusBagOrganizer::compareStacksForOrganization);
        List<ItemStack> overflow = new ArrayList<>();
        for (ItemStack stack : storedStacks) {
            PixlPlusBagSection section = getSection(stack);
            ItemStack remainder = insertIntoSection(stack.copy(), arrangedStacks, section);
            if (!remainder.isEmpty() && section != PixlPlusBagSection.MISC) {
                remainder = insertIntoSection(remainder, arrangedStacks, PixlPlusBagSection.MISC);
            }
            if (!remainder.isEmpty()) {
                remainder = insertIntoRange(remainder, arrangedStacks, 0, slotCount);
            }
            if (!remainder.isEmpty()) {
                overflow.add(remainder);
            }
        }

        for (ItemStack stack : overflow) {
            insertIntoRange(stack, arrangedStacks, 0, slotCount);
        }
        return arrangedStacks;
    }

    public static void depositApplicableItems(ItemStack backpackStack, Player player) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            return;
        }

        IItemHandlerModifiable backpackInventory = getInventory(backpackStack);
        Inventory playerInventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < playerInventory.getContainerSize(); slot++) {
            ItemStack stack = playerInventory.getItem(slot);
            if (slot < Inventory.getSelectionSize() || stack == player.getOffhandItem()) {
                continue;
            }
            if (!isAutoStashable(stack)) {
                continue;
            }

            ItemStack remainder = insertIntoBackpackSection(backpackInventory, stack.copy(), getSection(stack));
            if (remainder.getCount() != stack.getCount()) {
                playerInventory.setItem(slot, remainder);
                changed = true;
            }
        }

        if (changed) {
            playerInventory.setChanged();
            organize(backpackStack);
        }
    }

    public static ItemStack stashApplicableItem(ItemStack backpackStack, ItemStack stack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem) || !isAutoStashable(stack)) {
            return stack;
        }
        IItemHandlerModifiable backpackInventory = getInventory(backpackStack);
        ItemStack remainder = insertIntoBackpackSection(backpackInventory, stack.copy(), getSection(stack));
        if (remainder.getCount() != stack.getCount()) {
            organize(backpackStack);
        }
        return remainder;
    }

    public static int getStoredItemCount(ItemStack backpackStack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            return 0;
        }
        IItemHandlerModifiable inventory = getInventory(backpackStack);
        int count = 0;
        for (int slot = 0; slot < Math.min(inventory.getSlots(), OLD_BAG_SLOT_COUNT); slot++) {
            count += inventory.getStackInSlot(slot).getCount();
        }
        return count;
    }

    public static int getUsedSlotCount(ItemStack backpackStack) {
        if (!(backpackStack.getItem() instanceof PixlPlusBagItem)) {
            return 0;
        }
        IItemHandlerModifiable inventory = getInventory(backpackStack);
        int count = 0;
        for (int slot = 0; slot < Math.min(inventory.getSlots(), OLD_BAG_SLOT_COUNT); slot++) {
            if (!inventory.getStackInSlot(slot).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public static PixlPlusBagSection getSection(ItemStack stack) {
        if (stack.isEmpty()) {
            return PixlPlusBagSection.MISC;
        }
        if (stack.getItem() instanceof TechnicalMoveItem) {
            return PixlPlusBagSection.TMHM;
        }
        if (stack.getItem() instanceof PokeBallItem) {
            return PixlPlusBagSection.POKEBALL;
        }
        if (BagSection.POKEBALLS.isItem(stack)) {
            return PixlPlusBagSection.POKEBALL;
        }
        if (BagSection.HP.isItem(stack) || BagSection.STATUS_RESTORE.isItem(stack)) {
            return PixlPlusBagSection.HEAL;
        }
        if (BagSection.BATTLE_ITEMS.isItem(stack)) {
            return PixlPlusBagSection.BATTLE;
        }
        return PixlPlusBagSection.MISC;
    }

    public static boolean isAutoStashable(ItemStack stack) {
        return !stack.isEmpty()
                && !(stack.getItem() instanceof PixlPlusBagItem)
                && isStorableInBag(stack);
    }

    public static boolean isStorableInBag(ItemStack stack) {
        return !stack.isEmpty()
                && !(stack.getItem() instanceof PixlPlusBagItem)
                && (getSection(stack) != PixlPlusBagSection.MISC || isAllowedMiscPixelmonItem(stack));
    }

    private static boolean isAllowedMiscPixelmonItem(ItemStack stack) {
        String itemId = getItemSortKey(stack);
        if (!itemId.startsWith("pixelmon:")) {
            return false;
        }

        String className = stack.getItem().getClass().getName().toLowerCase();
        if (className.contains("blockitem")
                || className.contains(".tools.")
                || className.contains("armor")
                || className.contains("boat")
                || className.contains("camera")
                || className.contains("chisel")
                || className.contains("editor")
                || className.contains("hammer")
                || className.contains("painting")
                || className.contains("spawnden")
                || className.contains("spawngrotto")
                || className.contains("teleporter")
                || className.contains("uiele")) {
            return false;
        }

        return className.contains("helditems")
                || className.contains("helditem")
                || className.contains("berry")
                || className.contains("evolutionstone")
                || className.contains("fossil")
                || className.contains("abilitycapsule")
                || className.contains("abilitypatch")
                || className.contains("bottlecap")
                || className.contains("candy")
                || className.contains("expall")
                || className.contains("increaseev")
                || className.contains("mint")
                || className.contains("mochi")
                || className.contains("nectar")
                || className.contains("ppup")
                || className.contains("rarecandy")
                || className.contains("sacredash")
                || className.contains("valuable")
                || itemId.contains("exp_share")
                || itemId.contains("lucky_egg")
                || itemId.contains("rare_candy")
                || itemId.contains("bottle_cap")
                || itemId.contains("ability_capsule")
                || itemId.contains("ability_patch")
                || itemId.contains("_mint")
                || itemId.contains("_stone")
                || itemId.contains("fossil")
                || itemId.contains("candy")
                || itemId.contains("vitamin")
                || itemId.contains("feather")
                || itemId.contains("power_")
                || itemId.contains("macho_brace");
    }

    private static int compareStacksForOrganization(ItemStack left, ItemStack right) {
        PixlPlusBagSection leftSection = getSection(left);
        PixlPlusBagSection rightSection = getSection(right);
        int sectionCompare = Integer.compare(leftSection.ordinal(), rightSection.ordinal());
        if (sectionCompare != 0) {
            return sectionCompare;
        }

        if (leftSection == PixlPlusBagSection.TMHM) {
            int tmCompare = Comparator
                    .comparingInt(PixlPlusBagOrganizer::getTechnicalMoveGeneration)
                    .thenComparing(PixlPlusBagOrganizer::getTechnicalMovePrefix)
                    .thenComparingInt(PixlPlusBagOrganizer::getTechnicalMoveId)
                    .thenComparing(PixlPlusBagOrganizer::getItemSortKey)
                    .compare(left, right);
            if (tmCompare != 0) {
                return tmCompare;
            }
        }

        return Comparator
                .comparingInt(PixlPlusBagOrganizer::getItemFamilyRank)
                .thenComparing(PixlPlusBagOrganizer::getItemFamilyKey)
                .thenComparing(PixlPlusBagOrganizer::getItemSortKey)
                .compare(left, right);
    }

    private static int getItemFamilyRank(ItemStack stack) {
        String itemId = getItemSortKey(stack);
        String className = stack.getItem().getClass().getName().toLowerCase();
        if (itemId.endsWith("_plate")) {
            return 10;
        }
        if (itemId.contains("incense")) {
            return 20;
        }
        if (itemId.endsWith("_berry")) {
            return 30;
        }
        if (itemId.endsWith("_mint")) {
            return 40;
        }
        if (itemId.endsWith("_stone") || className.contains("evolutionstone")) {
            return 50;
        }
        if (itemId.contains("mega_stone") || itemId.endsWith("ite")) {
            return 60;
        }
        if (itemId.endsWith("_gem")) {
            return 70;
        }
        if (itemId.endsWith("_memory")) {
            return 80;
        }
        if (itemId.endsWith("_drive")) {
            return 90;
        }
        if (itemId.endsWith("_orb")) {
            return 100;
        }
        if (itemId.contains("fossil")) {
            return 110;
        }
        if (itemId.contains("candy")) {
            return 120;
        }
        if (itemId.contains("vitamin") || itemId.contains("feather") || itemId.contains("mochi")) {
            return 130;
        }
        if (itemId.startsWith("pixelmon:power_") || itemId.contains("macho_brace")) {
            return 140;
        }
        if (className.contains("helditems") || className.contains("helditem")) {
            return 150;
        }
        return 1000;
    }

    private static String getItemFamilyKey(ItemStack stack) {
        String itemId = getItemSortKey(stack);
        int separator = itemId.indexOf(':');
        String path = separator >= 0 ? itemId.substring(separator + 1) : itemId;
        if (path.endsWith("_plate")) {
            return "plate";
        }
        if (path.contains("incense")) {
            return "incense";
        }
        if (path.endsWith("_berry")) {
            return "berry";
        }
        if (path.endsWith("_mint")) {
            return "mint";
        }
        if (path.endsWith("_stone")) {
            return "stone";
        }
        if (path.endsWith("ite")) {
            return "mega_stone";
        }
        int suffix = path.lastIndexOf('_');
        return suffix >= 0 ? path.substring(suffix + 1) : path;
    }

    private static int getTechnicalMoveGeneration(ItemStack stack) {
        com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove move = getTechnicalMove(stack);
        return move == null ? Integer.MAX_VALUE : move.getGeneration();
    }

    private static String getTechnicalMovePrefix(ItemStack stack) {
        com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove move = getTechnicalMove(stack);
        return move == null ? "" : move.prefix();
    }

    private static int getTechnicalMoveId(ItemStack stack) {
        com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove move = getTechnicalMove(stack);
        return move == null ? Integer.MAX_VALUE : move.getId();
    }

    private static com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove getTechnicalMove(ItemStack stack) {
        if (!(stack.getItem() instanceof TechnicalMoveItem)) {
            return null;
        }
        return TechnicalMoveItem.getMove(stack);
    }

    private static String getItemSortKey(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static ItemStack insertIntoBackpackSection(
            IItemHandlerModifiable inventory,
            ItemStack stack,
            PixlPlusBagSection section) {
        if (!isStorableInBag(stack)) {
            return stack;
        }
        ItemStack remainder = insertIntoInventoryRange(
                inventory,
                stack,
                section.startSlot(),
                Math.min(section.endSlot(), inventory.getSlots()));
        if (!remainder.isEmpty() && section != PixlPlusBagSection.MISC) {
            remainder = insertIntoInventoryRange(
                    inventory,
                    remainder,
                    PixlPlusBagSection.MISC.startSlot(),
                    Math.min(PixlPlusBagSection.MISC.endSlot(), inventory.getSlots()));
        }
        return remainder;
    }

    private static ItemStack insertIntoInventoryRange(
            IItemHandlerModifiable inventory,
            ItemStack stack,
            int startSlot,
            int endSlot) {
        ItemStack remainder = stack;
        for (int slot = startSlot; slot < endSlot && !remainder.isEmpty(); slot++) {
            remainder = inventory.insertItem(slot, remainder, false);
        }
        return remainder;
    }

    private static ItemStack insertIntoSection(
            ItemStack stack,
            ItemStack[] arrangedStacks,
            PixlPlusBagSection section) {
        return insertIntoRange(stack, arrangedStacks, section.startSlot(), Math.min(section.endSlot(), arrangedStacks.length));
    }

    private static ItemStack insertIntoRange(ItemStack stack, ItemStack[] arrangedStacks, int startSlot, int endSlot) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack remainder = stack.copy();
        for (int slot = startSlot; slot < endSlot && !remainder.isEmpty(); slot++) {
            ItemStack existing = arrangedStacks[slot];
            if (!existing.isEmpty()
                    && ItemStack.isSameItemSameComponents(existing, remainder)
                    && existing.getCount() < existing.getMaxStackSize()) {
                int moveCount = Math.min(remainder.getCount(), existing.getMaxStackSize() - existing.getCount());
                existing.grow(moveCount);
                remainder.shrink(moveCount);
            }
        }

        for (int slot = startSlot; slot < endSlot && !remainder.isEmpty(); slot++) {
            if (arrangedStacks[slot].isEmpty()) {
                int moveCount = Math.min(remainder.getCount(), remainder.getMaxStackSize());
                ItemStack placed = remainder.copy();
                placed.setCount(moveCount);
                arrangedStacks[slot] = placed;
                remainder.shrink(moveCount);
            }
        }

        return remainder;
    }
}
