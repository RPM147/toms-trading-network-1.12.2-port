package com.tom.trading.directory;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/** Save-owned cooperative query queue. Work is metadata-only and bounded across all players. */
public final class DirectoryPager {
    public static final int MAX_JOBS = 64, RECORDS_PER_TICK = 4096, SLICE = 256;
    public static final long TIMEOUT_NANOS = 10_000_000_000L;
    private final MachineDirectoryData data;
    private final LinkedHashMap<UUID, Job> jobs = new LinkedHashMap<>();
    // Only public ALL-tab matches are shared. Row status and favorite flags are built for each request.
    private static final int MAX_SEARCHES = 16, MAX_CACHED_MATCHES = 1024;
    private final LinkedHashMap<String, List<MachineDirectoryEntry>> searches =
            new LinkedHashMap<>(MAX_SEARCHES, 0.75f, true);
    private long searchRevision;

    DirectoryPager(MachineDirectoryData data) { this.data = data; }
    public int pendingCount() { return jobs.size(); }
    public void submit(UUID player, DirectoryQuery query, long now, BooleanSupplier active, Consumer<DirectoryPage> answer) {
        submit(player, query, Collections.emptySet(), now, active, answer);
    }
    public void submit(UUID player, DirectoryQuery query, Set<UUID> favorites, long now,
                       BooleanSupplier active, Consumer<DirectoryPage> answer) {
        jobs.remove(player); // New search supersedes the old search; never retain multiple jobs per player.
        if (!data.isSupported()) { answer.accept(error(query, DirectoryPage.Result.UNAVAILABLE)); return; }
        if (query.expectedWorld != null && (!query.expectedWorld.equals(data.getWorldId())
                || query.expectedRevision != data.getRevision())) {
            answer.accept(error(query, DirectoryPage.Result.STALE)); return;
        }
        if (jobs.size() >= MAX_JOBS) { answer.accept(error(query, DirectoryPage.Result.BUSY)); return; }
        if (favorites.size() > PlayerFavorites.MAX_FAVORITES || favorites.contains(null))
            throw new IllegalArgumentException("Invalid favorite snapshot");
        if (searchRevision != data.getRevision()) {
            searches.clear();
            searchRevision = data.getRevision();
        }
        jobs.put(player, new Job(player, query, favorites, now, active, answer));
    }
    public void cancel(UUID player) { jobs.remove(player); }

    /** Returns visited record count for focused bounds tests, not a runtime TPS metric. */
    public int tick(long now, IntPredicate registeredDimension) {
        int visited = 0, turns = 0;
        while (!jobs.isEmpty() && visited < RECORDS_PER_TICK && turns++ < MAX_JOBS) {
            Iterator<Map.Entry<UUID, Job>> iterator = jobs.entrySet().iterator();
            Map.Entry<UUID, Job> first = iterator.next();
            UUID player = first.getKey(); Job job = first.getValue(); iterator.remove();
            if (!job.active.getAsBoolean()) continue;
            if (!data.isSupported()) { job.answer.accept(error(job.query, DirectoryPage.Result.UNAVAILABLE)); continue; }
            if (job.revision != data.getRevision()) { job.answer.accept(error(job.query, DirectoryPage.Result.STALE)); continue; }
            if (now - job.started >= TIMEOUT_NANOS || now < job.started) {
                job.answer.accept(error(job.query, DirectoryPage.Result.BUSY)); continue;
            }
            int allowance = Math.min(SLICE, RECORDS_PER_TICK - visited);
            while (allowance-- > 0 && !job.pageComplete() && job.entries.hasNext()) {
                MachineDirectoryEntry entry = job.entries.next(); visited++;
                if (job.cachedTotal >= 0) {
                    job.rows.add(row(entry, registeredDimension, job.favorites.contains(entry.machineId)));
                    continue;
                }
                if ((job.query.tab == DirectoryTab.ECONOMY && !data.isSpecial(entry.machineId))
                        || (job.query.tab == DirectoryTab.FAVORITES && !job.favorites.contains(entry.machineId))
                        || (job.query.tab == DirectoryTab.MINE && !job.player.equals(entry.ownerId))
                        || !entry.matchesSearch(job.search, job.query.scope)) continue;
                int matchingIndex = job.total++;
                if (job.nearest != null) { job.keepNearest(entry); continue; }
                if (job.matches != null) {
                    if (job.matches.size() == MAX_CACHED_MATCHES) job.matches = null;
                    else job.matches.add(entry);
                }
                if (matchingIndex >= job.query.page * DirectoryQuery.PAGE_SIZE && job.rows.size() < DirectoryQuery.PAGE_SIZE)
                    job.rows.add(row(entry, registeredDimension, job.favorites.contains(entry.machineId)));
            }
            if (!job.pageComplete() && job.entries.hasNext()) {
                jobs.put(player, job);
                continue;
            }
            if (job.matches != null) {
                searches.put(job.cacheKey(), job.matches);
                if (searches.size() > MAX_SEARCHES) searches.remove(searches.keySet().iterator().next());
            }
            for (MachineDirectoryEntry entry : job.nearestPage())
                job.rows.add(row(entry, registeredDimension, job.favorites.contains(entry.machineId)));
            if (job.query.page > 0 && job.rows.isEmpty()) job.answer.accept(error(job.query, DirectoryPage.Result.STALE));
            else job.answer.accept(new DirectoryPage(job.query, DirectoryPage.Result.OK, data.getWorldId(), job.revision,
                    job.resultTotal(), data.isBackfillComplete(), job.rows, "", data.tabTotals(player, job.favorites)));
        }
        return visited;
    }
    private DirectoryPage.Row row(MachineDirectoryEntry entry, IntPredicate registeredDimension, boolean favorite) {
        DirectoryPage.State state;
        if (!registeredDimension.test(entry.address.dimension)) state = DirectoryPage.State.REMOVED_DIMENSION;
        else if (entry.evidence == MachineDirectoryEntry.Evidence.UNSUPPORTED) state = DirectoryPage.State.UNSUPPORTED;
        else if (entry.machineId == null) state = DirectoryPage.State.LEGACY;
        else if (data.hasIdentityConflict(entry.machineId)) state = DirectoryPage.State.IDENTITY_CONFLICT;
        else if (entry.evidence == MachineDirectoryEntry.Evidence.HINT) state = DirectoryPage.State.UNVERIFIED;
        else state = DirectoryPage.State.RECORDED;
        return new DirectoryPage.Row(entry, state, favorite);
    }
    private DirectoryPage error(DirectoryQuery query, DirectoryPage.Result result) {
        return new DirectoryPage(query, result, data.getWorldId(), data.isSupported() ? data.getRevision() : 0,
                0, false, Collections.emptyList());
    }
    private final class Job {
        final UUID player;
        final DirectoryQuery query;
        final long started, revision;
        final String search;
        final Iterator<MachineDirectoryEntry> entries;
        final BooleanSupplier active;
        final Consumer<DirectoryPage> answer;
        final List<DirectoryPage.Row> rows = new ArrayList<>();
        final Set<UUID> favorites;
        final int cachedTotal;
        /** Farthest first and never larger than the requested page needs. Null for the indexed orders. */
        final PriorityQueue<MachineDirectoryEntry> nearest;
        List<MachineDirectoryEntry> matches;
        int total;
        Job(UUID player, DirectoryQuery query, Set<UUID> favorites, long now, BooleanSupplier active, Consumer<DirectoryPage> answer) {
            this.player = player; this.query = query; started = now; revision = data.getRevision(); search = DirectoryText.fold(query.search);
            this.favorites = Collections.unmodifiableSet(new HashSet<>(favorites));
            nearest = query.sort != DirectorySort.NEAREST ? null
                    : new PriorityQueue<>(DirectorySort.nearest(query.origin).reversed());
            // Player-relative orders are never shared.
            boolean cacheable = query.tab == DirectoryTab.ALL && !search.isEmpty() && nearest == null;
            List<MachineDirectoryEntry> cached = cacheable ? searches.get(cacheKey()) : null;
            cachedTotal = cached == null ? -1 : cached.size();
            if (cached != null) {
                int from = Math.min(query.page * DirectoryQuery.PAGE_SIZE, cachedTotal);
                entries = cached.subList(from, Math.min(from + DirectoryQuery.PAGE_SIZE, cachedTotal)).iterator();
            } else if (query.tab == DirectoryTab.ECONOMY) entries = data.orderedSpecialRecords(query.sort);
            else if (query.tab == DirectoryTab.FAVORITES) entries = data.orderedRecordsFor(this.favorites, query.sort);
            else if (query.tab == DirectoryTab.MINE) entries = data.orderedRecordsOwnedBy(player, query.sort);
            else {
                entries = data.orderedRecords(query.sort);
                if (cacheable) matches = new ArrayList<>();
            }
            this.active = active; this.answer = answer;
        }
        /** Search text has no line breaks, so the three parts cannot be confused. */
        String cacheKey() { return query.sort.name() + '\n' + query.scope.name() + '\n' + search; }
        void keepNearest(MachineDirectoryEntry entry) {
            nearest.add(entry);
            if (nearest.size() > (query.page + 1) * DirectoryQuery.PAGE_SIZE) nearest.poll();
        }
        List<MachineDirectoryEntry> nearestPage() {
            LinkedList<MachineDirectoryEntry> page = new LinkedList<>();
            if (nearest != null)
                while (nearest.size() > query.page * DirectoryQuery.PAGE_SIZE) page.addFirst(nearest.poll());
            return page;
        }
        boolean pageComplete() {
            // Empty search already knows its total. The common first page visits only 50 records.
            return unfiltered() && nearest == null && total >= Math.min(data.size(), (query.page + 1) * DirectoryQuery.PAGE_SIZE);
        }
        boolean unfiltered() { return search.isEmpty() && query.tab == DirectoryTab.ALL; }
        int resultTotal() {
            if (cachedTotal >= 0) return cachedTotal;
            return unfiltered() ? data.size() : total;
        }
    }
}
