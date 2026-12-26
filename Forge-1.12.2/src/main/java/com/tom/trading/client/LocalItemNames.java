package com.tom.trading.client;

import com.tom.trading.BuildInfo;
import com.tom.trading.directory.ItemFilter;
import com.tom.trading.directory.OfferPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import java.util.Iterator;

/** Reads every item name once per language, a few milliseconds per tick, so large modpacks do not freeze. */
@SideOnly(Side.CLIENT)
final class LocalItemNames {
    private static LocalItemNames current;
    private final String language;
    private final Iterator<Item> remaining = Item.REGISTRY.iterator();
    private final ItemNameIndex index = new ItemNameIndex();
    private String lastSearch;
    private ItemNameIndex.Result lastResult;

    private LocalItemNames(String language) { this.language = language; }
    static LocalItemNames get() {
        String language = Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode();
        if (current == null || !current.language.equals(language)) current = new LocalItemNames(language);
        return current;
    }
    void advance(long budgetNanos) {
        long start = System.nanoTime();
        while (remaining.hasNext() && System.nanoTime() - start < budgetNanos) {
            Item item = remaining.next();
            try { add(item); }
            catch (RuntimeException | LinkageError broken) {
                // One faulty mod item must not disable searching for all the others.
                LogManager.getLogger(BuildInfo.MOD_ID).debug("Item name is not searchable: {}", item.getRegistryName(), broken);
            }
        }
    }
    private void add(Item item) {
        if (item.getRegistryName() == null || item.getRegistryName().toString().length() > OfferPreview.MAX_ITEM_ID) return;
        NonNullList<ItemStack> variants = NonNullList.create();
        item.getSubItems(CreativeTabs.SEARCH, variants);
        if (variants.isEmpty()) variants.add(new ItemStack(item));
        for (ItemStack stack : variants) {
            if (stack.isEmpty() || stack.getItem() != item || stack.getMetadata() < 0 || stack.getMetadata() >= ItemFilter.ANY_METADATA) continue;
            index.add(item.getRegistryName().toString(), identity(stack), plainName(stack), stack.hasTagCompound());
        }
    }
    /** Null while names are still being read. */
    ItemNameIndex.Result find(String search) {
        if (remaining.hasNext()) return null;
        if (!search.equals(lastSearch)) { lastResult = index.find(search); lastSearch = search; }
        return lastResult;
    }
    static String plainName(ItemStack stack) {
        String name = TextFormatting.getTextWithoutFormattingCodes(stack.getDisplayName());
        return name == null ? "" : name;
    }
    /** Metadata of tools and armor is wear, so a used sword still matches a new one. */
    static int identity(ItemStack stack) {
        return stack.getHasSubtypes() ? stack.getMetadata() : ItemFilter.ANY_METADATA;
    }
    static ItemFilter filterFor(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem().getRegistryName() == null) return ItemFilter.NONE;
        String id = stack.getItem().getRegistryName().toString();
        int metadata = identity(stack);
        return id.length() > OfferPreview.MAX_ITEM_ID || metadata < 0 ? ItemFilter.NONE : ItemFilter.of(id, metadata);
    }
}
