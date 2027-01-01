package dev.sotnah.enchantmentlibrary.block;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;

import dev.sotnah.enchantmentlibrary.ModRegistry;
import dev.sotnah.enchantmentlibrary.component.LibraryData;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;

public class EnchLibraryBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final Component NAME = Component.translatable("container.enchantmentlibrary.library");

    private final Supplier<? extends BlockEntityType<? extends EnchLibraryBlockEntity>> tileType;
    private final int maxLevel;

    public EnchLibraryBlock(ResourceKey<Block> blockKey,
            Supplier<? extends BlockEntityType<? extends EnchLibraryBlockEntity>> tileType,
            int maxLevel) {
        super(BlockBehaviour.Properties.of()
                .setId(blockKey)
                .mapColor(MapColor.COLOR_RED)
                .strength(maxLevel >= EnchLibraryBlockEntity.Tier.TIER3.defaultMaxLevel ? 5.0F
                        : (maxLevel >= EnchLibraryBlockEntity.Tier.TIER2.defaultMaxLevel ? 4.0F : 3.0F), 1200.0F)
                .requiresCorrectToolForDrops());
        this.tileType = tileType;
        this.maxLevel = maxLevel;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public static final MapCodec<EnchLibraryBlock> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder
            .mapCodec(inst -> inst.group(
                    com.mojang.serialization.Codec.INT.fieldOf("max_level").forGetter(EnchLibraryBlock::getMaxLevel))
                    .apply(inst, maxLevel -> {
                        Supplier<? extends BlockEntityType<? extends EnchLibraryBlockEntity>> tileType = () -> {
                            if (maxLevel >= EnchLibraryBlockEntity.Tier.TIER3.defaultMaxLevel)
                                return ModRegistry.BLOCK_ENTITY_TIER3;
                            if (maxLevel >= EnchLibraryBlockEntity.Tier.TIER2.defaultMaxLevel)
                                return ModRegistry.BLOCK_ENTITY_TIER2;
                            return ModRegistry.BLOCK_ENTITY_TIER1;
                        };
                        // Codec reconstruction: use a placeholder key — registry will assign the real
                        // one
                        ResourceKey<Block> placeholderKey = maxLevel >= EnchLibraryBlockEntity.Tier.TIER3.defaultMaxLevel
                                ? ModRegistry.blockKey("library_tier3")
                                : (maxLevel >= EnchLibraryBlockEntity.Tier.TIER2.defaultMaxLevel
                                        ? ModRegistry.blockKey("library_tier2")
                                        : ModRegistry.blockKey("library_tier1"));
                        return new EnchLibraryBlock(placeholderKey, tileType, maxLevel);
                    }));

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        // BlockEntityType.create() is unannotated in vanilla; requireNonNull enforces
        // contract
        BlockEntityType<? extends EnchLibraryBlockEntity> type = java.util.Objects.requireNonNull(this.tileType.get(),
                "BlockEntityType must not be null");
        BlockEntity be = type.create(pos, state);
        return java.util.Objects.requireNonNull(be, "BlockEntity must not be null");
    }

    // ── GUI ────────────────────────────────────────────────────────────────────

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide()) {
            MenuProvider provider = state.getMenuProvider(level, pos);
            if (provider != null) {
                player.openMenu(provider);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    @Nullable
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof EnchLibraryBlockEntity) {
            return new ExtendedMenuProvider<BlockPos>() {
                @Override
                public BlockPos getScreenOpeningData(ServerPlayer serverPlayer) {
                    return pos;
                }

                @Override
                public Component getDisplayName() {
                    return NAME;
                }

                @Override
                public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
                    return player.isSpectator() ? null : new EnchLibraryMenu(containerId, inv, pos);
                }
            };
        }
        return null;
    }

    // ── Data Component Persistence ─────────────────────────────────────────────

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return new ItemStack(this);
        }

        ItemStack stack = new ItemStack(this);
        saveDataToItem(stack, be);
        return stack;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable LivingEntity placer, ItemStack stack) {
        LibraryData data = stack.get(ModRegistry.LIBRARY_DATA);
        BlockEntity be = level.getBlockEntity(pos);
        if (data != null && be instanceof EnchLibraryBlockEntity lib) {
            lib.loadLibraryData(data,
                    level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT));
        }
    }

    private void saveDataToItem(ItemStack stack, @Nullable BlockEntity be) {
        if (be instanceof EnchLibraryBlockEntity lib) {
            LibraryData data = lib.toLibraryData();
            if (data.storedEnchantmentCount() > 0) {
                stack.set(java.util.Objects.requireNonNull(ModRegistry.LIBRARY_DATA), data);
            }
        }
    }

    // ── Tier ────────────────────────────────────────────────────────────────

    public EnchLibraryBlockEntity.Tier getTier() {
        if (this.maxLevel >= EnchLibraryBlockEntity.Tier.TIER3.defaultMaxLevel)
            return EnchLibraryBlockEntity.Tier.TIER3;
        if (this.maxLevel >= EnchLibraryBlockEntity.Tier.TIER2.defaultMaxLevel)
            return EnchLibraryBlockEntity.Tier.TIER2;
        return EnchLibraryBlockEntity.Tier.TIER1;
    }

    public int getMaxLevel() {
        return this.maxLevel;
    }
}
