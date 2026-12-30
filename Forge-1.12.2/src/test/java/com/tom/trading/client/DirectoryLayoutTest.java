package com.tom.trading.client;

import org.junit.Test;
import static org.junit.Assert.*;

public class DirectoryLayoutTest {
    private static final int[][] SCREENS = {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {854, 480}, {960, 540}, {1920, 1080}};

    @Test public void everySectionStaysInsideThePanelWithoutOverlapAtCommonScales() {
        for (int[] screen : SCREENS) {
            DirectoryLayout l = new DirectoryLayout(screen[0], screen[1]);
            String name = screen[0] + "x" + screen[1];
            int right = l.innerLeft + l.innerWidth;
            assertTrue(name, l.left >= 0 && l.left + l.width <= screen[0]);
            assertTrue(name, l.panelBottom <= screen[1]);
            assertTrue(name, l.searchWidth >= 180);
            assertTrue(name, l.scopeX + l.filterWidth <= l.sortX && l.sortX + l.filterWidth == right);
            if (l.filterY == l.searchY) assertTrue(name, l.innerLeft + l.searchWidth < l.scopeX);
            else assertTrue(name, l.searchY + DirectoryLayout.CONTROL <= l.filterY);
            assertTrue(name, l.filterY + DirectoryLayout.CONTROL <= l.listTop);
            assertTrue(name, l.listBottom <= l.feedbackY);
            assertTrue(name, l.feedbackY + 10 * l.feedbackLines <= l.footerY);
            assertTrue(name, l.footerY + DirectoryLayout.CONTROL <= l.panelBottom);
            assertTrue(name, l.innerLeft + l.listWidth <= (l.detailsVisible ? l.detailsLeft : right));
            if (l.detailsVisible) assertEquals(name, right, l.detailsLeft + l.detailsWidth);
            assertTrue(name, l.rowWidth() >= 280);
        }
    }
    @Test public void moreMachinesFitThanTheThreeOfTheOldListAndNarrowScreensDropOnlyThePanel() {
        assertTrue(new DirectoryLayout(640, 360).listHeight() / DirectoryPreviewLayout.ROW_HEIGHT >= 9);
        assertTrue(new DirectoryLayout(480, 270).listHeight() / DirectoryPreviewLayout.ROW_HEIGHT >= 6);
        assertTrue(new DirectoryLayout(320, 240).listHeight() / DirectoryPreviewLayout.ROW_HEIGHT >= 4);
        assertTrue(new DirectoryLayout(480, 270).detailsVisible);
        assertFalse(new DirectoryLayout(427, 240).detailsVisible);
    }
    @Test public void pinTakesOneControlAndGapFromOpenAtEveryPanelWidth() {
        assertEquals(150, new DirectoryLayout(474, 270).detailsWidth);
        for (int width = 474; width <= 716; width++) {
            DirectoryLayout l = new DirectoryLayout(width, 270);
            assertTrue(l.detailsVisible);
            assertEquals(l.detailsLeft + 4, l.openX());
            assertTrue(l.openWidth(true) >= 102);
            assertEquals(l.mapX(), l.openX() + l.openWidth(true) + 4);
            assertEquals(l.favoriteX(), l.mapX() + 16 + 4);
            assertEquals(l.detailsLeft + l.detailsWidth - 4, l.favoriteX() + 16);
            assertEquals(l.favoriteX(), l.openX() + l.openWidth(false) + 4);
        }
    }
    @Test public void rowsAreHitOnlyWhereTheyAreDrawn() {
        DirectoryLayout l = new DirectoryLayout(640, 360);
        int x = l.innerLeft + 5;
        assertEquals(0, l.rowAt(x, l.listTop, 0, 50)); assertEquals(1, l.rowAt(x, l.listTop, 28, 50));
        assertEquals(1, l.rowAt(x, l.listTop + 14, 14, 50));
        assertEquals(-1, l.rowAt(x, l.listTop - 1, 0, 50)); assertEquals(-1, l.rowAt(x, l.listBottom, 0, 50));
        assertEquals(-1, l.rowAt(x, l.listTop + 60, 0, 2));
        assertEquals(-1, l.rowAt(l.innerLeft + l.listWidth - 1, l.listTop, 0, 50));
        assertTrue(l.inScrollbar(l.innerLeft + l.listWidth - 1, l.listTop, 50));
        assertFalse(l.inScrollbar(l.innerLeft + l.listWidth - 1, l.listTop, 2));
    }
    @Test public void scrollingIsClampedAndTheThumbRoundTripsAtBothEnds() {
        DirectoryLayout l = new DirectoryLayout(640, 360);
        assertEquals(0, l.maxScroll(3)); assertEquals(0, l.clampScroll(500, 3)); assertEquals(0, l.clampScroll(-9, 50));
        int max = l.maxScroll(50);
        assertEquals(50 * 28 - l.listHeight(), max); assertEquals(max, l.clampScroll(100000, 50));
        assertEquals(l.listTop, l.thumbY(0, 50));
        assertEquals(l.listBottom, l.thumbY(max, 50) + l.thumbHeight(50));
        assertEquals(0, l.scrollForThumb(l.thumbY(0, 50), 50)); assertEquals(max, l.scrollForThumb(l.thumbY(max, 50), 50));
        assertEquals(0, l.scrollForThumb(-500, 50)); assertEquals(max, l.scrollForThumb(9999, 50));
        assertEquals(0, l.scrollForThumb(l.listTop + 40, 2));
    }
    @Test public void keyboardSelectionScrollsOnlyWhenTheRowIsHidden() {
        DirectoryLayout l = new DirectoryLayout(640, 360);
        assertEquals(10, l.scrollTo(3, 10, 50)); assertEquals(56, l.scrollTo(2, 300, 50));
        int down = l.scrollTo(20, 0, 50);
        assertEquals(21 * 28 - l.listHeight(), down); assertEquals(down, l.scrollTo(20, down, 50));
        assertEquals(l.maxScroll(50), l.scrollTo(49, 0, 50));
    }
    @Test public void tabWidthsShrinkFromTheWidestAndNeverExceedTheSpace() {
        assertArrayEquals(new int[]{30, 40, 50}, DirectoryLayout.fitWidths(new int[]{30, 40, 50}, 120));
        assertArrayEquals(new int[]{30, 35, 35}, DirectoryLayout.fitWidths(new int[]{30, 36, 400}, 100));
        assertArrayEquals(new int[]{0, 0}, DirectoryLayout.fitWidths(new int[]{5, 5}, -3));
    }
}
