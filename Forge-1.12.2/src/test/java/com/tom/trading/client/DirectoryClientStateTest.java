package com.tom.trading.client;

import com.tom.trading.directory.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class DirectoryClientStateTest {
    @Test public void serverTabNameSurvivesTabSwitchButNotOldRepliesOrNewScreens() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        assertEquals("", state.specialTabName());
        DirectoryPage first = response(state.poll(NOW)).withSpecialTabName("Server Shops");
        assertTrue(state.accept(first, NOW)); assertEquals("Server Shops", state.specialTabName());
        state.setTab(DirectoryTab.ECONOMY, NOW);
        assertEquals("Server Shops", state.specialTabName());
        DirectoryQuery pending = state.poll(NOW + 600_000_000L);
        assertFalse(state.accept(first.withSpecialTabName("Stale server name"), NOW));
        assertEquals("Server Shops", state.specialTabName());
        assertTrue(state.accept(response(pending).withSpecialTabName("Event Shops"), NOW));
        assertEquals("Event Shops", state.specialTabName());
        DirectoryClientState other = new DirectoryClientState(0, NOW);
        assertEquals("", other.specialTabName());
        state.close(); assertEquals("", state.specialTabName());
        assertFalse(state.accept(first, NOW)); assertEquals("", state.specialTabName());
    }

    @Test public void errorRepliesCarryTheLabelAndBlankRestoresTheTranslatedDefault() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        DirectoryQuery first = state.poll(NOW);
        assertTrue(state.accept(new DirectoryPage(first, DirectoryPage.Result.UNAVAILABLE, null, 0, 0, false,
                Collections.emptyList(), "Community Shops"), NOW));
        assertEquals("Community Shops", state.specialTabName());
        state.refresh(NOW);
        assertTrue(state.accept(response(state.poll(NOW + 600_000_000L)), NOW));
        assertEquals("", state.specialTabName());
    }

    @Test public void clientConfigDoesNotOverrideTheServerDisplayName() {
        String original = com.tom.trading.remote.RemoteSettings.specialTabName;
        try {
            com.tom.trading.remote.RemoteSettings.specialTabName = "Client Override";
            DirectoryClientState state = new DirectoryClientState(0, NOW);
            assertEquals("", state.specialTabName());
            assertTrue(state.accept(response(state.poll(NOW)).withSpecialTabName("Server Shops"), NOW));
            assertEquals("Server Shops", state.specialTabName());
            state.refresh(NOW);
            assertTrue(state.accept(response(state.poll(NOW + 600_000_000L)), NOW));
            assertEquals("", state.specialTabName());
        } finally { com.tom.trading.remote.RemoteSettings.specialTabName = original; }
    }

    @Test public void switchingTabsRejectsOldAndWrongTabResponsesAndClearsSelection() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        DirectoryQuery original = state.poll(NOW); DirectoryPage shown = response(original);
        assertTrue(state.accept(shown, NOW)); assertTrue(state.select(shown, shown.rows.get(0)));
        state.setTab(DirectoryTab.ECONOMY, NOW);
        assertNull(state.selected()); assertNull(state.page()); assertFalse(state.accept(shown, NOW));
        DirectoryQuery current = state.poll(NOW + 600_000_000L);
        assertEquals(DirectoryTab.ECONOMY, current.tab); assertEquals(0, current.page); assertNull(current.expectedWorld);
        DirectoryQuery forged = new DirectoryQuery(current.screenId, current.requestId, current.playerDimension,
                current.page, current.expectedWorld, current.expectedRevision, current.search, DirectoryTab.ALL);
        assertFalse(state.accept(response(forged), NOW)); assertTrue(state.accept(response(current), NOW));
        state.setSearch("Tax", NOW); assertEquals(DirectoryTab.ECONOMY, state.tab());
        state.close(); state.setTab(DirectoryTab.ALL, NOW); assertEquals(DirectoryTab.ECONOMY, state.tab());
    }
    private static final long NOW = 10_000_000_000L;
    private DirectoryPage response(DirectoryQuery query) {
        MachineDirectoryEntry entry = new MachineDirectoryEntry(new MachineAddress(0, 1, 64, 1), UUID.randomUUID(),
                UUID.randomUUID(), "Same name", "Shop", MachineDirectoryEntry.Evidence.OBSERVED);
        return new DirectoryPage(query, DirectoryPage.Result.OK, UUID.randomUUID(), 1, 1, false,
                Collections.singletonList(new DirectoryPage.Row(entry, DirectoryPage.State.RECORDED)));
    }
    @Test public void editingDebouncesCoalescesAndRejectsLateSearchResults() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        DirectoryQuery first = state.poll(NOW); assertNotNull(first);
        state.setSearch("iron", NOW + 100_000_000L); state.setSearch("iron shop", NOW + 200_000_000L);
        assertFalse(state.accept(response(first), NOW + 300_000_000L));
        assertNull(state.poll(NOW + 500_000_000L));
        DirectoryQuery latest = state.poll(NOW + 600_000_000L);
        assertEquals("iron shop", latest.search); assertTrue(latest.requestId > first.requestId);
        assertTrue(state.accept(response(latest), NOW + 700_000_000L));
        assertFalse(state.waiting());
    }
    @Test public void closedOrDifferentScreenCannotBeReopenedByAReply() {
        DirectoryClientState first = new DirectoryClientState(0, NOW), second = new DirectoryClientState(0, NOW);
        DirectoryPage reply = response(first.poll(NOW)); second.poll(NOW);
        assertFalse(second.accept(reply, NOW)); first.close(); assertFalse(first.accept(reply, NOW));
        assertNull(first.page()); assertNull(first.poll(NOW + 20_000_000_000L));
    }
    @Test public void selectionIsBoundToTheRenderedSnapshotNotRowNumberOrOwnerName() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        DirectoryPage original = response(state.poll(NOW)); assertTrue(state.accept(original, NOW));
        assertTrue(state.select(original, original.rows.get(0))); assertNotNull(state.selected());
        state.refresh(NOW); assertNull(state.selected());
        DirectoryPage replacement = response(state.poll(NOW + 600_000_000L)); state.accept(replacement, NOW + 600_000_000L);
        assertFalse(state.select(original, original.rows.get(0)));
        assertFalse(original.rows.get(0).sameTarget(replacement.rows.get(0)));
        assertTrue(state.select(replacement, replacement.rows.get(0)));
    }
    @Test public void timeoutsStopPollingAndStaleResponsesHaveBoundedAutomaticRetries() {
        DirectoryClientState state = new DirectoryClientState(0, NOW); state.poll(NOW);
        assertNull(state.poll(NOW + 16_000_000_000L)); assertEquals("timeout", state.status()); assertFalse(state.waiting());
        for (int i = 0; i < 3; i++) {
            if (i == 0) state.refresh(NOW + 20_000_000_000L);
            long time = NOW + 20_000_000_000L + i * 1_000_000_000L;
            DirectoryQuery query = state.poll(time); assertNotNull(query);
            state.accept(new DirectoryPage(query, DirectoryPage.Result.STALE, UUID.randomUUID(), 3, 0, false, Collections.emptyList()), time);
        }
        assertFalse(state.waiting()); assertEquals("stale", state.status()); assertNull(state.poll(NOW + 30_000_000_000L));
    }
    @Test public void reopenedDirectoryRespectsSpacingAndBusyReplyClearsWaiting() {
        DirectoryClientState state = new DirectoryClientState(0, NOW, NOW + 550_000_000L);
        assertNull(state.poll(NOW));
        assertNull(state.poll(NOW + 549_999_999L));
        DirectoryQuery query = state.poll(NOW + 550_000_000L);
        assertNotNull(query);
        assertTrue(state.waiting());
        assertTrue(state.accept(new DirectoryPage(query, DirectoryPage.Result.BUSY, null, 0, 0, false, Collections.emptyList()),
                NOW + 600_000_000L));
        assertFalse(state.waiting());
        assertEquals("busy", state.status());
    }
    @Test public void sortChangesRefetchTheFirstPageAndRepliesForTheOldOrderAreIgnored() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        DirectoryQuery byName = state.poll(NOW); assertEquals(DirectorySort.NAME, byName.sort); assertNull(byName.origin);
        state.setSort(DirectorySort.OWNER, NOW);
        assertFalse(state.accept(response(byName), NOW));
        DirectoryQuery byOwner = state.poll(NOW + 600_000_000L);
        assertEquals(DirectorySort.OWNER, byOwner.sort); assertNull(byOwner.expectedWorld);
        DirectoryQuery forged = new DirectoryQuery(byOwner.screenId, byOwner.requestId, 0, 0, null, 0, "");
        assertFalse(state.accept(response(forged), NOW)); assertTrue(state.accept(response(byOwner), NOW));
        state.setSort(DirectorySort.OWNER, NOW); assertFalse(state.waiting());
    }
    @Test public void nearestKeepsItsStartingPointAcrossPagesAndTakesANewOneOnRefresh() {
        MachineAddress start = new MachineAddress(0, 10, 64, 10), moved = new MachineAddress(0, 90, 64, 10);
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        state.setSort(DirectorySort.NEAREST, NOW); state.setPosition(start);
        DirectoryQuery first = state.poll(NOW); assertEquals(start, first.origin);
        UUID world = UUID.randomUUID(); List<DirectoryPage.Row> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) rows.add(new DirectoryPage.Row(new MachineDirectoryEntry(new MachineAddress(0, i, 64, 1),
                UUID.randomUUID(), null, "", "", MachineDirectoryEntry.Evidence.OBSERVED), DirectoryPage.State.RECORDED));
        assertTrue(state.accept(new DirectoryPage(first, DirectoryPage.Result.OK, world, 1, 60, false, rows), NOW));
        state.setPosition(moved); state.setPosition(new MachineAddress(5, 0, 0, 0));
        state.turnPage(1, NOW);
        DirectoryQuery second = state.poll(NOW + 600_000_000L);
        assertEquals(1, second.page); assertEquals(start, second.origin);
        state.refresh(NOW);
        assertEquals(moved, state.poll(NOW + 1_200_000_000L).origin);
    }
    @Test public void scopeRefetchesOnlyWhenThereIsSomethingToSearch() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        state.accept(response(state.poll(NOW)), NOW);
        state.setScope(SearchScope.SOLD, NOW); assertFalse(state.waiting()); assertEquals(SearchScope.SOLD, state.scope());
        state.setSearch("iron", NOW);
        DirectoryQuery sold = state.poll(NOW + 600_000_000L); assertEquals(SearchScope.SOLD, sold.scope);
        state.accept(response(sold), NOW);
        state.setScope(SearchScope.PAID, NOW); assertTrue(state.waiting()); assertNull(state.page());
        assertEquals(SearchScope.PAID, state.poll(NOW + 1_200_000_000L).scope);
    }
    @Test public void returningFromATradeRestoresOrderAndScope() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        state.setSort(DirectorySort.NEAREST, NOW); state.setScope(SearchScope.PAID, NOW); state.setSearch("iron", NOW);
        state.accept(response(state.poll(NOW + 600_000_000L)), NOW);
        DirectoryClientState returned = new DirectoryClientState(0, NOW); returned.restore(state.bookmark(0), NOW);
        assertEquals(DirectorySort.NEAREST, returned.sort()); assertEquals(SearchScope.PAID, returned.scope());
        DirectoryQuery query = returned.poll(NOW); assertEquals("iron", query.search); assertEquals(SearchScope.PAID, query.scope);
    }
    @Test public void tabTotalsStayVisibleWhileAnotherListingLoadsAndErrorsDoNotClearThem() {
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        assertEquals(-1, state.tabTotal(DirectoryTab.ALL));
        DirectoryQuery first = state.poll(NOW);
        state.accept(new DirectoryPage(first, DirectoryPage.Result.OK, UUID.randomUUID(), 1, 0, false, Collections.emptyList(), "",
                Arrays.asList(7, 3, 2, 1)), NOW);
        assertEquals(7, state.tabTotal(DirectoryTab.ALL)); assertEquals(1, state.tabTotal(DirectoryTab.MINE));
        state.setTab(DirectoryTab.MINE, NOW); assertEquals(3, state.tabTotal(DirectoryTab.ECONOMY));
        state.accept(new DirectoryPage(state.poll(NOW + 600_000_000L), DirectoryPage.Result.BUSY, null, 0, 0, false, Collections.emptyList()), NOW);
        assertEquals(2, state.tabTotal(DirectoryTab.FAVORITES));
    }
    @Test public void aChosenItemReplacesTheSearchAndEditingReturnsToTextAcrossEverything() {
        ItemFilter coal = ItemFilter.of("minecraft:coal", 0);
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        state.setItem(ItemFilter.NONE, "", NOW); assertEquals(SearchScope.ANY, state.scope());
        state.setItem(coal, "Kömür", NOW);
        DirectoryQuery sold = state.poll(NOW); assertEquals(coal, sold.items); assertEquals("", sold.search); assertEquals(SearchScope.SOLD, sold.scope);
        state.accept(response(sold), NOW);
        state.setScope(SearchScope.PAID, NOW); assertTrue(state.waiting());
        DirectoryQuery paid = state.poll(NOW + 600_000_000L); assertEquals(coal, paid.items); assertEquals(SearchScope.PAID, paid.scope);
        state.accept(response(paid), NOW);
        DirectoryClientState returned = new DirectoryClientState(0, NOW); returned.restore(state.bookmark(0), NOW);
        assertEquals("Kömür", returned.itemName()); assertEquals(coal, returned.poll(NOW).items);
        state.setSearch("", NOW); assertTrue(state.item().isEmpty()); assertEquals("", state.itemName()); assertEquals(SearchScope.ANY, state.scope());
        DirectoryQuery all = state.poll(NOW + 2_000_000_000L); assertTrue(all.items.isEmpty()); assertEquals("", all.search);
    }
    @Test public void textSearchWaitsForLocalNamesWithoutBlockingTheFullListing() {
        ItemFilter iron = ItemFilter.of("minecraft:iron_ingot", 0); boolean[] ready = {false};
        DirectoryClientState state = new DirectoryClientState(0, NOW);
        state.setLocalNames(text -> !ready[0] ? null : text.equals("demir") ? iron : ItemFilter.NONE);
        DirectoryQuery first = state.poll(NOW); assertNotNull(first); assertTrue(first.items.isEmpty()); state.accept(response(first), NOW);
        state.setSearch("demir", NOW);
        assertNull(state.poll(NOW + 600_000_000L)); assertTrue(state.waiting());
        ready[0] = true;
        DirectoryQuery query = state.poll(NOW + 700_000_000L); assertEquals("demir", query.search); assertEquals(iron, query.items);
    }
}
