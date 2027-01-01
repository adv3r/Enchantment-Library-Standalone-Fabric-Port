package dev.sotnah.enchantmentlibrary.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import dev.sotnah.enchantmentlibrary.Config;
import dev.sotnah.enchantmentlibrary.block.EnchLibraryBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Tags cannot follow the config, so the pickaxe level is checked here. */
@Mixin(ItemStack.class)
public class ItemStackMixin {
    @ModifyReturnValue(method = "isCorrectToolForDrops", at = @At("RETURN"))
    private boolean enchantmentlibrary$requiredPickaxe(boolean original, BlockState state) {
        if (original && state.getBlock() instanceof EnchLibraryBlock library) {
            return Config.getTierLimits(library.getTier()).requiredPickaxe().allows((ItemStack) (Object) this);
        }
        return original;
    }
}
