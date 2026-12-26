package com.tom.trading.directory;

import java.util.*;
import java.util.function.BiConsumer;

/** Items a search accepts by identity instead of recorded text. Browse input only; it grants nothing. */
public final class ItemFilter {
    /** Metadata value for items whose metadata is wear rather than a different item. */
    public static final int ANY_METADATA = 32767;
    public static final int MAX_ITEMS = 2048;
    public static final ItemFilter NONE = new ItemFilter(Collections.emptyMap(), 0, Collections.emptySet());
    private final Map<String, Set<Integer>> items;
    private final int size;
    /** Ore Dictionary groups containing these items, resolved by the server for group payments. */
    private final Set<String> groups;

    private ItemFilter(Map<String, Set<Integer>> items, int size, Set<String> groups) {
        this.items = items; this.size = size; this.groups = groups;
    }
    public static ItemFilter of(String itemId, int metadata) {
        Builder builder = new Builder(); builder.add(itemId, metadata); return builder.build();
    }
    public ItemFilter withGroups(Set<String> groups) {
        return isEmpty() ? this : new ItemFilter(items, size, Collections.unmodifiableSet(new HashSet<>(groups)));
    }
    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }
    public void forEach(BiConsumer<String, Integer> action) {
        items.forEach((id, values) -> { for (int metadata : values) action.accept(id, metadata); });
    }
    boolean matchesAny(List<OfferPreview.Item> offer) {
        if (isEmpty()) return false;
        for (OfferPreview.Item item : offer) {
            Set<Integer> values = items.get(item.itemId);
            if ((values != null && (values.contains(ANY_METADATA) || values.contains(item.metadata)))
                    || (!item.oreName.isEmpty() && groups.contains(item.oreName))) return true;
        }
        return false;
    }
    @Override public boolean equals(Object other) {
        return other instanceof ItemFilter && items.equals(((ItemFilter) other).items) && groups.equals(((ItemFilter) other).groups);
    }
    @Override public int hashCode() { return 31 * items.hashCode() + groups.hashCode(); }

    public static final class Builder {
        private final Map<String, Set<Integer>> items = new LinkedHashMap<>();
        private int size;
        /** Returns false, without adding, once the filter is full. */
        public boolean add(String itemId, int metadata) {
            if (itemId == null || itemId.isEmpty() || itemId.length() > OfferPreview.MAX_ITEM_ID || metadata < 0 || metadata > ANY_METADATA)
                throw new IllegalArgumentException("Invalid filter item");
            Set<Integer> values = items.get(itemId);
            if (values != null && values.contains(metadata)) return true;
            if (size >= MAX_ITEMS) return false;
            if (values == null) items.put(itemId, values = new LinkedHashSet<>(2));
            values.add(metadata); size++; return true;
        }
        public ItemFilter build() { return size == 0 ? NONE : new ItemFilter(items, size, Collections.emptySet()); }
    }
}
