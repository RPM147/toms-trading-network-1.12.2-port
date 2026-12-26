package com.tom.trading.client;

import org.junit.Test;
import static org.junit.Assert.*;

public class DirectoryPreviewLayoutTest {
    @Test public void offersTouchTheArrowWithoutOverlapForEveryItemCount() {
        for (int width : new int[]{288, 300, 420}) for (int payments = 0; payments <= 4; payments++) for (int sales = 0; sales <= 4; sales++) {
            DirectoryPreviewLayout layout = new DirectoryPreviewLayout(width, payments, sales);
            for (int count = 1; count <= payments; count++) {
                for (int i = 0; i < count; i++) {
                    int x = layout.iconX(false, i, count);
                    assertTrue(x - 1 >= DirectoryPreviewLayout.STAR_WIDTH + layout.nameWidth);
                    if (i > 0) assertEquals(DirectoryPreviewLayout.CELL, x - layout.iconX(false, i - 1, count));
                }
                int last = layout.iconX(false, count - 1, count) + 17;
                assertTrue(last <= layout.arrowX() && last >= layout.arrowX() - 2);
            }
            for (int count = 1; count <= sales; count++) {
                assertTrue(layout.iconX(true, 0, count) - 1 >= layout.arrowX() + 14);
                assertTrue(layout.iconX(true, count - 1, count) + 17 <= width);
            }
        }
    }
    @Test public void simpleListingsGiveTheFreedSpaceToTheNameAndTheFullestOfferStillLeavesReadableRoom() {
        DirectoryPreviewLayout simple = new DirectoryPreviewLayout(288, 1, 1), full = new DirectoryPreviewLayout(288, 4, 4);
        assertEquals(simple.nameWidth, full.nameWidth + 6 * DirectoryPreviewLayout.CELL);
        assertTrue(full.nameWidth >= 85);
        assertEquals(1, new DirectoryPreviewLayout(288, 0, 0).paymentColumns);
        assertEquals(4, new DirectoryPreviewLayout(288, 9, 9).saleColumns);
    }
    @Test public void iconHitBoxesAreInsideTheRow() {
        int y = DirectoryPreviewLayout.iconY(100);
        assertTrue(y - 1 >= 100 && y + 17 <= 100 + DirectoryPreviewLayout.ROW_HEIGHT);
        assertTrue(DirectoryPreviewLayout.contains(50, y, 50, y));
        assertFalse(DirectoryPreviewLayout.contains(50, y, 50 + DirectoryPreviewLayout.CELL, y));
    }
}
