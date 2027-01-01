package dev.sotnah.enchantmentlibrary;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/** Weakest pickaxe that makes a library drop instead of being destroyed. */
public enum RequiredPickaxe {
    WOOD, STONE, IRON, DIAMOND, NETHERITE;

    /**
     * Compares against vanilla blocks of the same mining level, so modded pickaxes
     * work without being listed anywhere.
     */
    public boolean allows(ItemStack pickaxe) {
        Block reference = switch (this) {
            case WOOD -> null;
            case STONE -> Blocks.IRON_BLOCK;
            case IRON -> Blocks.DIAMOND_BLOCK;
            case DIAMOND, NETHERITE -> Blocks.OBSIDIAN;
        };
        if (reference != null && !pickaxe.isCorrectToolForDrops(reference.defaultBlockState())) {
            return false;
        }
        return this != NETHERITE || !isDiamondLevel(pickaxe);
    }

    // No vanilla block needs netherite, so diamond tools are told apart by their own rule
    private static boolean isDiamondLevel(ItemStack pickaxe) {
        @Nullable Tool tool = pickaxe.get(DataComponents.TOOL);
        return tool != null && tool.rules().stream().anyMatch(rule -> !rule.correctForDrops().orElse(true)
                && rule.blocks().unwrapKey().filter(BlockTags.INCORRECT_FOR_DIAMOND_TOOL::equals).isPresent());
    }
}
