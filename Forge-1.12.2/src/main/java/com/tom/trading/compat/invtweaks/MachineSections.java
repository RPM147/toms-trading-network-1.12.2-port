package com.tom.trading.compat.invtweaks;

import invtweaks.api.container.ContainerSection;
import net.minecraft.inventory.Slot;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class MachineSections {
    private MachineSections() { }

    public static Map<ContainerSection, List<Slot>> sections(List<Slot> slots, boolean covered) {
        // Inventory Tweaks 1.63 throws on R if INVENTORY is missing, but accepts zero slots.
        if (covered) return Collections.singletonMap(ContainerSection.INVENTORY, Collections.emptyList());
        // Earnings (8-15) are output only and must never be sorted.
        Map<ContainerSection, List<Slot>> sections = player(slots.subList(16, 52));
        sections.put(ContainerSection.CHEST, slots.subList(0, 8));
        return sections;
    }

    public static Map<ContainerSection, List<Slot>> player(List<Slot> slots) {
        Map<ContainerSection, List<Slot>> sections = new EnumMap<>(ContainerSection.class);
        sections.put(ContainerSection.INVENTORY, slots);
        sections.put(ContainerSection.INVENTORY_NOT_HOTBAR, slots.subList(0, 27));
        sections.put(ContainerSection.INVENTORY_HOTBAR, slots.subList(27, 36));
        return sections;
    }
}
