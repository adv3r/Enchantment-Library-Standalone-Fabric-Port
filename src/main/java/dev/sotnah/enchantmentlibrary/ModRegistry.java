package dev.sotnah.enchantmentlibrary;

import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;

import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlock;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlockEntity;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryMenu;
import dev.sotnah.enchantmentlibrary.block.LibraryBlockItem;
import dev.sotnah.enchantmentlibrary.component.LibraryData;
import dev.sotnah.enchantmentlibrary.loot.PreserveLibraryDataCondition;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Registers everything when the class is loaded; field order is registration
 * order.
 */
public final class ModRegistry {

    // ── Data Components ────────────────────────────────────────────────────────

    public static final DataComponentType<LibraryData> LIBRARY_DATA = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, EnchantmentLibraryMod.id("library_data"),
            DataComponentType.<LibraryData>builder().persistent(LibraryData.CODEC)
                    .networkSynchronized(LibraryData.STREAM_CODEC).build());

    // ── Custom Loot Conditions ─────────────────────────────────────────────────

    public static final MapCodec<? extends LootItemCondition> PRESERVE_LIBRARY_DATA = Registry.register(
            BuiltInRegistries.LOOT_CONDITION_TYPE, EnchantmentLibraryMod.id("preserve_library_data"),
            PreserveLibraryDataCondition.CODEC);

    // ── Blocks ─────────────────────────────────────────────────────────────────

    public static final EnchLibraryBlock LIBRARY_TIER1 = block("library_tier1",
            () -> ModRegistry.BLOCK_ENTITY_TIER1, EnchLibraryBlockEntity.Tier.TIER1);
    public static final EnchLibraryBlock LIBRARY_TIER2 = block("library_tier2",
            () -> ModRegistry.BLOCK_ENTITY_TIER2, EnchLibraryBlockEntity.Tier.TIER2);
    public static final EnchLibraryBlock LIBRARY_TIER3 = block("library_tier3",
            () -> ModRegistry.BLOCK_ENTITY_TIER3, EnchLibraryBlockEntity.Tier.TIER3);

    // ── Block Entities ─────────────────────────────────────────────────────────

    public static final BlockEntityType<EnchLibraryBlockEntity.Tier1Tile> BLOCK_ENTITY_TIER1 = blockEntity(
            "library_tier1", EnchLibraryBlockEntity.Tier1Tile::new, LIBRARY_TIER1);
    public static final BlockEntityType<EnchLibraryBlockEntity.Tier2Tile> BLOCK_ENTITY_TIER2 = blockEntity(
            "library_tier2", EnchLibraryBlockEntity.Tier2Tile::new, LIBRARY_TIER2);
    public static final BlockEntityType<EnchLibraryBlockEntity.Tier3Tile> BLOCK_ENTITY_TIER3 = blockEntity(
            "library_tier3", EnchLibraryBlockEntity.Tier3Tile::new, LIBRARY_TIER3);

    // ── Items ──────────────────────────────────────────────────────────────────

    public static final BlockItem ITEM_TIER1 = blockItem("library_tier1", LIBRARY_TIER1);
    public static final BlockItem ITEM_TIER2 = blockItem("library_tier2", LIBRARY_TIER2);
    public static final BlockItem ITEM_TIER3 = blockItem("library_tier3", LIBRARY_TIER3);

    // ── Menu ───────────────────────────────────────────────────────────────────

    public static final MenuType<EnchLibraryMenu> LIBRARY_MENU = Registry.register(BuiltInRegistries.MENU,
            EnchantmentLibraryMod.id("library"),
            new ExtendedMenuType<>(EnchLibraryMenu::new, BlockPos.STREAM_CODEC));

    // ── Creative Tab ───────────────────────────────────────────────────────────

    public static final CreativeModeTab TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB,
            EnchantmentLibraryMod.id("enchantmentlibrary"), FabricCreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.enchantmentlibrary"))
                    .icon(ITEM_TIER1::getDefaultInstance)
                    .displayItems((params, output) -> {
                        output.accept(ITEM_TIER1);
                        output.accept(ITEM_TIER2);
                        output.accept(ITEM_TIER3);
                    })
                    .build());

    // ── Registration ───────────────────────────────────────────────────────────

    /** Loads this class, which registers the content above. */
    public static void register() {
        ItemStorage.SIDED.registerForBlockEntity((be, side) -> be.getItemStorage(), BLOCK_ENTITY_TIER1);
        ItemStorage.SIDED.registerForBlockEntity((be, side) -> be.getItemStorage(), BLOCK_ENTITY_TIER2);
        ItemStorage.SIDED.registerForBlockEntity((be, side) -> be.getItemStorage(), BLOCK_ENTITY_TIER3);
    }

    public static ResourceKey<Block> blockKey(String name) {
        return ResourceKey.create(Registries.BLOCK, EnchantmentLibraryMod.id(name));
    }

    private static EnchLibraryBlock block(String name,
            Supplier<BlockEntityType<? extends EnchLibraryBlockEntity>> blockEntityType,
            EnchLibraryBlockEntity.Tier tier) {
        ResourceKey<Block> key = blockKey(name);
        return Registry.register(BuiltInRegistries.BLOCK, key,
                new EnchLibraryBlock(key, blockEntityType, tier.defaultMaxLevel));
    }

    private static <T extends EnchLibraryBlockEntity> BlockEntityType<T> blockEntity(String name,
            FabricBlockEntityTypeBuilder.Factory<T> factory, Block block) {
        return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, EnchantmentLibraryMod.id(name),
                FabricBlockEntityTypeBuilder.<T>create(factory, block).build());
    }

    private static BlockItem blockItem(String name, EnchLibraryBlock block) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, EnchantmentLibraryMod.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key,
                new LibraryBlockItem(block, new Item.Properties().setId(key)));
    }

    private ModRegistry() {
    }
}
