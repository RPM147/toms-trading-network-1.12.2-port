package com.tom.trading.directory;

import java.util.UUID;

/** Correlation and snapshot cursor only; none of these client fields authorize a trade. */
public final class DirectoryQuery {
    public static final int PAGE_SIZE = 50;
    public static final int MAX_PAGE = (MachineDirectoryData.MAX_ENTRIES - 1) / PAGE_SIZE;
    public final UUID screenId, expectedWorld;
    public final long requestId, expectedRevision;
    public final int playerDimension, page;
    public final String search;
    public final DirectoryTab tab;
    /** Optional idempotent change to the authenticated player's own favorites. */
    public final UUID favoriteMachine;
    public final boolean favoriteValue;
    public final DirectorySort sort;
    public final SearchScope scope;
    /** Client-chosen reference point, present only for NEAREST. Fixed across pages so walking cannot reorder them. */
    public final MachineAddress origin;
    /** Alone it selects exactly these items; with search text it adds them to the text matches. Not echoed in replies. */
    public final ItemFilter items;

    public DirectoryQuery(UUID screenId, long requestId, int playerDimension, int page,
                          UUID expectedWorld, long expectedRevision, String search) {
        this(screenId, requestId, playerDimension, page, expectedWorld, expectedRevision, search, DirectoryTab.ALL);
    }
    public DirectoryQuery(UUID screenId, long requestId, int playerDimension, int page,
                          UUID expectedWorld, long expectedRevision, String search, DirectoryTab tab) {
        this(screenId, requestId, playerDimension, page, expectedWorld, expectedRevision, search, tab, null, false);
    }
    public DirectoryQuery(UUID screenId, long requestId, int playerDimension, int page,
                          UUID expectedWorld, long expectedRevision, String search, DirectoryTab tab,
                          UUID favoriteMachine, boolean favoriteValue) {
        this(screenId, requestId, playerDimension, page, expectedWorld, expectedRevision, search, tab,
                favoriteMachine, favoriteValue, DirectorySort.NAME, SearchScope.ANY, null);
    }
    public DirectoryQuery(UUID screenId, long requestId, int playerDimension, int page,
                          UUID expectedWorld, long expectedRevision, String search, DirectoryTab tab,
                          UUID favoriteMachine, boolean favoriteValue,
                          DirectorySort sort, SearchScope scope, MachineAddress origin) {
        this(screenId, requestId, playerDimension, page, expectedWorld, expectedRevision, search, tab,
                favoriteMachine, favoriteValue, sort, scope, origin, ItemFilter.NONE);
    }
    private DirectoryQuery(UUID screenId, long requestId, int playerDimension, int page,
                           UUID expectedWorld, long expectedRevision, String search, DirectoryTab tab,
                           UUID favoriteMachine, boolean favoriteValue,
                           DirectorySort sort, SearchScope scope, MachineAddress origin, ItemFilter items) {
        if (items == null || tab == null || sort == null || scope == null || (sort == DirectorySort.NEAREST) != (origin != null)
                || (origin != null && origin.dimension != playerDimension)
                || screenId == null || requestId <= 0 || page < 0 || page > MAX_PAGE || !DirectoryText.valid(search)
                || (favoriteMachine == null && favoriteValue)
                || (favoriteMachine != null && expectedWorld == null)
                || (expectedWorld == null ? expectedRevision != 0 || page != 0 : expectedRevision <= 0))
            throw new IllegalArgumentException("Invalid directory query");
        this.screenId = screenId; this.requestId = requestId; this.playerDimension = playerDimension;
        this.page = page; this.expectedWorld = expectedWorld; this.expectedRevision = expectedRevision; this.search = search;
        this.tab = tab;
        this.favoriteMachine = favoriteMachine; this.favoriteValue = favoriteValue;
        this.sort = sort; this.scope = scope; this.origin = origin; this.items = items;
    }
    public DirectoryQuery withItems(ItemFilter items) {
        return new DirectoryQuery(screenId, requestId, playerDimension, page, expectedWorld, expectedRevision, search, tab,
                favoriteMachine, favoriteValue, sort, scope, origin, items);
    }
}
