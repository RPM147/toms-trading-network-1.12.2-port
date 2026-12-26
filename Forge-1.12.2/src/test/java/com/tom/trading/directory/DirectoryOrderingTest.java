package com.tom.trading.directory;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.Assert.*;

public class DirectoryOrderingTest {
    private static final long NOW = 10_000_000_000L;
    private final UUID player = UUID.randomUUID();
    private final MachineDirectoryData data = MachineDirectoryData.create();

    private MachineDirectoryEntry add(int dimension, int x, UUID owner, String ownerName, String name) {
        MachineDirectoryEntry entry = new MachineDirectoryEntry(new MachineAddress(dimension, x, 64, 0), UUID.randomUUID(), owner,
                ownerName, name, MachineDirectoryEntry.Evidence.OBSERVED);
        data.observe(entry); return entry;
    }
    private static OfferPreview.Item item(String id, String name) { return new OfferPreview.Item(id, 0, 1, name, "", false, false); }
    private DirectoryQuery query(MachineDirectoryData data, int page, String search, DirectoryTab tab, DirectorySort sort, SearchScope scope, int x) {
        return new DirectoryQuery(UUID.randomUUID(), 1, 0, page, data.getWorldId(), data.getRevision(), search, tab, null, false,
                sort, scope, sort == DirectorySort.NEAREST ? new MachineAddress(0, x, 64, 0) : null);
    }
    private DirectoryPage run(MachineDirectoryData data, DirectoryQuery query, Set<UUID> favorites) {
        List<DirectoryPage> answers = new ArrayList<>();
        data.pager().submit(player, query, favorites, NOW, () -> true, answers::add);
        for (int i = 0; i < 100 && answers.isEmpty(); i++) assertTrue(data.pager().tick(NOW, d -> true) <= DirectoryPager.RECORDS_PER_TICK);
        assertEquals(1, answers.size()); assertEquals(DirectoryPage.Result.OK, answers.get(0).result); return answers.get(0);
    }
    private DirectoryPage run(int page, String search, DirectoryTab tab, DirectorySort sort, SearchScope scope, int x) {
        return run(data, query(data, page, search, tab, sort, scope, x), Collections.emptySet());
    }
    private static List<String> names(DirectoryPage page) { return page.rows.stream().map(r -> r.entry.name).collect(Collectors.toList()); }
    private static List<Integer> xs(DirectoryPage page) { return page.rows.stream().map(r -> r.entry.address.x).collect(Collectors.toList()); }

    @Test public void namesAndOwnersSortWithoutCaseOrTurkishMarksAndUnlabelledMachinesComeLast() {
        add(0, 1, UUID.randomUUID(), "veli", ""); add(0, 2, UUID.randomUUID(), "Ali", "zeytin");
        add(0, 3, UUID.randomUUID(), "", "Çilek"); add(0, 4, UUID.randomUUID(), "ali", "Cam"); add(0, 5, UUID.randomUUID(), "Veli", "Demir");
        assertEquals(Arrays.asList("Cam", "Çilek", "Demir", "zeytin", ""), names(run(0, "", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0)));
        assertEquals(Arrays.asList("Cam", "zeytin", "Demir", "", "Çilek"), names(run(0, "", DirectoryTab.ALL, DirectorySort.OWNER, SearchScope.ANY, 0)));
    }
    @Test public void renamingRemovingAndReloadingKeepEveryOrderConsistent() {
        MachineDirectoryEntry first = add(0, 1, player, "Me", "Alpha"); add(0, 2, player, "Me", "Beta"); add(0, 3, player, "Me", "Gamma");
        UUID buyer = UUID.randomUUID();
        data.observe(new MachineDirectoryEntry(first.address, first.machineId, buyer, "Zed", "Omega", MachineDirectoryEntry.Evidence.OBSERVED));
        data.removeVerified(new MachineAddress(0, 2, 64, 0));
        MachineDirectoryData restored = new MachineDirectoryData(MachineDirectoryData.DATA_NAME);
        restored.readFromNBT(data.writeToNBT(new NBTTagCompound()));
        for (MachineDirectoryData each : Arrays.asList(data, restored)) {
            for (DirectorySort sort : DirectorySort.values())
                assertEquals(2, run(each, query(each, 0, "", DirectoryTab.ALL, sort, SearchScope.ANY, 0), Collections.emptySet()).rows.size());
            assertEquals(Arrays.asList("Gamma", "Omega"), names(run(each, query(each, 0, "", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0), Collections.emptySet())));
            // The former owner no longer lists the machine as their own.
            DirectoryPage mine = run(each, query(each, 0, "", DirectoryTab.MINE, DirectorySort.NAME, SearchScope.ANY, 0), Collections.emptySet());
            assertEquals(Collections.singletonList("Gamma"), names(mine)); assertEquals(Arrays.asList(2, 0, 0, 1), mine.tabTotals);
        }
    }
    @Test public void nearestPagesFollowDistanceThenOtherDimensionsWithoutGapsOrRepeats() {
        for (int x = 0; x < 120; x++) add(0, x * 10, UUID.randomUUID(), "Owner", "Shop");
        add(-1, 500, UUID.randomUUID(), "Owner", "Shop"); add(7, 500, UUID.randomUUID(), "Owner", "Shop");
        List<MachineAddress> seen = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            DirectoryPage result = run(page, page == 1 ? "shop" : "", DirectoryTab.ALL, DirectorySort.NEAREST, SearchScope.ANY, 501);
            assertEquals(122, result.total); assertEquals(3, result.pageCount());
            for (DirectoryPage.Row row : result.rows) seen.add(row.entry.address);
        }
        assertEquals(122, new HashSet<>(seen).size());
        assertEquals(Arrays.asList(500, 510, 490, 520, 480), seen.stream().limit(5).map(a -> a.x).collect(Collectors.toList()));
        for (int i = 1; i < 120; i++) assertTrue(Math.abs(seen.get(i - 1).x - 501) <= Math.abs(seen.get(i).x - 501));
        assertEquals(-1, seen.get(120).dimension); assertEquals(7, seen.get(121).dimension);
    }
    @Test public void nearestOrdersOfDifferentPlayersAreNeverServedFromTheSharedSearchCache() {
        for (int x = 0; x < 5; x++) add(0, x, UUID.randomUUID(), "Owner", "Shop " + x);
        assertEquals(Arrays.asList(0, 1, 2, 3, 4), xs(run(0, "shop", DirectoryTab.ALL, DirectorySort.NEAREST, SearchScope.ANY, 0)));
        assertEquals(Arrays.asList(4, 3, 2, 1, 0), xs(run(0, "shop", DirectoryTab.ALL, DirectorySort.NEAREST, SearchScope.ANY, 4)));
        assertEquals(Arrays.asList(0, 1, 2, 3, 4), xs(run(0, "shop", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0)));
    }
    @Test public void scopeSeparatesSellersFromBuyersAndCachedResultsDoNotMixScopesOrOrders() {
        OfferPreview sells = new OfferPreview(Collections.singletonList(item("coins:copper", "Copper Coin")), Collections.singletonList(item("minecraft:iron_ingot", "Demir Külçe")));
        OfferPreview buys = new OfferPreview(Collections.singletonList(item("minecraft:iron_ingot", "Demir Külçe")), Collections.singletonList(item("minecraft:diamond", "Elmas")));
        data.observe(new MachineDirectoryEntry(new MachineAddress(0, 1, 64, 0), UUID.randomUUID(), null, "Zed", "Alpha", MachineDirectoryEntry.Evidence.OBSERVED, sells));
        data.observe(new MachineDirectoryEntry(new MachineAddress(0, 2, 64, 0), UUID.randomUUID(), null, "Ali", "Beta", MachineDirectoryEntry.Evidence.OBSERVED, buys));
        add(0, 3, UUID.randomUUID(), "Demir", "Named only");
        for (int repeat = 0; repeat < 2; repeat++) { // The second round is answered by the search cache.
            assertEquals(Arrays.asList(1, 2, 3), xs(run(0, "DEMİR", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0)));
            assertEquals(Arrays.asList(2, 3, 1), xs(run(0, "demir", DirectoryTab.ALL, DirectorySort.OWNER, SearchScope.ANY, 0)));
            assertEquals(Collections.singletonList(1), xs(run(0, "demir", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.SOLD, 0)));
            assertEquals(Collections.singletonList(2), xs(run(0, "demir", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.PAID, 0)));
        }
        assertEquals(3, run(0, "", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.SOLD, 0).total);
    }
    @Test public void ownMachinesUseTheAuthenticatedPlayerAndScanOnlyTheirRecords() {
        for (int x = 0; x < 5000; x++) add(0, x, x % 1000 == 0 ? player : UUID.randomUUID(), "Same name", "Shop");
        List<DirectoryPage> answers = new ArrayList<>();
        data.pager().submit(player, query(data, 0, "", DirectoryTab.MINE, DirectorySort.NEAREST, SearchScope.ANY, 3000), NOW, () -> true, answers::add);
        assertEquals(5, data.pager().tick(NOW, d -> true));
        assertEquals(Arrays.asList(3000, 2000, 4000, 1000, 0), xs(answers.get(0)));
        answers.clear();
        data.pager().submit(UUID.randomUUID(), query(data, 0, "", DirectoryTab.MINE, DirectorySort.NAME, SearchScope.ANY, 0), NOW, () -> true, answers::add);
        data.pager().tick(NOW, d -> true);
        assertEquals(0, answers.get(0).total); assertEquals(Arrays.asList(5000, 0, 0, 0), answers.get(0).tabTotals);
    }
    @Test public void moreOwnMachinesThanOneTickStillFilterAndPageCorrectly() {
        for (int x = 0; x < 4200; x++) add(0, x, player, "Me", "Shop");
        add(0, 5000, UUID.randomUUID(), "Other", "Shop");
        DirectoryPage last = run(83, "", DirectoryTab.MINE, DirectorySort.NAME, SearchScope.ANY, 0);
        assertEquals(4200, last.total); assertEquals(4199, last.rows.get(49).entry.address.x);
        assertEquals(4199, run(83, "", DirectoryTab.MINE, DirectorySort.NEAREST, SearchScope.ANY, 0).rows.get(49).entry.address.x);
    }
    @Test public void tabTotalsIgnoreTheSearchAndMatchWhatEachTabLists() {
        MachineDirectoryEntry mine = add(0, 1, player, "Me", "Iron"), other = add(0, 2, UUID.randomUUID(), "Other", "Gold");
        data.addSpecial(other.address, other.machineId);
        Set<UUID> favorites = new HashSet<>(Arrays.asList(mine.machineId, other.machineId, UUID.randomUUID()));
        DirectoryPage page = run(data, query(data, 0, "iron", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0), favorites);
        assertEquals(1, page.total); assertEquals(Arrays.asList(2, 1, 2, 1), page.tabTotals);
        for (DirectoryTab tab : DirectoryTab.values())
            assertEquals((int) page.tabTotals.get(tab.ordinal()),
                    run(data, query(data, 0, "", tab, DirectorySort.OWNER, SearchScope.ANY, 0), favorites).total);
    }
    @Test public void itemsNamedInThePlayersLanguageAddToTextMatchesAndAloneSelectExactly() {
        OfferPreview sells = new OfferPreview(Collections.singletonList(item("minecraft:gold_nugget", "Gold Nugget")), Collections.singletonList(item("minecraft:iron_ingot", "Iron Ingot")));
        OfferPreview buys = new OfferPreview(Collections.singletonList(new OfferPreview.Item("other:ingot", 3, 1, "Ingot", "ingotIron", false, false)), Collections.singletonList(item("minecraft:diamond", "Diamond")));
        data.observe(new MachineDirectoryEntry(new MachineAddress(0, 1, 64, 0), UUID.randomUUID(), null, "Zed", "Alpha", MachineDirectoryEntry.Evidence.OBSERVED, sells));
        data.observe(new MachineDirectoryEntry(new MachineAddress(0, 2, 64, 0), UUID.randomUUID(), null, "Ali", "Beta", MachineDirectoryEntry.Evidence.OBSERVED, buys));
        add(0, 3, UUID.randomUUID(), "Ali", "Demirci"); add(0, 4, UUID.randomUUID(), "Ali", "Fırın");
        ItemFilter iron = ItemFilter.of("minecraft:iron_ingot", 0).withGroups(Collections.singleton("ingotIron"));
        for (int repeat = 0; repeat < 2; repeat++) { // Cached results must not mix plain text, text with items, and items alone.
            assertEquals(Collections.singletonList(3), xs(run(0, "demir", DirectoryTab.ALL, DirectorySort.NAME, SearchScope.ANY, 0)));
            assertEquals(Arrays.asList(1, 2, 3), xs(withItems("demir", SearchScope.ANY, iron)));
            assertEquals(Arrays.asList(1, 2), xs(withItems("", SearchScope.ANY, iron)));
            assertEquals(Collections.singletonList(1), xs(withItems("", SearchScope.SOLD, iron)));
            assertEquals(Collections.singletonList(2), xs(withItems("", SearchScope.PAID, iron)));
            assertEquals(Collections.singletonList(1), xs(withItems("", SearchScope.ANY, ItemFilter.of("minecraft:iron_ingot", 0))));
            assertEquals(0, withItems("", SearchScope.ANY, ItemFilter.of("minecraft:iron_ingot", 5)).total);
        }
        assertEquals(Arrays.asList(4, 0, 0, 0), withItems("", SearchScope.SOLD, iron).tabTotals);
    }
    private DirectoryPage withItems(String search, SearchScope scope, ItemFilter items) {
        return run(data, query(data, 0, search, DirectoryTab.ALL, DirectorySort.NAME, scope, 0).withItems(items), Collections.emptySet());
    }
}
