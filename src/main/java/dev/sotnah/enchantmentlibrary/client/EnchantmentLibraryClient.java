package dev.sotnah.enchantmentlibrary.client;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.ModRegistry;
import dev.sotnah.enchantmentlibrary.network.ConfigSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;

public class EnchantmentLibraryClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        MenuScreens.register(ModRegistry.LIBRARY_MENU, EnchLibraryScreen::new);

        ClientPlayNetworking.registerGlobalReceiver(ConfigSyncPayload.TYPE, (payload, context) -> {
            // The integrated server shares Config with the client and is already up to date
            if (!context.client().hasSingleplayerServer()) {
                Config.setRemoteValues(payload.values());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> Config.setRemoteValues(null));
    }
}
