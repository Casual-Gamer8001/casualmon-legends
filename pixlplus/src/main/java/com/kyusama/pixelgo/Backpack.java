package com.kyusama.pixelgo;

import com.kyusama.pixelgo.sophisticated.ModIntegration;
import com.kyusama.pixelgo.pixlplus.PixlPlusBagItem;
import com.kyusama.pixelgo.pixlplus.PixlPlusMenus;
import com.kyusama.pixelgo.pixlplus.network.PixlPlusNetwork;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Backpack.MODID)
public class Backpack {
    public static final String MODID = "pixlplus";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    public static final DeferredHolder<Item, PixlPlusBagItem> BAG = ITEMS.register(
            "bag",
            PixlPlusBagItem::new);

    public Backpack(IEventBus modBus) {
        ITEMS.register(modBus);
        PixlPlusMenus.MENUS.register(modBus);
        modBus.addListener(PixlPlusNetwork::registerPayloads);
        ModIntegration.registerBackpackIntegrations();
    }
}
