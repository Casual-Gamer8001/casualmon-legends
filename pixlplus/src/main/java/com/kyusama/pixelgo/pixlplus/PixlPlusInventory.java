package com.kyusama.pixelgo.pixlplus;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.ItemStackHandler;
import java.util.ArrayList;
import java.util.List;

public class PixlPlusInventory extends ItemStackHandler {
    private final ItemStack bagStack;

    public PixlPlusInventory(ItemStack bagStack) {
        super(loadStacks(bagStack));
        this.bagStack = bagStack;
    }

    @Override
    protected void onContentsChanged(int slot) {
        bagStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(stacks));
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (!PixlPlusBagOrganizer.isStorableInBag(stack)) {
            return false;
        }
        PixlPlusBagSection section = PixlPlusBagOrganizer.getSection(stack);
        return section == PixlPlusBagSection.MISC
                || (slot >= section.startSlot() && slot < section.endSlot())
                || (slot >= PixlPlusBagSection.MISC.startSlot() && slot < PixlPlusBagSection.MISC.endSlot());
    }

    private static NonNullList<ItemStack> loadStacks(ItemStack bagStack) {
        NonNullList<ItemStack> stacks = NonNullList.withSize(PixlPlusBagOrganizer.OLD_BAG_SLOT_COUNT, ItemStack.EMPTY);
        ItemContainerContents contents = bagStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        List<ItemStack> storedStacks = new ArrayList<>();
        for (ItemStack stack : contents.nonEmptyItemsCopy()) {
            if (PixlPlusBagOrganizer.isStorableInBag(stack)) {
                storedStacks.add(stack);
            }
        }
        ItemStack[] arrangedStacks = PixlPlusBagOrganizer.arrangeStacks(storedStacks, stacks.size());
        for (int slot = 0; slot < arrangedStacks.length; slot++) {
            stacks.set(slot, arrangedStacks[slot]);
        }
        return stacks;
    }
}
