package com.tom.trading.compat.invtweaks;

import com.tom.trading.container.ContainerMachineConfig;
import com.tom.trading.container.ContainerMachineTrading;
import com.tom.trading.container.ContainerRemoteTrading;
import invtweaks.api.container.ContainerSection;
import invtweaks.api.container.ContainerSectionCallback;
import net.minecraft.inventory.Slot;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class MachineSectionsTest {
    private static List<Slot> slots(int count) {
        List<Slot> slots = new ArrayList<>();
        for (int i = 0; i < count; i++) slots.add(new Slot(null, i, 0, 0));
        return slots;
    }
    @Test public void allScreensExposeTheirSectionCallback() throws NoSuchMethodException {
        for (Class<?> type : new Class<?>[]{ContainerMachineTrading.class, ContainerRemoteTrading.class, ContainerMachineConfig.class})
            assertTrue(type.getSimpleName(), type.getMethod("sections").isAnnotationPresent(ContainerSectionCallback.class));
    }
    @Test public void tradeScreensHaveNoChest() {
        List<Slot> slots = slots(36);
        Map<ContainerSection, List<Slot>> sections = MachineSections.player(slots);
        assertEquals(3, sections.size());
        assertFalse(sections.containsKey(ContainerSection.CHEST));
        assertEquals(slots.subList(0, 36), sections.get(ContainerSection.INVENTORY));
        assertEquals(slots.subList(0, 27), sections.get(ContainerSection.INVENTORY_NOT_HOTBAR));
        assertEquals(slots.subList(27, 36), sections.get(ContainerSection.INVENTORY_HOTBAR));
    }
    @Test public void popupLeavesOnlyAnEmptyInventoryForTheSortKey() {
        Map<ContainerSection, List<Slot>> sections = MachineSections.sections(slots(52), true);
        assertEquals(1, sections.size());
        assertEquals(Collections.emptyList(), sections.get(ContainerSection.INVENTORY));
    }
    @Test public void onlyStockAndPlayerSlotsCanBeSorted() {
        List<Slot> slots = slots(52);
        Map<ContainerSection, List<Slot>> sections = MachineSections.sections(slots, false);
        assertEquals(4, sections.size());
        assertEquals(slots.subList(0, 8), sections.get(ContainerSection.CHEST));
        assertEquals(slots.subList(16, 52), sections.get(ContainerSection.INVENTORY));
        assertEquals(slots.subList(16, 43), sections.get(ContainerSection.INVENTORY_NOT_HOTBAR));
        assertEquals(slots.subList(43, 52), sections.get(ContainerSection.INVENTORY_HOTBAR));
        for (List<Slot> section : sections.values()) assertTrue(Collections.disjoint(slots.subList(8, 16), section));
    }
}
