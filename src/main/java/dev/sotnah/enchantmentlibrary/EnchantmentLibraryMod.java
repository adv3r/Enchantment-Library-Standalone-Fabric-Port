package dev.sotnah.enchantmentlibrary;

import org.jspecify.annotations.Nullable;

import dev.sotnah.enchantmentlibrary.network.ConfigSyncPayload;
import dev.sotnah.enchantmentlibrary.network.EnchSelectionPayload;
import fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry;
import fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.config.ModConfig;

public class EnchantmentLibraryMod implements ModInitializer {

    public static final String MOD_ID = "enchantmentlibrary";

    private static volatile @Nullable MinecraftServer currentServer;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModRegistry.register();

        PayloadTypeRegistry.serverboundPlay().register(EnchSelectionPayload.TYPE, EnchSelectionPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ConfigSyncPayload.TYPE, ConfigSyncPayload.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EnchSelectionPayload.TYPE, EnchSelectionPayload::handle);

        ServerLifecycleEvents.SERVER_STARTING.register(server -> currentServer = server);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> currentServer = null);
        ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> sendConfig(listener.player));

        // Listeners first: registering a common config loads it right away
        ModConfigEvents.loading(MOD_ID).register(Config::onConfigChanged);
        ModConfigEvents.reloading(MOD_ID).register(config -> {
            Config.onConfigChanged(config);
            broadcastConfig();
        });
        ConfigRegistry.INSTANCE.register(MOD_ID, ModConfig.Type.COMMON, Config.SPEC);
    }

    private static void sendConfig(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, ConfigSyncPayload.TYPE)) {
            ServerPlayNetworking.send(player, new ConfigSyncPayload(Config.getLocalValues()));
        }
    }

    // Config reloads arrive on the file watcher thread
    private static void broadcastConfig() {
        MinecraftServer server = currentServer;
        if (server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(EnchantmentLibraryMod::sendConfig));
        }
    }
}
