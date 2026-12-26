package com.tom.trading.directory;

import java.util.Objects;
import java.util.UUID;

/** Public metadata only. OBSERVED means seen by a server, not loaded or purchasable now. */
public final class MachineDirectoryEntry {
    public enum Evidence { HINT, OBSERVED, UNSUPPORTED }
    public final MachineAddress address;
    public final UUID machineId, ownerId;
    public final String ownerName, name;
    public final Evidence evidence;
    public final OfferPreview preview;
    /** Folded labels for ordering; empty when the machine has no custom name or known owner name. */
    final String nameKey, ownerKey;
    private final String labelText, saleText, paymentText;

    public MachineDirectoryEntry(MachineAddress address, UUID machineId, UUID ownerId,
                                 String ownerName, String name, Evidence evidence) {
        this(address, machineId, ownerId, ownerName, name, evidence, OfferPreview.UNKNOWN);
    }
    public MachineDirectoryEntry(MachineAddress address, UUID machineId, UUID ownerId,
                                 String ownerName, String name, Evidence evidence, OfferPreview preview) {
        this.address = Objects.requireNonNull(address);
        this.machineId = machineId; this.ownerId = ownerId;
        this.ownerName = DirectoryText.label(ownerName); this.name = DirectoryText.label(name);
        this.evidence = Objects.requireNonNull(evidence);
        this.preview = Objects.requireNonNull(preview);
        if (evidence != Evidence.OBSERVED && preview.known) throw new IllegalArgumentException("Unverified preview");
        nameKey = DirectoryText.fold(this.name); ownerKey = DirectoryText.fold(this.ownerName);
        labelText = DirectoryText.fold(this.ownerName + '\n' + this.name + '\n' + (ownerId == null ? "" : ownerId.toString()));
        saleText = itemText(preview.sale); paymentText = itemText(preview.payment);
        if (evidence == Evidence.OBSERVED && machineId == null)
            throw new IllegalArgumentException("Observed machine needs an identity");
    }

    boolean matchesSearch(String normalized) { return matchesSearch(normalized, SearchScope.ANY); }
    /** Search text cannot contain the line breaks between labels, so matches never span two of them. */
    boolean matchesSearch(String normalized, SearchScope scope) { return matchesSearch(normalized, ItemFilter.NONE, scope); }
    /** Recorded text or item identity is enough. The filter carries names the server has no translation for. */
    boolean matchesSearch(String normalized, ItemFilter items, SearchScope scope) {
        if (normalized.isEmpty()) return items.isEmpty() || matchesItems(items, scope);
        return matchesItems(items, scope)
                || (scope != SearchScope.PAID && saleText.contains(normalized))
                || (scope != SearchScope.SOLD && paymentText.contains(normalized))
                || (scope == SearchScope.ANY && labelText.contains(normalized));
    }
    private boolean matchesItems(ItemFilter items, SearchScope scope) {
        return (scope != SearchScope.PAID && items.matchesAny(preview.sale))
                || (scope != SearchScope.SOLD && items.matchesAny(preview.payment));
    }
    private static String itemText(java.util.List<OfferPreview.Item> items) {
        StringBuilder text = new StringBuilder();
        for (OfferPreview.Item item : items) appendItem(text, item);
        return DirectoryText.fold(text.toString());
    }
    private static void appendItem(StringBuilder text, OfferPreview.Item item) {
        text.append('\n').append(item.name).append('\n').append(item.itemId)
                .append('\n').append(item.itemId.replace('_', ' ')).append('\n').append(item.oreName);
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof MachineDirectoryEntry)) return false;
        MachineDirectoryEntry e = (MachineDirectoryEntry) other;
        return address.equals(e.address) && Objects.equals(machineId, e.machineId)
                && Objects.equals(ownerId, e.ownerId) && ownerName.equals(e.ownerName)
                && name.equals(e.name) && evidence == e.evidence && preview.equals(e.preview);
    }
    @Override public int hashCode() { return Objects.hash(address, machineId, ownerId, ownerName, name, evidence, preview); }
}
