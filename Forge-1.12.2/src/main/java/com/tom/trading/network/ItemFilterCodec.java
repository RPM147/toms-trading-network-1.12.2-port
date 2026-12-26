package com.tom.trading.network;

import com.tom.trading.directory.ItemFilter;
import net.minecraft.item.Item;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;

/** Uses the numeric IDs Forge synchronizes at login, like every ItemStack packet. They are never saved. */
final class ItemFilterCodec {
    /** Count, then at most eight bytes per item even with extended ID mods. */
    static final int MAX_BYTES = 5 + ItemFilter.MAX_ITEMS * 8;
    private ItemFilterCodec() {}
    static void write(PacketBuffer b, ItemFilter filter) {
        b.writeVarInt(filter.size());
        filter.forEach((id, metadata) -> {
            Item item = Item.REGISTRY.getObject(new ResourceLocation(id));
            if (item == null) throw new IllegalArgumentException("Unregistered filter item: " + id);
            b.writeVarInt(Item.getIdFromItem(item)); b.writeVarInt(metadata);
        });
    }
    static ItemFilter read(PacketBuffer b) {
        int count = b.readVarInt();
        if (count < 0 || count > ItemFilter.MAX_ITEMS) throw new IllegalArgumentException("Invalid filter size");
        ItemFilter.Builder builder = new ItemFilter.Builder();
        for (int i = 0; i < count; i++) {
            Item item = Item.getItemById(b.readVarInt());
            int metadata = b.readVarInt();
            if (item == null || item.getRegistryName() == null) throw new IllegalArgumentException("Unknown filter item");
            builder.add(item.getRegistryName().toString(), metadata);
        }
        return builder.build();
    }
}
