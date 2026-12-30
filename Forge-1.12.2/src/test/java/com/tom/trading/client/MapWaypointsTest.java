package com.tom.trading.client;

import com.tom.trading.directory.MachineAddress;
import org.junit.Test;
import static org.junit.Assert.*;

public class MapWaypointsTest {
    private static final MachineAddress TARGET = new MachineAddress(-1, -200, 71, 64);

    @Test public void usesTargetWorldAndEscapesNameAfterPickingSymbol() {
        assertArrayEquals(new String[]{"xaero_waypoint_add", "^col^iron^col^ gold", "I", "-200", "71", "64",
                        "14", "false", "0", "Internal-dim%^min^1-waypoints"},
                MapWaypoints.arguments(":iron: gold", "Machine", TARGET));
    }
    @Test public void removesFormattingAndControls() {
        String[] args = MapWaypoints.arguments("\u00a7a\u00a7l#7\tA\nB\u0000\u00a7", "Machine", new MachineAddress(2, 0, 0, 0));
        assertEquals("#7AB", args[1]);
        assertEquals("7", args[2]);
        assertEquals("Internal-dim%2-waypoints", args[9]);
    }
    @Test public void uppercaseSymbolNeverExpandsIntoMultipleLetters() {
        assertEquals("\ufb03", MapWaypoints.arguments("\ufb03 shop", "Machine", TARGET)[2]);
        assertEquals("\u00df", MapWaypoints.arguments("\u00df shop", "Machine", TARGET)[2]);
    }
    @Test public void truncationKeepsOnlyCompletePairs() {
        String prefix = "123456789012345678901234567890", pair = "\ud83d\udccd";
        assertEquals(prefix + pair, MapWaypoints.arguments(prefix + pair + "x", "Machine", TARGET)[1]);
        assertEquals(prefix + "x", MapWaypoints.arguments(prefix + "x" + pair, "Machine", TARGET)[1]);
    }
    @Test public void emptyOrInvisibleNameUsesLocalizedFallback() {
        assertEquals("Otomat", MapWaypoints.arguments("", "Otomat", TARGET)[1]);
        assertEquals("O", MapWaypoints.arguments(" \u00a7c\n", "Otomat", TARGET)[2]);
        assertEquals("V", MapWaypoints.arguments("", "", TARGET)[1]);
        assertEquals("V", MapWaypoints.arguments("?!", "Otomat", TARGET)[2]);
    }
}
