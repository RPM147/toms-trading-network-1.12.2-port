package com.tom.trading.client;

import com.tom.trading.directory.DirectoryText;
import com.tom.trading.directory.ItemFilter;
import java.util.*;

/** Pure lookup from item names in the player's language to item identities. */
public final class ItemNameIndex {
    private static final class Entry {
        final String itemId, name;
        final int metadata;
        /** The name came from a stack with custom data, so it may not describe every item with this identity. */
        final boolean custom;
        boolean ambiguous;
        Entry(String itemId, int metadata, String name, boolean custom) {
            this.itemId = itemId; this.metadata = metadata; this.name = name; this.custom = custom;
        }
    }
    public static final class Result {
        public final ItemFilter items;
        /** More items matched than one request may carry. */
        public final boolean truncated;
        private Result(ItemFilter items, boolean truncated) { this.items = items; this.truncated = truncated; }
    }
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public int size() { return entries.size(); }
    public void add(String itemId, int metadata, String displayName, boolean custom) {
        String name = DirectoryText.fold(displayName), key = itemId + '@' + metadata;
        if (name.isEmpty()) return;
        Entry known = entries.get(key);
        if (known == null || (known.custom && !custom)) entries.put(key, new Entry(itemId, metadata, name, custom));
        // Potions share one identity but not one name. Matching any of those names would list the wrong ones.
        else if (known.custom && !known.name.equals(name)) known.ambiguous = true;
    }
    /** Names that start with the search come first, so a truncated result keeps the likelier items. */
    public Result find(String search) {
        String wanted = DirectoryText.fold(search);
        ItemFilter.Builder items = new ItemFilter.Builder();
        boolean complete = true;
        if (!wanted.isEmpty()) for (int pass = 0; pass < 2 && complete; pass++) for (Entry entry : entries.values()) {
            if (entry.ambiguous || !entry.name.contains(wanted) || entry.name.startsWith(wanted) != (pass == 0)) continue;
            // The server already searches registry names, which are the same everywhere.
            if (entry.itemId.contains(wanted) || entry.itemId.replace('_', ' ').contains(wanted)) continue;
            if (!items.add(entry.itemId, entry.metadata)) { complete = false; break; }
        }
        return new Result(items.build(), !complete);
    }
}
