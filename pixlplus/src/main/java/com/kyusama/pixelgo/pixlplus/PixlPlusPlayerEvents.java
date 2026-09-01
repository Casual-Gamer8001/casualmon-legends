package com.kyusama.pixelgo.pixlplus;

import com.kyusama.pixelgo.Backpack;
import com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import io.wispforest.accessories.api.AccessoriesCapability;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Backpack.MODID)
public final class PixlPlusPlayerEvents {
    private static final String STARTER_BAG_TAG = "pixlplus_starter_bag_given";
    private static final Map<UUID, ItemStack> DEATH_BAGS = new ConcurrentHashMap<>();

    private PixlPlusPlayerEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) {
            return;
        }
        if (!hasPokemon(player)) {
            return;
        }

        if (!hasBag(player)) {
            ensureBag(player);
        }
        ItemStack bag = findBag(player);
        if (!bag.isEmpty()) {
            PixlPlusBagOrganizer.depositApplicableItems(bag, player);
        }
        if (!player.getTags().contains(STARTER_BAG_TAG)) {
            giveStarterPokeballs(player, bag);
            player.addTag(STARTER_BAG_TAG);
            player.sendSystemMessage(Component.literal("Welcome to Casualmon! Your PixlPlus Bag is on your back with 5 Poké Balls inside. Press Shift+E to open it.")
                    .withStyle(ChatFormatting.AQUA));
            player.sendSystemMessage(Component.literal("Rules: be respectful, no griefing or stealing, no cheating/exploits, keep builds appropriate, and do not damage the protected spawn village.")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ItemStack bag = findBag(player);
        if (bag.isEmpty()) {
            bag = new ItemStack(Backpack.BAG.get());
        }

        PixlPlusBagOrganizer.depositApplicableItems(bag, player);
        DEATH_BAGS.put(player.getUUID(), bag.copy());
    }

    @SubscribeEvent
    public static void onPlayerDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer)) {
            return;
        }

        ServerPlayer player = (ServerPlayer) event.getEntity();
        ItemStack bag = findBag(player);
        if (!bag.isEmpty()) {
            DEATH_BAGS.put(player.getUUID(), bag.copy());
        }

        Collection<ItemEntity> drops = event.getDrops();
        drops.removeIf(drop -> {
            ItemStack dropStack = drop.getItem();
            if (dropStack.getItem() instanceof PixlPlusBagItem) {
                DEATH_BAGS.put(player.getUUID(), dropStack.copy());
                return true;
            }
            return false;
        });

        ItemStack deathBag = DEATH_BAGS.getOrDefault(player.getUUID(), bag);
        if (deathBag.isEmpty()) {
            deathBag = new ItemStack(Backpack.BAG.get());
        }

        final ItemStack cachedBag = deathBag;
        drops.removeIf(drop -> {
            ItemStack dropStack = drop.getItem();
            if (!PixlPlusBagOrganizer.isStorableInBag(dropStack)) {
                return false;
            }

            ItemStack remainder = PixlPlusBagOrganizer.stashApplicableItem(cachedBag, dropStack);
            if (remainder.getCount() == dropStack.getCount()) {
                return false;
            }

            DEATH_BAGS.put(player.getUUID(), cachedBag.copy());
            if (remainder.isEmpty()) {
                return true;
            }

            drop.setItem(remainder);
            return false;
        });

        if (!cachedBag.isEmpty()) {
            DEATH_BAGS.put(player.getUUID(), cachedBag.copy());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        ItemStack bag = DEATH_BAGS.remove(player.getUUID());
        if (bag == null || bag.isEmpty()) {
            bag = findBag(event.getOriginal());
        }
        if (!bag.isEmpty()) {
            removeBags(player);
            equipOrAddBag(player, bag.copy());
        }
    }

    private static boolean hasPokemon(ServerPlayer player) {
        PlayerPartyStorage party = StorageProxy.getPartyNow(player);
        return party != null && !party.getTeam().isEmpty();
    }

    private static void ensureBag(ServerPlayer player) {
        if (hasBag(player)) {
            return;
        }

        equipOrAddBag(player, new ItemStack(Backpack.BAG.get()));
    }

    private static void giveStarterPokeballs(ServerPlayer player, ItemStack bag) {
        Item pokeball = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("pixelmon", "poke_ball"));
        ItemStack pokeballs = new ItemStack(pokeball, 5);
        ItemStack remainder = PixlPlusBagOrganizer.stashApplicableItem(bag, pokeballs);
        if (!remainder.isEmpty()) {
            player.getInventory().add(remainder);
        }
    }

    private static void equipOrAddBag(ServerPlayer player, ItemStack bag) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability != null) {
            capability.attemptToEquipAccessory(bag);
            if (hasBag(player)) {
                return;
            }
        }
        player.getInventory().add(bag);
    }

    private static void removeBags(ServerPlayer player) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability != null) {
            SlotEntryReference equippedBag = capability.getFirstEquipped(stack -> stack.getItem() instanceof PixlPlusBagItem);
            if (equippedBag != null) {
                equippedBag.reference().setStack(ItemStack.EMPTY);
            }
        }

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).getItem() instanceof PixlPlusBagItem) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
        player.getInventory().setChanged();
    }

    private static ItemStack findBag(Player player) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability != null) {
            SlotEntryReference equippedBag = capability.getFirstEquipped(stack -> stack.getItem() instanceof PixlPlusBagItem);
            if (equippedBag != null && equippedBag.stack().getItem() instanceof PixlPlusBagItem) {
                return equippedBag.stack();
            }
        }

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof PixlPlusBagItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean hasBag(ServerPlayer player) {
        AccessoriesCapability capability = AccessoriesCapability.get(player);
        if (capability != null && capability.isEquipped(stack -> stack.getItem() instanceof PixlPlusBagItem)) {
            return true;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).getItem() instanceof PixlPlusBagItem) {
                return true;
            }
        }
        return false;
    }
}
