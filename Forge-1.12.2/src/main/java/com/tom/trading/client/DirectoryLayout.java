package com.tom.trading.client;

/** Pure screen geometry for the machine directory, in scaled GUI pixels. */
public final class DirectoryLayout {
    public static final int CONTROL = 16, SCROLLBAR = 6, FILTER_WIDTH = 100, GAP = 4;
    public final int left, width, tabsY, panelTop, panelBottom;
    public final int innerLeft, innerWidth;
    public final int searchY, searchWidth, filterY, scopeX, sortX, filterWidth;
    public final int listTop, listBottom, listWidth;
    public final boolean detailsVisible;
    public final int detailsLeft, detailsWidth;
    public final int feedbackY, feedbackLines, footerY;

    public DirectoryLayout(int screenWidth, int screenHeight) {
        width = Math.min(700, screenWidth - 16); left = (screenWidth - width) / 2;
        innerLeft = left + GAP; innerWidth = width - 2 * GAP;
        tabsY = 6; panelTop = tabsY + CONTROL; panelBottom = screenHeight - 6;

        boolean oneLine = innerWidth >= 420;
        searchY = panelTop + GAP; filterY = oneLine ? searchY : searchY + CONTROL + 3;
        filterWidth = oneLine ? FILTER_WIDTH : (innerWidth - GAP) / 2;
        sortX = innerLeft + innerWidth - filterWidth; scopeX = sortX - GAP - filterWidth;
        searchWidth = oneLine ? scopeX - GAP - innerLeft : innerWidth;

        footerY = panelBottom - GAP - CONTROL;
        feedbackLines = oneLine ? 1 : 2; feedbackY = footerY - 3 - feedbackLines * 10;
        listTop = filterY + CONTROL + GAP; listBottom = Math.max(listTop + DirectoryPreviewLayout.ROW_HEIGHT, feedbackY - 5);

        detailsVisible = innerWidth >= 450;
        detailsWidth = detailsVisible ? Math.max(150, Math.min(210, innerWidth / 3)) : 0;
        detailsLeft = innerLeft + innerWidth - detailsWidth;
        listWidth = detailsVisible ? innerWidth - detailsWidth - GAP : innerWidth;
    }
    /** Width available to row contents, always leaving room for the scroll bar. */
    public int rowWidth() { return listWidth - SCROLLBAR - 2; }
    public int openX() { return detailsLeft + GAP; }
    public int favoriteX() { return detailsLeft + detailsWidth - GAP - CONTROL; }
    public int mapX() { return favoriteX() - GAP - CONTROL; }
    public int openWidth(boolean map) { return (map ? mapX() : favoriteX()) - GAP - openX(); }
    public int listHeight() { return listBottom - listTop; }
    public int maxScroll(int rows) { return Math.max(0, rows * DirectoryPreviewLayout.ROW_HEIGHT - listHeight()); }
    public int clampScroll(int scroll, int rows) { return Math.max(0, Math.min(maxScroll(rows), scroll)); }
    /** Smallest scroll change that makes the whole row visible. */
    public int scrollTo(int index, int scroll, int rows) {
        int top = index * DirectoryPreviewLayout.ROW_HEIGHT, bottom = top + DirectoryPreviewLayout.ROW_HEIGHT;
        return clampScroll(top < scroll ? top : Math.max(scroll, bottom - listHeight()), rows);
    }
    public boolean inList(int x, int y) {
        return x >= innerLeft && x < innerLeft + listWidth && y >= listTop && y < listBottom;
    }
    /** Row under the pointer, or -1. The scroll bar strip never selects a row. */
    public int rowAt(int x, int y, int scroll, int rows) {
        if (!inList(x, y) || x >= innerLeft + rowWidth()) return -1;
        int index = (y - listTop + scroll) / DirectoryPreviewLayout.ROW_HEIGHT;
        return index < rows ? index : -1;
    }
    public boolean inScrollbar(int x, int y, int rows) {
        return maxScroll(rows) > 0 && inList(x, y) && x >= innerLeft + listWidth - SCROLLBAR;
    }
    public int thumbHeight(int rows) {
        return Math.max(12, listHeight() * listHeight() / Math.max(listHeight(), rows * DirectoryPreviewLayout.ROW_HEIGHT));
    }
    public int thumbY(int scroll, int rows) {
        int max = maxScroll(rows);
        return listTop + (max == 0 ? 0 : (listHeight() - thumbHeight(rows)) * clampScroll(scroll, rows) / max);
    }
    /** Scroll that puts the thumb's top edge at {@code thumbTop}. */
    public int scrollForThumb(int thumbTop, int rows) {
        int travel = listHeight() - thumbHeight(rows);
        return travel <= 0 ? 0 : clampScroll((thumbTop - listTop) * maxScroll(rows) / travel, rows);
    }
    /** Shrinks the widest labels first, so short tabs stay readable. */
    public static int[] fitWidths(int[] wanted, int available) {
        int[] result = wanted.clone();
        int excess = -available;
        for (int value : result) excess += value;
        while (excess-- > 0) {
            int widest = 0;
            for (int i = 1; i < result.length; i++) if (result[i] > result[widest]) widest = i;
            if (result[widest] == 0) break;
            result[widest]--;
        }
        return result;
    }
}
