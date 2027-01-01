package dev.sotnah.enchantmentlibrary.block;

import java.util.function.Consumer;

import dev.sotnah.enchantmentlibrary.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Item form of a library; its tooltip shows the tier and that tier's level cap. */
public class LibraryBlockItem extends BlockItem {

    private final EnchLibraryBlockEntity.Tier tier;

    public LibraryBlockItem(EnchLibraryBlock block, Properties properties) {
        super(block, properties);
        this.tier = block.getTier();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.translatable("tooltip.enchlib.tier", this.tier.ordinal() + 1)
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.enchlib.max_level", Config.getTierLimits(this.tier).maxLevel())
                .withStyle(ChatFormatting.DARK_GREEN));
    }
}
