package com.tom.trading.directory;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ItemFilterTest {
    private static List<OfferPreview.Item> offer(String id, int metadata, String ore) {
        return Collections.singletonList(new OfferPreview.Item(id, metadata, 1, "", ore, false, false));
    }
    @Test public void exactMetadataDistinguishesVariantsAndWearDoesNot() {
        ItemFilter orangeWool = ItemFilter.of("minecraft:wool", 1), sword = ItemFilter.of("minecraft:iron_sword", ItemFilter.ANY_METADATA);
        assertTrue(orangeWool.matchesAny(offer("minecraft:wool", 1, ""))); assertFalse(orangeWool.matchesAny(offer("minecraft:wool", 2, "")));
        assertTrue(sword.matchesAny(offer("minecraft:iron_sword", 0, ""))); assertTrue(sword.matchesAny(offer("minecraft:iron_sword", 40, "")));
        assertFalse(sword.matchesAny(offer("minecraft:golden_sword", 0, ""))); assertFalse(sword.matchesAny(Collections.emptyList()));
    }
    @Test public void groupsMatchOnlyGroupPaymentsAndNeverWidenAnEmptyFilter() {
        ItemFilter ingot = ItemFilter.of("minecraft:iron_ingot", 0).withGroups(Collections.singleton("ingotIron"));
        assertTrue(ingot.matchesAny(offer("othermod:ingot", 7, "ingotIron")));
        assertFalse(ingot.matchesAny(offer("othermod:ingot", 7, ""))); assertFalse(ingot.matchesAny(offer("othermod:ingot", 7, "ingotGold")));
        assertSame(ItemFilter.NONE, ItemFilter.NONE.withGroups(Collections.singleton("ingotIron")));
    }
    @Test public void aFullFilterRefusesNewItemsButAcceptsKnownOnes() {
        ItemFilter.Builder builder = new ItemFilter.Builder();
        for (int i = 0; i < ItemFilter.MAX_ITEMS; i++) assertTrue(builder.add("test:item" + i / 4, i % 4));
        assertTrue(builder.add("test:item0", 0)); assertFalse(builder.add("test:item0", 9)); assertFalse(builder.add("test:new", 0));
        assertEquals(ItemFilter.MAX_ITEMS, builder.build().size());
    }
    @Test public void invalidItemsAreRejectedAndEqualFiltersShareACacheEntry() {
        for (Object[] bad : new Object[][]{{"", 0}, {null, 0}, {"a:b", -1}, {"a:b", 32768}, {String.join("", Collections.nCopies(OfferPreview.MAX_ITEM_ID + 1, "a")), 0}})
            try { ItemFilter.of((String) bad[0], (Integer) bad[1]); fail(Arrays.toString(bad)); } catch (IllegalArgumentException expected) { }
        ItemFilter.Builder one = new ItemFilter.Builder(), two = new ItemFilter.Builder();
        one.add("a:b", 0); one.add("a:c", 1); two.add("a:c", 1); two.add("a:b", 0);
        assertEquals(one.build(), two.build()); assertEquals(one.build().hashCode(), two.build().hashCode());
        assertNotEquals(one.build(), one.build().withGroups(Collections.singleton("x")));
    }
}
