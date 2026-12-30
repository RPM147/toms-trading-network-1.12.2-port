package com.tom.trading.container;

import org.junit.Test;
import static org.junit.Assert.*;

public class ContainerMachineTest {
    @Test public void onlyConfigurationEarningsAreOutputs() {
        for (int slot = -1; slot <= 52; slot++) {
            assertEquals("configuration slot " + slot, slot >= 8 && slot <= 15, ContainerMachine.isEarningsSlot(true, slot));
            assertFalse("trade slot " + slot, ContainerMachine.isEarningsSlot(false, slot));
        }
    }
}
