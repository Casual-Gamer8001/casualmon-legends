package com.kyusama.pixelgo.pixlplus.client;

import com.kyusama.pixelgo.Backpack;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagSection;
import com.kyusama.pixelgo.pixlplus.PixlPlusMenu;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagOrganizer;
import com.kyusama.pixelgo.pixlplus.network.PixlPlusNetwork.UseTmFromBagPayload;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.client.storage.ClientStorageManager;
import com.pixelmonmod.pixelmon.items.HeldItem;
import com.pixelmonmod.pixelmon.items.TechnicalMoveItem;
import com.pixelmonmod.pixelmon.items.medicine.MedicineItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class PixlPlusScreen extends AbstractContainerScreen<PixlPlusMenu> {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Backpack.MODID, "textures/gui/bag.png");
    private static final int TAB_X = 7;
    private static final int TAB_Y = 14;
    private static final int TAB_SIZE = 16;
    private static final int PREV_PAGE_BUTTON_ID = PixlPlusMenu.DISPLAY_SECTIONS.length;
    private static final int NEXT_PAGE_BUTTON_ID = PixlPlusMenu.DISPLAY_SECTIONS.length + 1;
    private int pendingTmSlot = -1;
    private int pendingConfirmPartySlot = -1;

    public PixlPlusScreen(PixlPlusMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = 176;
        imageHeight = 171;
        titleLabelX = 151;
        titleLabelY = 5;
        inventoryLabelX = 8;
        inventoryLabelY = 172;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        renderPartySelector(guiGraphics);
        renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        guiGraphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        drawSectionTabs(guiGraphics);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int clickedTab = getClickedTab(mouseX, mouseY);
        if (clickedTab >= 0) {
            pendingTmSlot = -1;
            selectSection(clickedTab, PixlPlusMenu.DISPLAY_SECTIONS[clickedTab]);
            return true;
        }
        int pageButton = getClickedPageButton(mouseX, mouseY);
        if (pageButton >= 0) {
            pendingTmSlot = -1;
            if (pageButton == PREV_PAGE_BUTTON_ID) {
                menu.previousSectionPage();
            } else {
                menu.nextSectionPage();
            }
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, pageButton);
            }
            return true;
        }
        if (pendingTmSlot >= 0) {
            int partySlot = getClickedPartySlot(mouseX, mouseY);
            if (partySlot >= 0) {
                if (requiresHeldSwapConfirmation(partySlot)) {
                    if (pendingConfirmPartySlot != partySlot) {
                        pendingConfirmPartySlot = partySlot;
                        return true;
                    }
                }
                PacketDistributor.sendToServer(new UseTmFromBagPayload(pendingTmSlot, partySlot));
                pendingTmSlot = -1;
                pendingConfirmPartySlot = -1;
                return true;
            }
        }
        int bagSlot = getClickedVisibleBagSlot(mouseX, mouseY);
        if (bagSlot >= 0) {
            ItemStack stack = menu.getSlot(bagSlot).getItem();
            if (stack.getItem() instanceof TechnicalMoveItem
                    || stack.getItem() instanceof MedicineItem
                    || stack.getItem() instanceof HeldItem) {
                pendingTmSlot = bagSlot;
                pendingConfirmPartySlot = -1;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void drawSectionTabs(GuiGraphics guiGraphics) {
        for (int i = 0; i < PixlPlusMenu.DISPLAY_SECTIONS.length; i++) {
            PixlPlusBagSection section = PixlPlusMenu.DISPLAY_SECTIONS[i];
            int x = leftPos + TAB_X + i * 18;
            int y = topPos + TAB_Y;
            int sourceY = menu.getSection() == section ? 187 : 171;
            guiGraphics.blit(BACKGROUND, x, y, i * 16, sourceY, TAB_SIZE, TAB_SIZE);
        }
        drawPageButtons(guiGraphics);
    }

    private void drawPageButtons(GuiGraphics guiGraphics) {
        int pageCount = menu.getSection().pageCount();
        if (pageCount <= 1) {
            return;
        }
        int x = leftPos + 113;
        int y = topPos + 14;
        guiGraphics.fill(x, y, x + 15, y + 14, 0xFF777777);
        guiGraphics.fill(x + 34, y, x + 49, y + 14, 0xFF777777);
        guiGraphics.drawString(font, Component.literal("<"), x + 5, y + 3, 0xFFFFFF, false);
        guiGraphics.drawString(font, Component.literal(">"), x + 39, y + 3, 0xFFFFFF, false);
        guiGraphics.drawString(font,
                Component.literal((menu.getSectionPage() + 1) + "/" + pageCount),
                x + 17,
                y + 3,
                0x404040,
                false);
    }

    private int getClickedTab(double mouseX, double mouseY) {
        int relativeX = (int) mouseX - leftPos;
        int relativeY = (int) mouseY - topPos;
        if (relativeY < TAB_Y || relativeY >= TAB_Y + TAB_SIZE) {
            return -1;
        }
        for (int i = 0; i < PixlPlusMenu.DISPLAY_SECTIONS.length; i++) {
            int x = TAB_X + i * 18;
            if (relativeX >= x && relativeX < x + TAB_SIZE) {
                return i;
            }
        }
        return -1;
    }

    private int getClickedPageButton(double mouseX, double mouseY) {
        if (menu.getSection().pageCount() <= 1) {
            return -1;
        }
        int relativeX = (int) mouseX - leftPos;
        int relativeY = (int) mouseY - topPos;
        int x = 113;
        int y = 14;
        if (relativeY < y || relativeY >= y + 14) {
            return -1;
        }
        if (relativeX >= x && relativeX < x + 15) {
            return PREV_PAGE_BUTTON_ID;
        }
        if (relativeX >= x + 34 && relativeX < x + 49) {
            return NEXT_PAGE_BUTTON_ID;
        }
        return -1;
    }

    private int getClickedVisibleBagSlot(double mouseX, double mouseY) {
        int relativeX = (int) mouseX - leftPos;
        int relativeY = (int) mouseY - topPos;
        if (relativeX < 8 || relativeX >= 170 || relativeY < 32 || relativeY >= 86) {
            return -1;
        }
        int column = (relativeX - 8) / 18;
        int row = (relativeY - 32) / 18;
        if (column < 0 || column >= 9 || row < 0 || row >= 3) {
            return -1;
        }
        return menu.getVisibleBagSlot(row, column);
    }

    private void renderPartySelector(GuiGraphics guiGraphics) {
        if (pendingTmSlot < 0) {
            return;
        }
        int x = leftPos + imageWidth + 4;
        int y = topPos + 18;
        guiGraphics.fill(x - 3, y - 13, x + 158, y + 112, 0xDD202020);
        guiGraphics.drawString(font, Component.literal(getPartySelectorTitle()), x, y - 10, 0xFFFFFF, false);
        PlayerPartyStorage party = ClientStorageManager.party();
        for (int i = 0; i < 6; i++) {
            int buttonY = y + i * 18;
            Pokemon pokemon = party == null ? null : party.get(i);
            boolean selectable = pokemon != null;
            boolean confirming = pendingConfirmPartySlot == i;
            int outerColor = selectable ? (confirming ? 0xFFFFD166 : 0xFF777777) : 0xFF444444;
            int innerColor = selectable ? (confirming ? 0xFFFFE8A3 : 0xFFB0B0B0) : 0xFF666666;
            guiGraphics.fill(x, buttonY, x + 152, buttonY + 16, outerColor);
            guiGraphics.fill(x + 1, buttonY + 1, x + 151, buttonY + 15, innerColor);
            String label = getPartySlotLabel(i, pokemon, confirming);
            guiGraphics.drawString(font, Component.literal(label), x + 4, buttonY + 4, selectable ? 0x202020 : 0xAAAAAA, false);
        }
    }

    private int getClickedPartySlot(double mouseX, double mouseY) {
        int x = leftPos + imageWidth + 4;
        int y = topPos + 18;
        int relativeX = (int) mouseX - x;
        int relativeY = (int) mouseY - y;
        if (relativeX < 0 || relativeX >= 152 || relativeY < 0 || relativeY >= 108) {
            return -1;
        }
        int slot = relativeY / 18;
        return slot >= 0 && slot < 6 ? slot : -1;
    }

    private String getPartySelectorTitle() {
        ItemStack stack = getPendingStack();
        if (stack.getItem() instanceof HeldItem) {
            return "Equip on";
        }
        if (stack.getItem() instanceof MedicineItem) {
            return "Use on";
        }
        return "Teach to";
    }

    private String getPartySlotLabel(int slot, Pokemon pokemon, boolean confirming) {
        if (pokemon == null) {
            return "Slot " + (slot + 1) + ": Empty";
        }
        String name = pokemon.getDisplayName().getString();
        ItemStack heldItem = pokemon.getHeldItem();
        String heldText = heldItem.isEmpty() ? "No held item" : "Holds " + heldItem.getHoverName().getString();
        if (confirming) {
            return "Click again: " + name;
        }
        return (slot + 1) + ": " + name + " - " + heldText;
    }

    private boolean requiresHeldSwapConfirmation(int partySlot) {
        ItemStack stack = getPendingStack();
        if (!(stack.getItem() instanceof HeldItem)) {
            return false;
        }
        PlayerPartyStorage party = ClientStorageManager.party();
        Pokemon pokemon = party == null ? null : party.get(partySlot);
        return pokemon != null && !pokemon.getHeldItem().isEmpty();
    }

    private ItemStack getPendingStack() {
        if (pendingTmSlot < 0 || pendingTmSlot >= menu.slots.size()) {
            return ItemStack.EMPTY;
        }
        return menu.getSlot(pendingTmSlot).getItem();
    }

    private void selectSection(int buttonId, PixlPlusBagSection section) {
        menu.setSection(section);
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, buttonId);
        }
    }

    private static Component tabTitle(PixlPlusBagSection section) {
        return switch (section) {
            case TMHM -> Component.literal("TM/HM");
            case POKEBALL -> Component.literal("Balls");
            case HEAL -> Component.literal("Heal");
            case BATTLE -> Component.literal("Battle");
            case MISC -> Component.literal("Misc");
        };
    }
}
