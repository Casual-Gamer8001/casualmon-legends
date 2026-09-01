package com.kyusama.pixelgo.pixlplus;

import com.kyusama.pixelgo.Backpack;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PixlPlusMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Backpack.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<PixlPlusMenu>> BAG = MENUS.register(
            "bag",
            () -> IMenuTypeExtension.create(PixlPlusMenu::new));

    private PixlPlusMenus() {
    }
}
