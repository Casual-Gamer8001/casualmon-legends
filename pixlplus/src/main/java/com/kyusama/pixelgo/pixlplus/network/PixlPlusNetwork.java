package com.kyusama.pixelgo.pixlplus.network;

import com.kyusama.pixelgo.Backpack;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagItem;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagOrganizer;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagSection;
import com.kyusama.pixelgo.pixlplus.PixlPlusMenu;
import com.pixelmonmod.pixelmon.api.pokemon.LearnMoveController;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import com.pixelmonmod.pixelmon.battles.attacks.Attack;
import com.pixelmonmod.pixelmon.battles.attacks.ImmutableAttack;
import com.pixelmonmod.pixelmon.items.HeldItem;
import com.pixelmonmod.pixelmon.items.TechnicalMoveItem;
import com.pixelmonmod.pixelmon.items.medicine.MedicineItem;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

public final class PixlPlusNetwork {
    private PixlPlusNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(Backpack.MODID)
                .playToServer(UseTmFromBagPayload.TYPE, UseTmFromBagPayload.STREAM_CODEC, UseTmFromBagPayload::handle)
                .playToServer(OpenBagPayload.TYPE, OpenBagPayload.STREAM_CODEC, OpenBagPayload::handle);
    }

    private static ItemStack findBag(ServerPlayer player) {
        if (player.containerMenu instanceof PixlPlusMenu menu && menu.getBagStack().getItem() instanceof PixlPlusBagItem) {
            return menu.getBagStack();
        }
        SlotEntryReference equippedBag = AccessoriesCapability.getOptionally(player)
                .map(capability -> capability.getFirstEquipped(stack -> stack.getItem() instanceof PixlPlusBagItem))
                .orElse(null);
        if (equippedBag != null && equippedBag.stack().getItem() instanceof PixlPlusBagItem) {
            return equippedBag.stack();
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof PixlPlusBagItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static void send(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.YELLOW));
    }

    public record OpenBagPayload() implements CustomPacketPayload {
        public static final Type<OpenBagPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Backpack.MODID, "open_bag"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenBagPayload> STREAM_CODEC = StreamCodec.unit(new OpenBagPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        private static void handle(OpenBagPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) {
                    return;
                }
                ItemStack bagStack = findBag(player);
                if (bagStack.isEmpty()) {
                    player.sendSystemMessage(Component.literal("No PixlPlus bag found.").withStyle(ChatFormatting.YELLOW));
                    return;
                }
                PixlPlusBagOrganizer.organize(bagStack);
                player.openMenu(new SimpleMenuProvider(
                        (containerId, inventory, menuPlayer) -> new PixlPlusMenu(containerId, inventory, bagStack),
                        Component.translatable("item.pixlplus.bag")));
            });
        }
    }

    public record UseTmFromBagPayload(int bagSlot, int partySlot) implements CustomPacketPayload {
        public static final Type<UseTmFromBagPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(Backpack.MODID, "use_tm_from_bag"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UseTmFromBagPayload> STREAM_CODEC = StreamCodec.ofMember(
                UseTmFromBagPayload::write,
                UseTmFromBagPayload::read);

        private static UseTmFromBagPayload read(RegistryFriendlyByteBuf buffer) {
            return new UseTmFromBagPayload(buffer.readVarInt(), buffer.readVarInt());
        }

        private void write(RegistryFriendlyByteBuf buffer) {
            buffer.writeVarInt(bagSlot);
            buffer.writeVarInt(partySlot);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        private static void handle(UseTmFromBagPayload payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) {
                    return;
                }
                useTm(player, payload.bagSlot, payload.partySlot);
            });
        }

        private static void useTm(ServerPlayer player, int bagSlot, int partySlot) {
            if (bagSlot < 0 || bagSlot >= PixlPlusBagOrganizer.OLD_BAG_SLOT_COUNT || partySlot < 0 || partySlot >= 6) {
                return;
            }

            ItemStack bagStack = findBag(player);
            if (bagStack.isEmpty()) {
                send(player, "No PixlPlus bag found.");
                return;
            }

            IItemHandlerModifiable inventory = PixlPlusBagOrganizer.getInventory(bagStack);
            ItemStack itemStack = inventory.getStackInSlot(bagSlot);
            if (itemStack.isEmpty()) {
                send(player, "That bag slot is empty.");
                return;
            }

            PlayerPartyStorage party = StorageProxy.getPartyNow(player);
            Pokemon pokemon = party.get(partySlot);
            if (pokemon == null) {
                send(player, "No Pokemon in that party slot.");
                return;
            }

            if (itemStack.getItem() instanceof TechnicalMoveItem) {
                useTechnicalMove(player, inventory, itemStack, bagStack, bagSlot, party, pokemon);
                return;
            }

            if (itemStack.getItem() instanceof MedicineItem medicineItem) {
                useMedicine(player, inventory, medicineItem, bagStack, itemStack, bagSlot, party, pokemon);
                return;
            }

            if (itemStack.getItem() instanceof HeldItem) {
                useHeldItem(player, inventory, bagStack, itemStack, bagSlot, party, pokemon);
                return;
            }

            send(player, "That item cannot be used on a Pokemon from the bag yet.");
        }

        private static void useTechnicalMove(
                ServerPlayer player,
                IItemHandlerModifiable inventory,
                ItemStack tmStack,
                ItemStack bagStack,
                int bagSlot,
                PlayerPartyStorage party,
                Pokemon pokemon) {
            com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove technicalMove = TechnicalMoveItem.getMove(tmStack);
            if (technicalMove == null) {
                send(player, "That TM does not have a move assigned yet.");
                return;
            }

            ImmutableAttack immutableAttack = technicalMove.getAttack();
            if (immutableAttack == null) {
                send(player, "That TM's move could not be found.");
                return;
            }

            if (pokemon.getMoveset().hasAttack(immutableAttack)) {
                send(player, pokemon.getDisplayName().getString() + " already knows " + immutableAttack.getAttackName() + ".");
                return;
            }

            if (!pokemon.getForm().getMoves().canLearn(technicalMove)) {
                send(player, pokemon.getDisplayName().getString() + " cannot learn " + immutableAttack.getAttackName() + ".");
                return;
            }

            if (pokemon.getMoveset().size() >= 4) {
                LearnMoveController.sendLearnMove(
                        player,
                        pokemon.getUUID(),
                        immutableAttack,
                        serverPlayer -> consumeTmFromBag(bagStack, bagSlot, immutableAttack));
                send(player, "Choose a move for " + pokemon.getDisplayName().getString() + " to forget.");
                return;
            }

            pokemon.getMoveset().add(new Attack(immutableAttack));
            inventory.extractItem(bagSlot, 1, false);
            PixlPlusBagOrganizer.organize(bagStack);
            party.sendClientUpdatePacket();
            send(player, pokemon.getDisplayName().getString() + " learned " + immutableAttack.getAttackName() + "!");
        }

        private static void useMedicine(
                ServerPlayer player,
                IItemHandlerModifiable inventory,
                MedicineItem medicineItem,
                ItemStack bagStack,
                ItemStack medicineStack,
                int bagSlot,
                PlayerPartyStorage party,
                Pokemon pokemon) {
            if (!medicineItem.useMedicine(pokemon, medicineStack.getCount())) {
                send(player, "That item had no effect on " + pokemon.getDisplayName().getString() + ".");
                return;
            }

            inventory.extractItem(bagSlot, 1, false);
            PixlPlusBagOrganizer.organize(bagStack);
            party.sendClientUpdatePacket();
            send(player, "Used " + medicineStack.getHoverName().getString() + " on " + pokemon.getDisplayName().getString() + ".");
        }

        private static void useHeldItem(
                ServerPlayer player,
                IItemHandlerModifiable inventory,
                ItemStack bagStack,
                ItemStack heldStack,
                int bagSlot,
                PlayerPartyStorage party,
                Pokemon pokemon) {
            ItemStack oldHeldItem = pokemon.getHeldItem().copy();
            if (!oldHeldItem.isEmpty() && !canStoreHeldSwap(bagStack, bagSlot, oldHeldItem)) {
                send(player, "There is no room in the bag for " + pokemon.getDisplayName().getString() + "'s current held item.");
                return;
            }

            ItemStack heldItem = heldStack.copy();
            heldItem.setCount(1);
            if (!pokemon.setHeldItem(heldItem)) {
                send(player, pokemon.getDisplayName().getString() + " cannot hold that item.");
                return;
            }

            inventory.extractItem(bagSlot, 1, false);
            int oldHeldSlot = -1;
            boolean oldHeldMovedToInventory = false;
            if (!oldHeldItem.isEmpty()) {
                InsertResult result = insertIntoBag(inventory, oldHeldItem);
                if (!result.remainder().isEmpty()) {
                    player.getInventory().add(result.remainder());
                    oldHeldMovedToInventory = true;
                }
            }
            PixlPlusBagOrganizer.organize(bagStack);
            if (!oldHeldItem.isEmpty() && !oldHeldMovedToInventory) {
                oldHeldSlot = findBagSlot(inventory, oldHeldItem);
            }
            party.sendClientUpdatePacket();
            if (oldHeldItem.isEmpty()) {
                send(player, pokemon.getDisplayName().getString() + " is now holding " + heldItem.getHoverName().getString() + ".");
            } else {
                send(player, "Swapped " + pokemon.getDisplayName().getString() + "'s "
                        + oldHeldItem.getHoverName().getString()
                        + " for "
                        + heldItem.getHoverName().getString()
                        + ".");
                if (oldHeldSlot >= 0) {
                    send(player, oldHeldItem.getHoverName().getString() + " moved to " + describeBagSlot(oldHeldSlot) + ".");
                } else {
                    send(player, oldHeldItem.getHoverName().getString() + " moved to your inventory because the bag was full.");
                }
            }
        }

        private static boolean canStoreHeldSwap(ItemStack bagStack, int bagSlot, ItemStack oldHeldItem) {
            ItemStack simulatedBag = bagStack.copy();
            IItemHandlerModifiable simulatedInventory = PixlPlusBagOrganizer.getInventory(simulatedBag);
            simulatedInventory.extractItem(bagSlot, 1, false);
            return insertIntoBag(simulatedInventory, oldHeldItem.copy()).remainder().isEmpty();
        }

        private static InsertResult insertIntoBag(IItemHandlerModifiable inventory, ItemStack stack) {
            ItemStack remainder = stack;
            int insertedSlot = -1;
            PixlPlusBagSection section = PixlPlusBagOrganizer.getSection(stack);
            InsertResult sectionResult = insertIntoBagRange(
                    inventory,
                    remainder,
                    section.startSlot(),
                    Math.min(section.endSlot(), inventory.getSlots()));
            remainder = sectionResult.remainder();
            insertedSlot = sectionResult.slot();
            if (!remainder.isEmpty() && section != PixlPlusBagSection.MISC) {
                InsertResult miscResult = insertIntoBagRange(
                        inventory,
                        remainder,
                        PixlPlusBagSection.MISC.startSlot(),
                        Math.min(PixlPlusBagSection.MISC.endSlot(), inventory.getSlots()));
                remainder = miscResult.remainder();
                if (insertedSlot < 0) {
                    insertedSlot = miscResult.slot();
                }
            }
            if (!remainder.isEmpty()) {
                InsertResult fallbackResult = insertIntoBagRange(inventory, remainder, 0, inventory.getSlots());
                remainder = fallbackResult.remainder();
                if (insertedSlot < 0) {
                    insertedSlot = fallbackResult.slot();
                }
            }
            return new InsertResult(remainder, insertedSlot);
        }

        private static InsertResult insertIntoBagRange(IItemHandlerModifiable inventory, ItemStack stack, int startSlot, int endSlot) {
            ItemStack remainder = stack;
            int insertedSlot = -1;
            for (int slot = startSlot; slot < endSlot && !remainder.isEmpty(); slot++) {
                int before = remainder.getCount();
                remainder = inventory.insertItem(slot, remainder, false);
                if (insertedSlot < 0 && remainder.getCount() != before) {
                    insertedSlot = slot;
                }
            }
            return new InsertResult(remainder, insertedSlot);
        }

        private static int findBagSlot(IItemHandlerModifiable inventory, ItemStack stack) {
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                if (ItemStack.isSameItemSameComponents(inventory.getStackInSlot(slot), stack)) {
                    return slot;
                }
            }
            return -1;
        }

        private static String describeBagSlot(int slot) {
            for (PixlPlusBagSection section : PixlPlusBagSection.values()) {
                if (slot >= section.startSlot() && slot < section.endSlot()) {
                    int relativeSlot = slot - section.startSlot();
                    int page = relativeSlot / PixlPlusMenu.VISIBLE_SECTION_SLOTS + 1;
                    int visibleSlot = relativeSlot % PixlPlusMenu.VISIBLE_SECTION_SLOTS + 1;
                    return sectionLabel(section) + " page " + page + ", slot " + visibleSlot;
                }
            }
            return "bag slot " + slot;
        }

        private static String sectionLabel(PixlPlusBagSection section) {
            return switch (section) {
                case TMHM -> "TM/HM";
                case POKEBALL -> "Poke Ball";
                case HEAL -> "Heal";
                case BATTLE -> "Battle";
                case MISC -> "Misc";
            };
        }

        private record InsertResult(ItemStack remainder, int slot) {
        }

        private static boolean consumeTmFromBag(ItemStack bagStack, int bagSlot, ImmutableAttack expectedAttack) {
            if (!(bagStack.getItem() instanceof PixlPlusBagItem)) {
                return false;
            }

            IItemHandlerModifiable inventory = PixlPlusBagOrganizer.getInventory(bagStack);
            ItemStack currentStack = inventory.getStackInSlot(bagSlot);
            if (!(currentStack.getItem() instanceof TechnicalMoveItem)) {
                return false;
            }

            com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove currentMove = TechnicalMoveItem.getMove(currentStack);
            if (currentMove == null || currentMove.getAttack() == null) {
                return false;
            }

            if (!expectedAttack.getAttackName().equals(currentMove.getAttack().getAttackName())) {
                return false;
            }

            inventory.extractItem(bagSlot, 1, false);
            PixlPlusBagOrganizer.organize(bagStack);
            return true;
        }

    }
}
