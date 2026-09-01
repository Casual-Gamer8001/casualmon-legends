package com.kyusama.pixelgo.pixlplus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.SlotItemHandler;

public class PixlPlusMenu extends AbstractContainerMenu {
    public static final int VISIBLE_SECTION_SLOTS = 27;
    private static final int BAG_SLOT_COUNT = PixlPlusBagOrganizer.OLD_BAG_SLOT_COUNT;
    private static final int PLAYER_INV_START = BAG_SLOT_COUNT;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_START = PLAYER_INV_END;
    private static final int HOTBAR_END = HOTBAR_START + 9;
    public static final PixlPlusBagSection[] DISPLAY_SECTIONS = {
            PixlPlusBagSection.MISC,
            PixlPlusBagSection.POKEBALL,
            PixlPlusBagSection.TMHM,
            PixlPlusBagSection.HEAL,
            PixlPlusBagSection.BATTLE
    };

    private PixlPlusBagSection section = PixlPlusBagSection.MISC;
    private int sectionPage = 0;
    private final ItemStack bagStack;

    public PixlPlusMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf ignoredData) {
        this(containerId, playerInventory, findBag(playerInventory));
    }

    public PixlPlusMenu(int containerId, Inventory playerInventory, ItemStack bagStack) {
        super(PixlPlusMenus.BAG.get(), containerId);
        this.bagStack = bagStack;
        IItemHandlerModifiable bagInventory = PixlPlusBagOrganizer.getInventory(bagStack);

        for (PixlPlusBagSection bagSection : PixlPlusBagSection.values()) {
            int visibleIndex = 0;
            for (int slot = bagSection.startSlot(); slot < bagSection.endSlot(); slot++) {
                int pageSlot = visibleIndex % VISIBLE_SECTION_SLOTS;
                int x = 8 + (pageSlot % 9) * 18;
                int y = 32 + (pageSlot / 9) * 18;
                addSlot(new SectionSlot(bagInventory, slot, x, y, bagSection, visibleIndex, this));
                visibleIndex++;
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, column + row * 9 + 9, 8 + column * 18, 89 + row * 18));
            }
        }

        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 8 + column * 18, 147));
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= 0 && id < DISPLAY_SECTIONS.length) {
            section = DISPLAY_SECTIONS[id];
            sectionPage = 0;
            return true;
        }
        if (id == DISPLAY_SECTIONS.length) {
            return setSectionPage(sectionPage - 1);
        }
        if (id == DISPLAY_SECTIONS.length + 1) {
            return setSectionPage(sectionPage + 1);
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (slotIndex < PLAYER_INV_START) {
            if (!moveItemStackTo(stack, PLAYER_INV_START, HOTBAR_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!PixlPlusBagOrganizer.isStorableInBag(stack)) {
                return ItemStack.EMPTY;
            }
            PixlPlusBagSection targetSection = PixlPlusBagOrganizer.getSection(stack);
            if (!moveItemStackTo(stack, targetSection.startSlot(), targetSection.endSlot(), false)) {
                if (targetSection == PixlPlusBagSection.MISC
                        || !moveItemStackTo(stack, PixlPlusBagSection.MISC.startSlot(), PixlPlusBagSection.MISC.endSlot(), false)) {
                    return ItemStack.EMPTY;
                }
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        PixlPlusBagOrganizer.organize(bagStack);
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return !bagStack.isEmpty() && bagStack.getItem() instanceof PixlPlusBagItem;
    }

    public PixlPlusBagSection getSection() {
        return section;
    }

    public int getSectionPage() {
        return sectionPage;
    }

    public ItemStack getBagStack() {
        return bagStack;
    }

    public void setSection(PixlPlusBagSection section) {
        this.section = section;
        sectionPage = 0;
    }

    public boolean previousSectionPage() {
        return setSectionPage(sectionPage - 1);
    }

    public boolean nextSectionPage() {
        return setSectionPage(sectionPage + 1);
    }

    public int getVisibleBagSlot(int row, int column) {
        int sectionOffset = sectionPage * VISIBLE_SECTION_SLOTS + row * 9 + column;
        int slot = section.startSlot() + sectionOffset;
        return slot < section.endSlot() ? slot : -1;
    }

    private boolean setSectionPage(int page) {
        int clampedPage = Math.max(0, Math.min(section.pageCount() - 1, page));
        if (clampedPage == sectionPage) {
            return false;
        }
        sectionPage = clampedPage;
        return true;
    }

    private static ItemStack findBag(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof PixlPlusBagItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static class SectionSlot extends SlotItemHandler {
        private final PixlPlusBagSection section;
        private final int sectionIndex;
        private final PixlPlusMenu menu;

        SectionSlot(IItemHandlerModifiable itemHandler, int index, int xPosition, int yPosition, PixlPlusBagSection section, int sectionIndex, PixlPlusMenu menu) {
            super(itemHandler, index, xPosition, yPosition);
            this.section = section;
            this.sectionIndex = sectionIndex;
            this.menu = menu;
        }

        @Override
        public boolean isActive() {
            int pageStart = menu.getSectionPage() * VISIBLE_SECTION_SLOTS;
            return menu.getSection() == section
                    && sectionIndex >= pageStart
                    && sectionIndex < pageStart + VISIBLE_SECTION_SLOTS;
        }
    }
}
