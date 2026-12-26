package com.tom.trading.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Directory control without the stone texture. Pressing, sounds and visibility stay vanilla. */
@SideOnly(Side.CLIENT)
final class FlatButton extends GuiButton {
    enum Style { NORMAL, PRIMARY, TAB }
    static final int PANEL = 0xFF1E1A15, WELL = 0xFF12100C, BORDER = 0xFF4A4238, FOCUS = 0xFF99DDFF;
    static final int TEXT = 0xFFFFFF, MUTED = 0xB9B2A6, FAINT = 0x8D867B, NOTICE = 0xE3C17D;
    private final Style style;
    /** The open tab: not clickable, but not drawn as unavailable either. */
    boolean active;
    boolean focused;
    /** Quieter text after the label, such as a count. */
    String note = "";

    FlatButton(int id, int x, int y, int width, String label, Style style) {
        super(id, x, y, width, DirectoryLayout.CONTROL, label);
        this.style = style;
    }
    static void frame(int x, int y, int width, int height, int fill, int border) {
        drawRect(x, y, x + width, y + height, border);
        drawRect(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF000000 | fill);
    }
    @Override public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
        if (!visible) return;
        hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
        boolean lit = hovered && enabled;
        int text = active || lit ? TEXT : enabled ? 0xDDDDDD : 0x6E675D;
        if (style == Style.TAB) {
            // The open tab has no bottom edge, so it reads as part of the panel below.
            drawRect(x, y, x + width, y + height, focused ? FOCUS : BORDER);
            drawRect(x + 1, y + 1, x + width - 1, active ? y + height + 1 : y + height,
                    active ? PANEL : lit ? 0xFF2F2A22 : 0xFF15120E);
            if (!active && !lit) text = MUTED;
        } else {
            int fill = !enabled ? 0x1A1712 : style == Style.PRIMARY ? (lit ? 0x4F7A48 : 0x3F5F3A) : lit ? 0x3E372D : 0x2B261F;
            frame(x, y, width, height, fill, focused ? FOCUS : style == Style.PRIMARY && enabled ? 0xFF6C9A63 : BORDER);
        }
        int labelWidth = mc.fontRenderer.getStringWidth(displayString);
        int noteWidth = note.isEmpty() ? 0 : mc.fontRenderer.getStringWidth(note) + 4;
        int start = x + (width - labelWidth - noteWidth) / 2;
        mc.fontRenderer.drawString(displayString, start, y + 4, text);
        if (noteWidth > 0) mc.fontRenderer.drawString(note, start + labelWidth + 4, y + 4, active ? NOTICE : FAINT);
    }
}
