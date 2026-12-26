package com.tom.trading.compat.jei;

import com.tom.trading.client.GuiMachine;
import com.tom.trading.client.ItemLookupKeybind;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IGhostIngredientHandler;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Discovered by JEI only; never referenced by unconditional mod bootstrap. */
@JEIPlugin
@SideOnly(Side.CLIENT)
public final class TradingJeiPlugin implements IModPlugin {
    @Override public void register(IModRegistry registry) {
        registry.addGhostIngredientHandler(GuiMachine.class, new GhostHandler());
    }
    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        ItemLookupKeybind.setOverlay(() -> {
            Object ingredient = runtime.getRecipesGui().getIngredientUnderMouse();
            if (ingredient == null) ingredient = runtime.getIngredientListOverlay().getIngredientUnderMouse();
            if (ingredient == null) ingredient = runtime.getBookmarkOverlay().getIngredientUnderMouse();
            // JEI lists enchanted books as enchantments. Fluids and other mods' types are not items.
            if (ingredient instanceof EnchantmentData) return ItemEnchantedBook.getEnchantedItemStack((EnchantmentData) ingredient);
            return ingredient instanceof ItemStack ? (ItemStack) ingredient : ItemStack.EMPTY;
        }, () -> runtime.getIngredientListOverlay().hasKeyboardFocus());
    }

    private static final class GhostHandler implements IGhostIngredientHandler<GuiMachine> {
        @Override public <I> List<Target<I>> getTargets(GuiMachine gui, I ingredient, boolean doStart) {
            if (!(ingredient instanceof ItemStack) || !gui.canAcceptGhost((ItemStack) ingredient)) {
                return Collections.emptyList();
            }
            List<Target<I>> result = new ArrayList<>();
            for (int slot = 0; slot < 8; slot++) {
                final int targetSlot = slot;
                result.add(new Target<I>() {
                    @Override public Rectangle getArea() { return gui.ghostArea(targetSlot); }
                    @Override public void accept(I value) {
                        if (value instanceof ItemStack) gui.acceptGhost(targetSlot, (ItemStack) value);
                    }
                });
            }
            return result;
        }
        @Override public void onComplete() {}
    }
}
