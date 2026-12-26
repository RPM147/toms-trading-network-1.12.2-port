package com.tom.trading.directory;

import java.util.Comparator;

/** Presentation order only. Every order ends with the address, so paging never skips or repeats a machine. */
public enum DirectorySort {
    NAME, OWNER, NEAREST;

    static final Comparator<MachineDirectoryEntry> BY_NAME = (a, b) -> {
        int order = labels(a.nameKey, b.nameKey);
        return order != 0 ? order : MachineAddress.ORDER.compare(a.address, b.address);
    };
    static final Comparator<MachineDirectoryEntry> BY_OWNER = (a, b) -> {
        int order = labels(a.ownerKey, b.ownerKey);
        return order != 0 ? order : BY_NAME.compare(a, b);
    };

    /** Unnamed machines and unknown owners follow the labelled ones. */
    private static int labels(String a, String b) {
        if (a.isEmpty() != b.isEmpty()) return a.isEmpty() ? 1 : -1;
        return a.compareTo(b);
    }

    /** Machines in the origin's dimension by distance, then other dimensions in address order. */
    static Comparator<MachineDirectoryEntry> nearest(MachineAddress origin) {
        return (a, b) -> {
            boolean near = a.address.dimension == origin.dimension, otherNear = b.address.dimension == origin.dimension;
            if (near != otherNear) return near ? -1 : 1;
            int order = near ? Long.compare(squaredDistance(origin, a.address), squaredDistance(origin, b.address)) : 0;
            return order != 0 ? order : MachineAddress.ORDER.compare(a.address, b.address);
        };
    }

    /** Address coordinates are bounded to 30 million, so this cannot overflow. */
    public static long squaredDistance(MachineAddress a, MachineAddress b) {
        long x = (long) a.x - b.x, y = (long) a.y - b.y, z = (long) a.z - b.z;
        return x * x + y * y + z * z;
    }
}
