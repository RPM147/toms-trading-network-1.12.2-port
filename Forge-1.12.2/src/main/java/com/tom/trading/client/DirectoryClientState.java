package com.tom.trading.client;

import com.tom.trading.directory.DirectoryPage;
import com.tom.trading.directory.DirectoryQuery;
import com.tom.trading.directory.DirectorySort;
import com.tom.trading.directory.DirectoryText;
import com.tom.trading.directory.DirectoryTab;
import com.tom.trading.directory.ItemFilter;
import com.tom.trading.directory.MachineAddress;
import com.tom.trading.directory.SearchScope;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Pure client presentation state. Correlation is not a server-side authorization boundary. */
public final class DirectoryClientState {
    private static final long SPACING = 550_000_000L, DEBOUNCE = 350_000_000L, TIMEOUT = 15_000_000_000L;
    private final UUID screenId = UUID.randomUUID();
    public final int dimension;
    private UUID worldId;
    private long revision, sequence, due, nextSend, deadline;
    private int pageNumber, staleRetries;
    private boolean dirty = true, closed;
    private String search = "", status = "loading";
    private String specialTabName = "";
    private DirectoryTab tab = DirectoryTab.ALL;
    private DirectorySort sort = DirectorySort.NAME;
    private SearchScope scope = SearchScope.ANY;
    private MachineAddress position, origin;
    /** One exact item chosen outside this screen. It replaces the search text until either is changed. */
    private ItemFilter item = ItemFilter.NONE;
    private String itemName = "";
    private Function<String, ItemFilter> localNames = text -> ItemFilter.NONE;
    private List<Integer> tabTotals = Collections.emptyList();
    private DirectoryQuery pending;
    private DirectoryPage page;
    private DirectoryPage.Row selected;
    private UUID favoriteMachine;
    private boolean favoriteValue;
    private Bookmark restoring;
    private boolean restorePageRequested;
    private int restoredScroll;
    private MachineAddress favoriteSelectAddress;
    private UUID favoriteSelectMachine;
    private int favoriteRestoreScroll;

    /** One return path, not a global cache. No quote, row DTO, world or connection objects. */
    public static final class Bookmark {
        public final int dimension, page, scroll;
        public final UUID worldId, machineId;
        public final MachineAddress address;
        public final DirectoryTab tab;
        public final DirectorySort sort;
        public final SearchScope scope;
        public final ItemFilter item;
        public final String search, itemName;
        private Bookmark(DirectoryClientState state, int scroll) {
            dimension = state.dimension; worldId = state.worldId; tab = state.tab; search = state.search;
            sort = state.sort; scope = state.scope; item = state.item; itemName = state.itemName;
            page = state.page.query.page; this.scroll = Math.max(0, Math.min(100000, scroll));
            machineId = state.selected == null ? null : state.selected.entry.machineId;
            address = state.selected == null ? null : state.selected.entry.address;
        }
    }
    public Bookmark bookmark(int scroll) { return page == null || waiting() || closed ? null : new Bookmark(this, scroll); }
    public void restore(Bookmark bookmark, long now) {
        if (closed || sequence != 0 || bookmark == null || bookmark.dimension != dimension) return;
        restoring = bookmark; tab = bookmark.tab; search = bookmark.search;
        sort = bookmark.sort; scope = bookmark.scope; item = bookmark.item; itemName = bookmark.itemName; reset(now);
    }
    public int consumeRestoredScroll() { int value = restoredScroll; restoredScroll = 0; return value; }
    public int selectedIndex() { return page == null ? -1 : page.rows.indexOf(selected); }
    public boolean selectIndex(int index) {
        return page != null && index >= 0 && index < page.rows.size() && select(page, page.rows.get(index));
    }
    public boolean moveSelection(int direction) {
        if (page == null || page.rows.isEmpty() || (direction != -1 && direction != 1)) return false;
        int index = selectedIndex();
        return selectIndex(index < 0 ? (direction > 0 ? 0 : page.rows.size() - 1)
                : Math.max(0, Math.min(page.rows.size() - 1, index + direction)));
    }

    public DirectoryClientState(int dimension, long now) { this(dimension, now, now); }
    public DirectoryClientState(int dimension, long now, long earliestSend) {
        this.dimension = dimension; due = now; nextSend = earliestSend;
        position = new MachineAddress(dimension, 0, 0, 0);
    }
    public String search() { return search; }
    public DirectoryTab tab() { return tab; }
    public String specialTabName() { return specialTabName; }
    public DirectorySort sort() { return sort; }
    public SearchScope scope() { return scope; }
    /** Last unsearched count the server reported for this tab, or -1 before the first listing. */
    public int tabTotal(DirectoryTab tab) { return tabTotals.isEmpty() ? -1 : tabTotals.get(tab.ordinal()); }
    /** Where the player is now. Used by the next fresh listing, never by the pages that follow it. */
    public void setPosition(MachineAddress position) {
        if (position.dimension == dimension) this.position = position;
    }
    public void setSort(DirectorySort next, long now) {
        if (closed || favoriteChanging() || next == null || next == sort) return;
        restoring = null; sort = next; reset(now); staleRetries = 0;
    }
    public void setScope(SearchScope next, long now) {
        if (closed || favoriteChanging() || next == null || next == scope) return;
        scope = next;
        // Without search text every scope lists the same machines.
        if (!search.isEmpty() || !item.isEmpty()) { restoring = null; reset(now); staleRetries = 0; }
    }
    public ItemFilter item() { return item; }
    public String itemName() { return itemName; }
    /** Lists machines that sell this item. The scope can be changed afterwards. */
    public void setItem(ItemFilter next, String name, long now) {
        if (closed || favoriteChanging() || next.isEmpty()) return;
        restoring = null; item = next; itemName = name; search = ""; scope = SearchScope.SOLD; reset(now); staleRetries = 0;
    }
    /** Supplies items whose name matches in the player's language, or null while names are still being read. */
    public void setLocalNames(Function<String, ItemFilter> lookup) { localNames = java.util.Objects.requireNonNull(lookup); }
    public void setTab(DirectoryTab next, long now) {
        if (closed || favoriteChanging() || next == null || next == tab) return;
        restoring = null; tab = next; reset(now); staleRetries = 0;
    }
    public String status() { return status; }
    public DirectoryPage page() { return page; }
    public DirectoryPage.Row selected() { return selected; }
    public boolean waiting() { return dirty || pending != null; }
    public boolean favoriteChanging() { return favoriteMachine != null || (pending != null && pending.favoriteMachine != null); }
    public void setSearch(String text, long now) {
        if (closed || favoriteChanging() || !DirectoryText.valid(text) || (text.equals(search) && item.isEmpty())) return;
        // The selling-only scope belonged to the item that is being replaced.
        if (!item.isEmpty()) { item = ItemFilter.NONE; itemName = ""; scope = SearchScope.ANY; }
        restoring = null; search = text; reset(now + DEBOUNCE); staleRetries = 0;
    }
    public void refresh(long now) { if (!closed && !favoriteChanging()) { restoring = null; reset(now); staleRetries = 0; } }
    /** Queue one explicit set operation, keeping the verified world cursor until it is sent. */
    public boolean changeFavorite(DirectoryPage rendered, DirectoryPage.Row row, long now) {
        return changeFavorite(rendered, row, 0, now);
    }
    public boolean changeFavorite(DirectoryPage rendered, DirectoryPage.Row row, int scroll, long now) {
        if (!select(rendered, row) || row.entry.machineId == null) return false;
        favoriteMachine = row.entry.machineId; favoriteValue = !row.favorite;
        boolean steppingBack = tab == DirectoryTab.FAVORITES && !favoriteValue
                && rendered.rows.size() <= 1 && rendered.query.page > 0;
        restoring = null;
        pageNumber = steppingBack ? rendered.query.page - 1 : rendered.query.page;
        favoriteSelectAddress = steppingBack ? null : row.entry.address;
        favoriteSelectMachine = steppingBack ? null : row.entry.machineId;
        favoriteRestoreScroll = steppingBack ? 0 : Math.max(0, Math.min(100000, scroll));
        page = null; selected = null;
        dirty = true; due = now; status = "loading"; staleRetries = 0;
        return true;
    }
    private void reset(long when) {
        worldId = null; revision = 0; pageNumber = 0; pending = null; page = null; selected = null;
        dirty = true; due = when; status = "loading";
        restorePageRequested = false; restoredScroll = 0;
        favoriteMachine = null; favoriteValue = false;
        clearFavoriteRestore();
    }
    private void clearFavoriteRestore() {
        favoriteSelectAddress = null; favoriteSelectMachine = null; favoriteRestoreScroll = 0;
    }
    public void turnPage(int direction, long now) {
        if (closed || waiting() || page == null || (direction != -1 && direction != 1)) return;
        int next = page.query.page + direction;
        if (next < 0 || next >= page.pageCount()) return;
        restoring = null; restoredScroll = 0;
        pageNumber = next; page = null; selected = null; due = now; dirty = true; status = "loading"; staleRetries = 0;
    }
    public DirectoryQuery poll(long now) {
        if (closed) return null;
        if (pending != null && now - deadline >= 0) {
            pending = null; status = "timeout"; // No endless polling or auto purchase retries.
        }
        if (!dirty || now - due < 0 || now - nextSend < 0) return null;
        if (sequence == Long.MAX_VALUE) { close(); return null; }
        ItemFilter items = !item.isEmpty() ? item : search.isEmpty() ? ItemFilter.NONE : localNames.apply(search);
        if (items == null) return null;
        if (worldId == null || origin == null) origin = position;
        pending = new DirectoryQuery(screenId, ++sequence, dimension, pageNumber, worldId, revision, search, tab,
                favoriteMachine, favoriteValue, sort, scope, sort == DirectorySort.NEAREST ? origin : null).withItems(items);
        favoriteMachine = null; favoriteValue = false;
        deadline = now + TIMEOUT; nextSend = now + SPACING; dirty = false;
        return pending;
    }
    public boolean accept(DirectoryPage response, long now) {
        if (closed || pending == null || !response.query.screenId.equals(screenId)
                || response.query.requestId != pending.requestId || response.query.playerDimension != dimension
                || response.query.tab != tab || !response.query.search.equals(search) || response.query.page != pageNumber
                || response.query.sort != pending.sort || response.query.scope != pending.scope
                || !java.util.Objects.equals(response.query.origin, pending.origin)
                || !java.util.Objects.equals(response.query.expectedWorld, pending.expectedWorld)
                || !java.util.Objects.equals(response.query.favoriteMachine, pending.favoriteMachine)
                || response.query.favoriteValue != pending.favoriteValue
                || response.query.expectedRevision != pending.expectedRevision) return false;
        pending = null; selected = null; specialTabName = response.specialTabName;
        if (response.result == DirectoryPage.Result.OK) {
            page = response; worldId = response.worldId; revision = response.revision;
            if (!response.tabTotals.isEmpty()) tabTotals = response.tabTotals;
            if (restoring != null) {
                if (!restoring.worldId.equals(worldId)) {
                    restoring = null; tab = DirectoryTab.ALL; search = ""; scope = SearchScope.ANY;
                    item = ItemFilter.NONE; itemName = "";
                    reset(now + SPACING); return true;
                }
                int target = Math.min(restoring.page, response.pageCount() - 1);
                if (!restorePageRequested && target != response.query.page) {
                    pageNumber = target; page = null; dirty = true; due = now + SPACING; restorePageRequested = true;
                    return true;
                }
                // A deleted/changed row must not turn a reused index into a selected machine.
                selected = findTargetRow(response.rows, restoring.address, restoring.machineId);
                restoredScroll = restoring.scroll; restoring = null;
            }
            if (response.query.favoriteMachine != null) {
                selected = findTargetRow(response.rows, favoriteSelectAddress, favoriteSelectMachine);
                restoredScroll = favoriteRestoreScroll;
                clearFavoriteRestore();
            }
            status = response.total == 0 ? "empty" : "ready"; staleRetries = 0;
        } else if (response.result == DirectoryPage.Result.STALE && response.query.favoriteMachine != null) {
            page = null; status = "favorite_stale"; clearFavoriteRestore();
        } else if (response.result == DirectoryPage.Result.STALE && staleRetries++ < 2) {
            reset(now + SPACING); status = "stale_retry";
        } else {
            page = null; status = response.result.name().toLowerCase(java.util.Locale.ROOT); clearFavoriteRestore();
        }
        return true;
    }
    private static DirectoryPage.Row findTargetRow(java.util.List<DirectoryPage.Row> rows, MachineAddress address, UUID machineId) {
        if (address == null) return null;
        for (DirectoryPage.Row row : rows) {
            if (row.entry.address.equals(address) && java.util.Objects.equals(row.entry.machineId, machineId)) return row;
        }
        return null;
    }
    /** Clicks bind to the page that was actually rendered, not a new row at the same screen index. */
    public boolean select(DirectoryPage rendered, DirectoryPage.Row row) {
        if (closed || waiting() || page == null || page != rendered || !page.rows.contains(row)) return false;
        selected = row; return true;
    }
    public void close() { closed = true; pending = null; page = null; selected = null; restoring = null; dirty = false; specialTabName = ""; favoriteMachine = null; clearFavoriteRestore(); }
}
