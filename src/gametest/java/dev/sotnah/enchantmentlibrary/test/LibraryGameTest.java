package dev.sotnah.enchantmentlibrary.test;

import java.util.List;
import java.util.Set;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.ModRegistry;
import dev.sotnah.enchantmentlibrary.LevelUnlock;
import dev.sotnah.enchantmentlibrary.PlayerXpHelper;
import dev.sotnah.enchantmentlibrary.RequiredPickaxe;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlockEntity;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryMenu;
import dev.sotnah.enchantmentlibrary.component.LibraryData;
import dev.sotnah.enchantmentlibrary.network.ConfigSyncPayload;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class LibraryGameTest {
    private static final BlockPos POS = new BlockPos(2, 2, 2);

    private static Holder<Enchantment> ench(GameTestHelper h, ResourceKey<Enchantment> key) {
        return h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static ItemStack enchanted(GameTestHelper h, Item item, ResourceKey<Enchantment> key, int level) {
        ItemStack stack = new ItemStack(item);
        EnchantmentHelper.updateEnchantments(stack, m -> m.set(ench(h, key), level));
        return stack;
    }

    private static ItemStack book(GameTestHelper h, ResourceKey<Enchantment> key, int level) {
        return enchanted(h, Items.ENCHANTED_BOOK, key, level);
    }

    private static EnchLibraryBlockEntity library(GameTestHelper h, Block block) {
        h.setBlock(POS, block);
        return h.getBlockEntity(POS, EnchLibraryBlockEntity.class);
    }

    private static long points(GameTestHelper h, EnchLibraryBlockEntity be, ResourceKey<Enchantment> key) {
        return be.getPoints().getLong(ench(h, key));
    }

    private static EnchLibraryMenu menu(GameTestHelper h, Player player) {
        BlockPos pos = h.absolutePos(POS);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return new EnchLibraryMenu(1, player.getInventory(), pos);
    }

    private static int bookLevel(GameTestHelper h, EnchLibraryMenu menu, ResourceKey<Enchantment> key) {
        return EnchantmentHelper.getEnchantmentsForCrafting(menu.getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem())
                .getLevel(ench(h, key));
    }

    @GameTest
    public void depositRespectsTierLimits(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER1);
        be.depositBook(book(h, Enchantments.SHARPNESS, 5));
        h.assertValueEqual(16L, points(h, be, Enchantments.SHARPNESS), "points of one level 5 book");
        for (int i = 0; i < 12; i++)
            be.depositBook(book(h, Enchantments.SHARPNESS, 10));
        h.assertValueEqual(160L, points(h, be, Enchantments.SHARPNESS), "capped points");
        h.assertValueEqual(5, be.getMaxLevels().getInt(ench(h, Enchantments.SHARPNESS)), "capped level");
        h.succeed();
    }

    @GameTest
    public void extractAndRefundMoveXpAndPoints(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER1);
        be.depositBook(book(h, Enchantments.SHARPNESS, 5));
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        EnchLibraryMenu menu = menu(h, player);
        Identifier id = Enchantments.SHARPNESS.identifier();

        menu.handleEnchantmentSelection(id, false, false);
        h.assertTrue(menu.getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem().isEmpty(), "no XP, no book");

        PlayerXpHelper.addPlayerXp(player, 1000);
        menu.handleEnchantmentSelection(id, false, false);
        h.assertValueEqual(1, bookLevel(h, menu, Enchantments.SHARPNESS), "click extracts one level");
        h.assertTrue(Math.abs(960 - PlayerXpHelper.getPlayerTotalXp(player)) <= 1, "level 1 costs 40 XP");

        PlayerXpHelper.addPlayerXp(player, 100);
        menu.handleEnchantmentSelection(id, true, false);
        h.assertValueEqual(5, bookLevel(h, menu, Enchantments.SHARPNESS), "shift extracts the maximum");
        h.assertValueEqual(0L, points(h, be, Enchantments.SHARPNESS), "points spent");

        menu.handleEnchantmentSelection(id, false, true);
        h.assertValueEqual(4, bookLevel(h, menu, Enchantments.SHARPNESS), "ctrl refunds one level");
        menu.handleEnchantmentSelection(id, true, true);
        h.assertTrue(menu.getSlot(EnchLibraryMenu.OUTPUT_SLOT).getItem().isEmpty(), "ctrl+shift refunds everything");
        h.assertValueEqual(16L, points(h, be, Enchantments.SHARPNESS), "points returned");
        h.assertTrue(Math.abs(1100 - PlayerXpHelper.getPlayerTotalXp(player)) <= 5, "XP returned");
        h.succeed();
    }

    @GameTest
    public void pointsUnlockUpToVanillaMaximum(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER3);
        Player player = h.makeMockPlayer(GameType.CREATIVE);
        EnchLibraryMenu menu = menu(h, player);
        Identifier id = Enchantments.SHARPNESS.identifier();

        be.depositBook(book(h, Enchantments.SHARPNESS, 4));
        menu.handleEnchantmentSelection(id, true, false);
        h.assertValueEqual(4, bookLevel(h, menu, Enchantments.SHARPNESS), "8 points only buy level 4");
        menu.clickMenuButton(player, -1);

        for (int i = 0; i < 9; i++)
            be.depositBook(book(h, Enchantments.SHARPNESS, 4));
        menu.handleEnchantmentSelection(id, true, false);
        h.assertValueEqual(5, bookLevel(h, menu, Enchantments.SHARPNESS), "80 points stop at the normal maximum");
        menu.handleEnchantmentSelection(id, false, false);
        h.assertValueEqual(5, bookLevel(h, menu, Enchantments.SHARPNESS), "level 6 is locked");

        be.depositBook(book(h, Enchantments.SHARPNESS, 6));
        menu.handleEnchantmentSelection(id, true, false);
        h.assertValueEqual(6, bookLevel(h, menu, Enchantments.SHARPNESS), "a level 6 book unlocks level 6");
        h.succeed();
    }

    @GameTest
    public void buttonsAndQuickMove(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER2);
        Player player = h.makeMockPlayer(GameType.CREATIVE);
        EnchLibraryMenu menu = menu(h, player);

        player.getInventory().setItem(0, book(h, Enchantments.UNBREAKING, 3));
        menu.quickMoveStack(player, 30);
        h.assertValueEqual(4L, points(h, be, Enchantments.UNBREAKING), "shift-clicked book is stored");
        h.assertTrue(player.getInventory().getItem(0).isEmpty(), "book is consumed");

        menu.getSlot(EnchLibraryMenu.FILTER_SLOT).set(enchanted(h, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 3));
        h.assertTrue(menu.clickMenuButton(player, EnchLibraryMenu.DISENCHANT_ID), "disenchant accepted");
        h.assertValueEqual(4L, points(h, be, Enchantments.SHARPNESS), "disenchanted points");
        h.assertTrue(menu.getSlot(EnchLibraryMenu.FILTER_SLOT).getItem().isEmpty(), "item destroyed");

        menu.handleEnchantmentSelection(Enchantments.SHARPNESS.identifier(), true, false);
        h.assertValueEqual(3, bookLevel(h, menu, Enchantments.SHARPNESS), "book extracted");
        h.assertTrue(menu.clickMenuButton(player, -1), "return accepted");
        h.assertValueEqual(4L, points(h, be, Enchantments.SHARPNESS), "returned points");
        h.succeed();
    }

    @GameTest(maxTicks = 60)
    public void hopperInsertsBooksOnly(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER3);
        h.setBlock(POS.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        HopperBlockEntity hopper = h.getBlockEntity(POS.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.DIRT));
        hopper.setItem(1, book(h, Enchantments.EFFICIENCY, 4));
        h.runAfterDelay(40, () -> {
            h.assertValueEqual(8L, points(h, be, Enchantments.EFFICIENCY), "hopper points");
            h.assertTrue(hopper.getItem(1).isEmpty(), "book left the hopper");
            h.assertTrue(hopper.getItem(0).is(Items.DIRT), "other items stay");
            h.succeed();
        });
    }

    @GameTest
    public void abortedTransferChangesNothing(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER1);
        var storage = ItemStorage.SIDED.find(h.getLevel(), h.absolutePos(POS), Direction.UP);
        h.assertTrue(storage != null, "storage is registered");
        ItemVariant variant = ItemVariant.of(book(h, Enchantments.MENDING, 1));
        try (Transaction tx = Transaction.openOuter()) {
            h.assertValueEqual(1L, storage.insert(variant, 1, tx), "inserted");
        }
        h.assertTrue(be.getPoints().isEmpty() && be.getMaxLevels().isEmpty(), "rolled back");
        try (Transaction tx = Transaction.openOuter()) {
            storage.insert(variant, 1, tx);
            tx.commit();
        }
        h.assertValueEqual(1L, points(h, be, Enchantments.MENDING), "committed");
        h.succeed();
    }

    @GameTest
    public void dataSurvivesBreakingAndReload(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER3);
        be.depositBook(book(h, Enchantments.PROTECTION, 4));
        var level = h.getLevel();
        BlockPos abs = h.absolutePos(POS);

        BlockEntity reloaded = BlockEntity.loadStatic(abs, be.getBlockState(),
                be.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        h.assertValueEqual(8L, points(h, (EnchLibraryBlockEntity) reloaded, Enchantments.PROTECTION), "world save");

        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        List<ItemStack> drops = Block.getDrops(be.getBlockState(), level, abs, be, player,
                new ItemStack(Items.NETHERITE_PICKAXE));
        h.assertValueEqual(1, drops.size(), "drop count");
        LibraryData data = drops.getFirst().get(ModRegistry.LIBRARY_DATA);
        h.assertTrue(data != null && data.storedEnchantmentCount() == 1, "drop keeps data");
        ItemStack cloned = be.getBlockState().getCloneItemStack(level, abs, true);
        h.assertTrue(cloned.is(ModRegistry.ITEM_TIER3) && cloned.has(ModRegistry.LIBRARY_DATA), "pick block");

        h.setBlock(POS, Blocks.AIR);
        h.setBlock(POS.below(), Blocks.STONE);
        // placeAt uses the held item
        player.setItemInHand(InteractionHand.MAIN_HAND, drops.getFirst());
        h.placeAt(player, drops.getFirst(), POS.below(), Direction.UP);
        EnchLibraryBlockEntity placed = h.getBlockEntity(POS, EnchLibraryBlockEntity.class);
        h.assertValueEqual(8L, points(h, placed, Enchantments.PROTECTION), "placed block");
        h.succeed();
    }

    @GameTest
    public void recipesLoad(GameTestHelper h) {
        for (int tier = 1; tier <= 3; tier++) {
            var key = ResourceKey.create(Registries.RECIPE,
                    Identifier.fromNamespaceAndPath("enchantmentlibrary", "library_tier" + tier));
            h.assertTrue(h.getLevel().getServer().getRecipeManager().byKey(key).isPresent(), "recipe " + key);
        }
        h.succeed();
    }

    @GameTest
    public void tiersNeedTheRightPickaxe(GameTestHelper h) {
        checkTool(h, ModRegistry.LIBRARY_TIER1, Items.STONE_PICKAXE, Items.IRON_PICKAXE);
        checkTool(h, ModRegistry.LIBRARY_TIER2, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE);
        for (Item tooWeak : List.of(Items.WOODEN_PICKAXE, Items.GOLDEN_PICKAXE, Items.STONE_PICKAXE,
                Items.COPPER_PICKAXE, Items.IRON_PICKAXE)) {
            checkTool(h, ModRegistry.LIBRARY_TIER3, tooWeak, Items.DIAMOND_PICKAXE);
        }
        h.succeed();
    }

    private static void checkTool(GameTestHelper h, Block block, Item tooWeak, Item enough) {
        BlockState state = block.defaultBlockState();
        h.assertTrue(!new ItemStack(tooWeak).isCorrectToolForDrops(state), tooWeak + " must not mine " + block);
        h.assertTrue(new ItemStack(enough).isCorrectToolForDrops(state), enough + " must mine " + block);
    }

    @GameTest
    public void levelUnlockModes(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER2);
        be.depositBook(book(h, Enchantments.SHARPNESS, 3));
        Config.Values v = Config.getLocalValues();
        int[] expected = { 3, 5, 10 };
        try {
            for (LevelUnlock mode : LevelUnlock.values()) {
                Config.setRemoteValues(new Config.Values(v.tier1(), v.tier2(), v.tier3(), v.blacklist(),
                        v.baseXpMultiplier(), v.requireXpForExtraction(), v.enableDisenchantButton(), mode));
                h.assertValueEqual(expected[mode.ordinal()], be.getUnlockedLevel(ench(h, Enchantments.SHARPNESS)),
                        mode.name());
            }
        } finally {
            Config.setRemoteValues(null);
        }
        h.succeed();
    }

    // Single tick, so the temporary override cannot leak into other tests
    @GameTest
    public void remoteConfigOverridesAndResets(GameTestHelper h) {
        EnchLibraryBlockEntity be = library(h, ModRegistry.LIBRARY_TIER1);
        be.depositBook(book(h, Enchantments.VANISHING_CURSE, 1));
        be.depositBook(book(h, Enchantments.SHARPNESS, 5));
        Config.Values sent = new Config.Values(new Config.TierLimitsRecord(3, 10L, RequiredPickaxe.WOOD),
                new Config.TierLimitsRecord(7, 70L, RequiredPickaxe.STONE),
                new Config.TierLimitsRecord(50, 10L * (1L << 49), RequiredPickaxe.NETHERITE),
                Set.of(Enchantments.VANISHING_CURSE.identifier()), 99, false, false,
                LevelUnlock.HIGHEST_DEPOSITED);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ConfigSyncPayload.STREAM_CODEC.encode(buf, new ConfigSyncPayload(sent));
        Config.Values received = ConfigSyncPayload.STREAM_CODEC.decode(buf).values();
        h.assertValueEqual(sent, received, "payload round trip");
        h.assertValueEqual(0, buf.readableBytes(), "payload fully read");
        try {
            Config.setRemoteValues(received);
            h.assertValueEqual(99L, PlayerXpHelper.getCostRaw(1), "remote XP cost");
            h.assertTrue(!Config.requireXpForExtraction() && !Config.enableDisenchantButton(), "remote flags");
            h.assertValueEqual(0L, points(h, be, Enchantments.VANISHING_CURSE), "blacklisted data is dropped");
            h.assertValueEqual(10L, points(h, be, Enchantments.SHARPNESS), "remote point cap");
            h.assertTrue(new ItemStack(Items.WOODEN_PICKAXE).isCorrectToolForDrops(be.getBlockState()), "wood allowed");
            h.assertTrue(!new ItemStack(Items.NETHERITE_AXE).isCorrectToolForDrops(be.getBlockState()), "no axes");
            checkTool(h, ModRegistry.LIBRARY_TIER2, Items.GOLDEN_PICKAXE, Items.STONE_PICKAXE);
            checkTool(h, ModRegistry.LIBRARY_TIER3, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
            be.depositBook(book(h, Enchantments.VANISHING_CURSE, 1));
            h.assertTrue(!be.getPoints().containsKey(ench(h, Enchantments.VANISHING_CURSE)), "blacklist blocks deposit");
        } finally {
            Config.setRemoteValues(null);
        }
        h.assertValueEqual(40L, PlayerXpHelper.getCostRaw(1), "local XP cost restored");
        h.succeed();
    }
}
