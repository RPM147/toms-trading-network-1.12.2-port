package com.tom.trading.client;

import com.tom.trading.directory.ItemFilter;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ItemNameIndexTest {
    private static Set<String> found(ItemNameIndex index, String search) {
        Set<String> result = new TreeSet<>();
        index.find(search).items.forEach((id, metadata) -> result.add(id + "@" + metadata)); return result;
    }
    private static Set<String> set(String... values) { return new TreeSet<>(Arrays.asList(values)); }

    @Test public void turkishNamesMatchWithoutCaseOrMarks() {
        ItemNameIndex index = new ItemNameIndex();
        index.add("minecraft:iron_ingot", 0, "Demir Külçe", false); index.add("minecraft:diamond_sword", 32767, "Elmas Kılıç", false);
        index.add("minecraft:wool", 1, "Turuncu Yün", false); index.add("minecraft:wool", 2, "Eflatun Yün", false);
        for (String text : Arrays.asList("demir külçe", "DEMİR KÜLÇE", "demir kulce", "külç")) assertEquals(set("minecraft:iron_ingot@0"), found(index, text));
        assertEquals(set("minecraft:diamond_sword@32767"), found(index, "KILIÇ")); assertEquals(set("minecraft:diamond_sword@32767"), found(index, "kilic"));
        assertEquals(set("minecraft:wool@1"), found(index, "turuncu")); assertEquals(set("minecraft:wool@1", "minecraft:wool@2"), found(index, "yün"));
        assertEquals(set(), found(index, "altın")); assertEquals(set(), found(index, "")); assertEquals(set(), found(index, "  "));
    }
    @Test public void namesTheServerAlreadyFindsAreNotSent() {
        ItemNameIndex index = new ItemNameIndex(); index.add("minecraft:iron_ingot", 0, "Iron Ingot", false);
        assertTrue(index.find("iron ingot").items.isEmpty()); assertTrue(index.find("iron_ing").items.isEmpty());
    }
    @Test public void variantsSharingOneIdentityAreSkippedUnlessAPlainNameExists() {
        ItemNameIndex index = new ItemNameIndex();
        index.add("minecraft:potion", 32767, "Su Şişesi", true); index.add("minecraft:potion", 32767, "Hız İksiri", true);
        assertEquals(set(), found(index, "iksir")); assertEquals(set(), found(index, "şişe"));
        index.add("a:tool", 0, "Özel Kazma", true); index.add("a:tool", 0, "Kazma", false); index.add("a:tool", 0, "Başka Kazma", true);
        assertEquals(set("a:tool@0"), found(index, "kazma")); assertEquals(set(), found(index, "özel"));
        index.add("a:single", 0, "Tek Eşya", true); index.add("a:single", 0, "Tek Eşya", true);
        assertEquals(set("a:single@0"), found(index, "tek eşya"));
    }
    @Test public void aBroadSearchKeepsNamesThatStartWithTheTextAndReportsTheRest() {
        ItemNameIndex index = new ItemNameIndex();
        for (int i = 0; i < ItemFilter.MAX_ITEMS + 500; i++) index.add("a:i" + i, 0, "Mavi Taş", false);
        index.add("a:last", 0, "Taş", false);
        ItemNameIndex.Result broad = index.find("taş");
        assertTrue(broad.truncated); assertEquals(ItemFilter.MAX_ITEMS, broad.items.size()); assertTrue(found(index, "taş").contains("a:last@0"));
        assertFalse(index.find("yok").truncated);
    }
}
