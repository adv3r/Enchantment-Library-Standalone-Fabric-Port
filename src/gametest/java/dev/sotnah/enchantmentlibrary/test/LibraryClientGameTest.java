package dev.sotnah.enchantmentlibrary.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.ModRegistry;
import dev.sotnah.enchantmentlibrary.PlayerXpHelper;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlockEntity;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryMenu;
import dev.sotnah.enchantmentlibrary.client.EnchLibraryScreen;
import dev.sotnah.enchantmentlibrary.network.ConfigSyncPayload;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/** Drives the real GUI with the mouse and keyboard and takes screenshots. */
public class LibraryClientGameTest implements FabricClientGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("enchantmentlibrary-gametest");

    // Centre of the first list row and of the two buttons, relative to the GUI corner
    private static final int ROW_X = 70, ROW_Y = 40, BUTTON_X = 149, RETURN_Y = 122, DISENCHANT_Y = 20;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            testGui(context, world.getServer());
        }
        if (eulaAccepted()) {
            // Not the default port, so a server already running on this machine is no obstacle
            Properties properties = new Properties();
            properties.setProperty("server-port", "25598");
            try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
                try (TestServerConnection connection = server.connect()) {
                    connection.getClientLevel().waitForChunksDownload();
                    testConfigSync(context, server);
                }
                context.waitFor(client -> !hasRemoteValues() && Config.baseXpMultiplier() == 40);
            }
        } else {
            LOGGER.warn("SKIPPED dedicated server test: eula.txt is not accepted in the run directory");
        }
    }

    private static void testGui(ClientGameTestContext context, TestServerContext server) {
        BlockPos pos = server.computeOnServer(s -> {
            ServerPlayer player = player(s);
            BlockPos p = player.blockPosition().relative(player.getDirection(), 3);
            var blocks = new net.minecraft.world.level.block.Block[] { ModRegistry.LIBRARY_TIER1,
                    ModRegistry.LIBRARY_TIER2, ModRegistry.LIBRARY_TIER3 };
            for (int i = 0; i < 3; i++)
                s.overworld().setBlockAndUpdate(p.relative(player.getDirection().getClockWise(), i - 1),
                        blocks[i].defaultBlockState());
            player.getInventory().setItem(0, new ItemStack(ModRegistry.ITEM_TIER1));
            player.getInventory().setItem(1, new ItemStack(ModRegistry.ITEM_TIER2));
            player.getInventory().setItem(2, new ItemStack(ModRegistry.ITEM_TIER3));
            EnchLibraryBlockEntity be = (EnchLibraryBlockEntity) s.overworld().getBlockEntity(p);
            be.depositBook(enchanted(s, Items.ENCHANTED_BOOK, Enchantments.AQUA_AFFINITY, 1));
            for (var key : java.util.List.of(Enchantments.SHARPNESS, Enchantments.UNBREAKING, Enchantments.MENDING,
                    Enchantments.EFFICIENCY, Enchantments.PROTECTION, Enchantments.VANISHING_CURSE))
                for (int i = 0; i < 20; i++)
                    be.depositBook(enchanted(s, Items.ENCHANTED_BOOK, key, 5));
            player.setGameMode(GameType.SURVIVAL);
            player.giveExperiencePoints(1000);
            return p;
        });
        context.waitTicks(20);
        context.takeScreenshot("blocks");

        server.runOnServer(s -> {
            ServerPlayer player = player(s);
            player.openMenu(s.overworld().getBlockState(pos).getMenuProvider(s.overworld(), pos));
        });
        context.waitForScreen(EnchLibraryScreen.class);
        point(context, 2, -20);
        context.waitTicks(5);
        context.takeScreenshot("gui-list");

        // First row is Aqua Affinity I: one click takes it and costs 40 XP
        point(context, ROW_X, ROW_Y);
        context.waitTicks(3);
        context.takeScreenshot("gui-tooltip");
        context.getInput().pressMouse(0);
        context.waitFor(client -> outputLevel(client, Enchantments.AQUA_AFFINITY) == 1);
        context.waitFor(client -> Math.abs(PlayerXpHelper.getPlayerTotalXp(client.player) - 960) <= 1);
        context.waitTicks(3);
        context.takeScreenshot("gui-extracted");

        // Ctrl-click refunds it
        context.getInput().holdControl();
        context.getInput().pressMouse(0);
        context.getInput().releaseControl();
        context.waitFor(client -> menu(client).getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem().isEmpty());

        // Scrolling moves Aqua Affinity out of the first row; Shift takes the maximum affordable level
        context.getInput().scroll(-1);
        context.getInput().scroll(-1);
        context.waitTicks(3);
        context.takeScreenshot("gui-scrolled");
        context.getInput().holdShift();
        context.waitTicks(2);
        context.takeScreenshot("gui-shift-tooltip");
        context.getInput().pressMouse(0);
        context.getInput().releaseShift();
        context.waitFor(client -> !menu(client).getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem().isEmpty()
                && outputLevel(client, Enchantments.AQUA_AFFINITY) == 0);

        // Return button puts the book back
        point(context, BUTTON_X, RETURN_Y);
        context.waitTicks(2);
        context.takeScreenshot("gui-return");
        context.getInput().pressMouse(0);
        context.waitFor(client -> menu(client).getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem().isEmpty());

        // Disenchant button consumes the filter item
        server.runOnServer(s -> ((EnchLibraryMenu) player(s).containerMenu).getSlot(EnchLibraryMenu.FILTER_SLOT)
                .set(enchanted(s, Items.DIAMOND_SWORD, Enchantments.LOOTING, 3)));
        context.waitFor(client -> !menu(client).getSlot(EnchLibraryMenu.FILTER_SLOT).getItem().isEmpty());
        point(context, BUTTON_X, DISENCHANT_Y);
        context.waitTicks(3);
        context.takeScreenshot("gui-item-filter");
        context.getInput().pressMouse(0);
        context.waitFor(client -> menu(client).getTile().getPoints()
                .getLong(ench(client.level.registryAccess(), Enchantments.LOOTING)) == 4L);

        // Typing filters by name, including the inventory key, without closing the screen
        point(context, 60, 20);
        context.getInput().pressMouse(0);
        context.getInput().pressKey(options -> options.keyInventory);
        context.getInput().typeChars("eff");
        context.waitTicks(3);
        context.takeScreenshot("gui-name-filter");
        context.waitForScreen(EnchLibraryScreen.class);
        context.setScreen(() -> null);
    }

    private static void testConfigSync(ClientGameTestContext context, TestServerContext server) {
        // Sent by the mod itself on join, before this test sends anything
        context.waitFor(client -> hasRemoteValues());
        server.runOnServer(s -> {
            Config.Values v = Config.getLocalValues();
            ServerPlayNetworking.send(player(s), new ConfigSyncPayload(
                    new Config.Values(v.tier1(), v.tier2(), v.tier3(), v.blacklist(), 77, true, true, v.levelUnlock())));
        });
        context.waitFor(client -> Config.baseXpMultiplier() == 77);
    }

    // Client and test server share one JVM, so equal values alone would prove nothing
    private static boolean hasRemoteValues() {
        try {
            var field = Config.class.getDeclaredField("remoteValues");
            field.setAccessible(true);
            return field.get(null) != null;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean eulaAccepted() {
        try {
            Path eula = Path.of("eula.txt");
            return Files.exists(eula) && Files.readString(eula).contains("eula=true");
        } catch (IOException e) {
            return false;
        }
    }

    private static void point(ClientGameTestContext context, int guiX, int guiY) {
        double[] target = context.computeOnClient(client -> {
            var window = client.getWindow();
            double scaleX = (double) window.getScreenWidth() / window.getGuiScaledWidth();
            double scaleY = (double) window.getScreenHeight() / window.getGuiScaledHeight();
            return new double[] { ((window.getGuiScaledWidth() - 176) / 2 + guiX) * scaleX,
                    ((window.getGuiScaledHeight() - 230) / 2 + guiY) * scaleY };
        });
        context.getInput().setCursorPos(target[0], target[1]);
    }

    private static EnchLibraryMenu menu(Minecraft client) {
        return (EnchLibraryMenu) client.player.containerMenu;
    }

    private static int outputLevel(Minecraft client, ResourceKey<Enchantment> key) {
        return EnchantmentHelper
                .getEnchantmentsForCrafting(menu(client).getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem())
                .getLevel(ench(client.level.registryAccess(), key));
    }

    private static Holder<Enchantment> ench(net.minecraft.core.RegistryAccess registries, ResourceKey<Enchantment> key) {
        return registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static ItemStack enchanted(MinecraftServer server, Item item, ResourceKey<Enchantment> key, int level) {
        ItemStack stack = new ItemStack(item);
        EnchantmentHelper.updateEnchantments(stack, m -> m.set(ench(server.registryAccess(), key), level));
        return stack;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }
}
