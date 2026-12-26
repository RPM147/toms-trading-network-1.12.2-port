package com.tom.trading.client;

/**
 * Pure row geometry shared by drawing and hit testing. Payments sit left of the arrow and sales right of it.
 * The columns fit the busiest offer on the page, so arrows line up without a gap in simple listings.
 */
public final class DirectoryPreviewLayout {
    public static final int ROW_HEIGHT = 28, CELL = 20, STAR_WIDTH = 18, ARROW_WIDTH = 16;
    public final int paymentColumns, saleColumns, offerWidth, offerX, nameWidth;

    /** Columns are the largest payment and sale counts on the page (0 to 4). */
    public DirectoryPreviewLayout(int rowWidth, int payments, int sales) {
        paymentColumns = Math.max(1, Math.min(4, payments)); saleColumns = Math.max(1, Math.min(4, sales));
        offerWidth = (paymentColumns + saleColumns) * CELL + ARROW_WIDTH;
        offerX = rowWidth - offerWidth - 2;
        nameWidth = Math.max(0, offerX - STAR_WIDTH - 4);
    }
    public int arrowX() { return offerX + paymentColumns * CELL; }
    /** Icon position for item {@code index} of {@code count}; the offer always touches the arrow. */
    public int iconX(boolean sale, int index, int count) {
        return sale ? arrowX() + ARROW_WIDTH + index * CELL + 2 : arrowX() - (count - index) * CELL + 2;
    }
    public static int iconY(int rowY) { return rowY + (ROW_HEIGHT - 16) / 2; }
    public static boolean contains(int iconX, int iconY, int mouseX, int mouseY) {
        return mouseX >= iconX - 1 && mouseX < iconX + 17 && mouseY >= iconY - 1 && mouseY < iconY + 17;
    }
}
