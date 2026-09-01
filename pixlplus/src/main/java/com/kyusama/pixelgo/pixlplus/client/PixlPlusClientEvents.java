package com.kyusama.pixelgo.pixlplus.client;

import com.kyusama.pixelgo.Backpack;
import com.kyusama.pixelgo.pixlplus.PixlPlusMenus;
import com.kyusama.pixelgo.pixlplus.network.PixlPlusNetwork.OpenBagPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Backpack.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PixlPlusClientEvents {
    private PixlPlusClientEvents() {
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PixlPlusMenus.BAG.get(), PixlPlusScreen::new);
    }

    @EventBusSubscriber(modid = Backpack.MODID, value = Dist.CLIENT)
    public static final class GameBusEvents {
        private GameBusEvents() {
        }

        @SubscribeEvent
        public static void onKeyInput(InputEvent.Key event) {
            if (Minecraft.getInstance().screen == null
                    && event.getAction() == GLFW.GLFW_PRESS
                    && event.getKey() == GLFW.GLFW_KEY_E
                    && (event.getModifiers() & GLFW.GLFW_MOD_SHIFT) != 0) {
                PacketDistributor.sendToServer(new OpenBagPayload());
            }
        }
    }
}
