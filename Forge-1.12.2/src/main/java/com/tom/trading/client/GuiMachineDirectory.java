package com.tom.trading.client;

import com.tom.trading.BuildInfo;
import com.tom.trading.directory.*;
import com.tom.trading.network.DirectoryNetwork;
import com.tom.trading.network.RemoteNetwork;
import com.tom.trading.remote.RemoteOpenRequest;
import com.tom.trading.remote.RemoteOpenResult;
import com.tom.trading.container.ContainerRemoteTrading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.INetHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import java.io.IOException;
import java.util.*;

/** Metadata list and correlated trade-only opening. Never looks up a client target TileEntity. */
@SideOnly(Side.CLIENT)
public final class GuiMachineDirectory extends GuiScreen {
    private static final String PREFIX = "gui.toms_trading_network.directory.";
    private static final ResourceLocation ICONS = new ResourceLocation(BuildInfo.MOD_ID, "textures/gui/directory_icons.png");
    private static final int SEARCH = -1, LIST = -2;
    private static final int PREVIOUS = 1, NEXT = 2, REFRESH = 3, DONE = 4, TAB_ALL = 5, TAB_ECONOMY = 6, HELP = 7,
            HELP_DONE = 8, HELP_PREVIOUS = 9, HELP_NEXT = 10, TAB_FAVORITES = 11, TAB_MINE = 12, SCOPE = 13, SORT = 14,
            OPEN = 15, FAVORITE = 16, MAP = 17;
    private static final int STAR_COLOR = 0xFFD66B, OWNER_COLOR = 0xA9C6D6, RECEIVE_COLOR = 0x9FD98A, PROBLEM_COLOR = 0xE08A7A;
    private static INetHandler lastSendConnection;
    private static long nextAllowedSend;
    /** Kept until the game closes; not a saved setting. */
    private static DirectorySort lastSort = DirectorySort.NAME;
    private DirectoryClientState state;
    private INetHandler connection;
    private GuiTextField search;
    private DirectoryLayout layout;
    private DirectoryPreviewLayout rowLayout;
    private DirectoryPage renderedPage;
    /** Last listing, shown dimmed and without interaction while its replacement is on the way. */
    private DirectoryPage previousPage;
    private DirectoryPage.Row previousSelection;
    private FlatButton previous, next, refresh, open, favorite, map, scope, sort;
    private final Map<DirectoryTab, FlatButton> tabs = new EnumMap<>(DirectoryTab.class);
    private final DirectoryTab initialTab;
    private final DirectoryClientState.Bookmark returnBookmark;
    private final INetHandler bookmarkConnection;
    private final ItemFilter initialItem;
    private final String initialItemName;
    private int focus = SEARCH, detailPage, scroll, thumbGrab = -1;
    private boolean details, openingMap;
    private List<String> cachedDetails;
    private String cachedFeedback;
    private DirectoryPage cachedDetailsPage;
    private DirectoryPage.Row cachedDetailsSelection;
    private int cachedDetailsWidth;
    private final RemoteOpenTracker opening = new RemoteOpenTracker();
    private String openStatus = "open_hint";
    private DirectoryPage.Row lastClicked;
    private long lastClickTime;
    private final Map<OfferPreview.Item, ItemStack> previewIcons = new HashMap<>();
    private OfferPreview.Item hoveredPreview;
    private boolean hoveredSale;
    private int previewMatrixDepth;

    public GuiMachineDirectory() { this(DirectoryTab.ALL); }
    public GuiMachineDirectory(DirectoryTab tab) { this(tab, ItemFilter.NONE, "", null, null); }
    /** Machines that sell this item. */
    public GuiMachineDirectory(ItemFilter item, String itemName) { this(DirectoryTab.ALL, item, itemName, null, null); }
    public GuiMachineDirectory(DirectoryClientState.Bookmark bookmark, INetHandler connection) {
        this(DirectoryTab.ALL, ItemFilter.NONE, "", bookmark, connection);
    }
    private GuiMachineDirectory(DirectoryTab tab, ItemFilter item, String itemName, DirectoryClientState.Bookmark bookmark, INetHandler connection) {
        initialTab = Objects.requireNonNull(tab); initialItem = item; initialItemName = itemName;
        returnBookmark = bookmark; bookmarkConnection = connection;
        if (bookmark != null) focus = LIST;
    }

    private static String tr(String key, Object... args) { return I18n.format(PREFIX + key, args); }
    private static String lower(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
    private static String machineName(MachineDirectoryEntry entry) {
        return entry.name.isEmpty() ? I18n.format("tile.toms_trading_network.vending_machine.name") : entry.name;
    }
    private static String ownerName(MachineDirectoryEntry entry) {
        if (entry.ownerId == null) return tr("ownerless");
        return entry.ownerName.isEmpty() ? entry.ownerId.toString().substring(0, 8) : entry.ownerName;
    }
    private static String location(MachineAddress address) {
        String dimension = address.dimension == 0 ? tr("dimension.overworld") : address.dimension == -1 ? tr("dimension.nether")
                : address.dimension == 1 ? tr("dimension.end") : tr("dimension.other", address.dimension);
        return tr("location", dimension, address.x, address.y, address.z);
    }
    private static String status(DirectoryPage.Row row) { return tr("row." + lower(row.state)); }
    private static boolean unavailable(DirectoryPage.Row row) {
        return row.state == DirectoryPage.State.IDENTITY_CONFLICT || row.state == DirectoryPage.State.UNSUPPORTED
                || row.state == DirectoryPage.State.REMOVED_DIMENSION;
    }
    /** The server refuses to add unverified or duplicated identities; removing them always works. */
    private static boolean canFavorite(DirectoryPage.Row row) {
        return row.entry.machineId != null && (row.favorite || (row.state != DirectoryPage.State.IDENTITY_CONFLICT
                && row.state != DirectoryPage.State.UNVERIFIED));
    }
    private String tabName(DirectoryTab tab) {
        return tab == DirectoryTab.ECONOMY && !state.specialTabName().isEmpty() ? state.specialTabName() : tr("tab." + lower(tab));
    }
    private String fit(String value, int width) {
        if (width <= 0) return "";
        return fontRenderer.getStringWidth(value) <= width ? value
                : fontRenderer.trimStringToWidth(value, Math.max(0, width - fontRenderer.getStringWidth("..."))) + "...";
    }
    private void text(String value, int x, int y, int width, int color) {
        if (width <= 0) return;
        fontRenderer.drawString(fit(value, width), x, y, color);
    }
    /** The server only uses this to order the list; out-of-world heights are clamped to a valid address. */
    private MachineAddress playerPosition() {
        return new MachineAddress(mc.player.dimension, MathHelper.clamp(MathHelper.floor(mc.player.posX), -30000000, 30000000),
                MathHelper.clamp(MathHelper.floor(mc.player.posY), 0, 255),
                MathHelper.clamp(MathHelper.floor(mc.player.posZ), -30000000, 30000000));
    }
    @Override public void initGui() {
        if (mc.player == null || mc.world == null || mc.getConnection() == null) { mc.displayGuiScreen(null); return; }
        if (state == null) {
            long now = System.nanoTime();
            long earliestSend = mc.getConnection() == lastSendConnection ? Math.max(now, nextAllowedSend) : now;
            if (mc.getConnection() != lastSendConnection) {
                lastSendConnection = null;
                nextAllowedSend = 0;
            }
            state = new DirectoryClientState(mc.player.dimension, now, earliestSend);
            state.setTab(initialTab, now); state.setSort(lastSort, now); connection = mc.getConnection();
            state.setItem(initialItem, initialItemName, now);
            state.setLocalNames(text -> {
                ItemNameIndex.Result found = LocalItemNames.get().find(text);
                return found == null ? null : found.items;
            });
            if (connection == bookmarkConnection) state.restore(returnBookmark, now);
        }
        Keyboard.enableRepeatEvents(true);
        layout = new DirectoryLayout(width, height);
        if (search != null) search.setFocused(false);
        search = new GuiTextField(0, fontRenderer, layout.innerLeft + 18, layout.searchY + 4, layout.searchWidth - 34, 10);
        search.setEnableBackgroundDrawing(false); search.setTextColor(FlatButton.TEXT);
        search.setMaxStringLength(128); search.setValidator(DirectoryText::valid); search.setText(state.search());
        search.setFocused(focus == SEARCH && !details);
        rowLayout = null; thumbGrab = -1;
        buttonList.clear(); tabs.clear();
        for (DirectoryTab tab : DirectoryTab.values()) {
            int id = tab == DirectoryTab.ALL ? TAB_ALL : tab == DirectoryTab.ECONOMY ? TAB_ECONOMY
                    : tab == DirectoryTab.FAVORITES ? TAB_FAVORITES : TAB_MINE;
            tabs.put(tab, add(id, 0, layout.tabsY, 0, "", FlatButton.Style.TAB));
        }
        int right = layout.innerLeft + layout.innerWidth;
        scope = add(SCOPE, layout.scopeX, layout.filterY, layout.filterWidth, "", FlatButton.Style.NORMAL);
        sort = add(SORT, layout.sortX, layout.filterY, layout.filterWidth, "", FlatButton.Style.NORMAL);
        int openWidth = Math.max(60, fontRenderer.getStringWidth(tr("open")) + 12);
        int closeWidth = Math.max(40, fontRenderer.getStringWidth(I18n.format("gui.done")) + 12);
        int refreshWidth = Math.max(40, fontRenderer.getStringWidth(tr("refresh")) + 12);
        int closeX = right - closeWidth, refreshX = closeX - DirectoryLayout.GAP - refreshWidth;
        if (layout.detailsVisible) {
            int y = layout.listBottom - DirectoryLayout.GAP - DirectoryLayout.CONTROL;
            boolean pin = MapWaypoints.available();
            int width = layout.openWidth(pin);
            open = add(OPEN, layout.openX(), y, width, pin ? fit(tr("open"), width - 4) : tr("open"), FlatButton.Style.PRIMARY);
            map = pin ? add(MAP, layout.mapX(), y, DirectoryLayout.CONTROL, "", FlatButton.Style.NORMAL) : null;
            favorite = add(FAVORITE, layout.favoriteX(), y, DirectoryLayout.CONTROL, "", FlatButton.Style.NORMAL);
        } else {
            open = add(OPEN, refreshX - DirectoryLayout.GAP - openWidth, layout.footerY, openWidth, tr("open"), FlatButton.Style.PRIMARY);
            favorite = map = null;
        }
        previous = add(PREVIOUS, layout.innerLeft, layout.footerY, DirectoryLayout.CONTROL, "<", FlatButton.Style.NORMAL);
        next = add(NEXT, layout.innerLeft + DirectoryLayout.CONTROL + 2, layout.footerY, DirectoryLayout.CONTROL, ">", FlatButton.Style.NORMAL);
        refresh = add(REFRESH, refreshX, layout.footerY, refreshWidth, tr("refresh"), FlatButton.Style.NORMAL);
        add(DONE, closeX, layout.footerY, closeWidth, I18n.format("gui.done"), FlatButton.Style.NORMAL);
        add(HELP, layout.left + layout.width - DirectoryLayout.CONTROL, layout.tabsY, DirectoryLayout.CONTROL, "?", FlatButton.Style.TAB);
        add(HELP_DONE, width / 2 - 40, layout.footerY, 80, I18n.format("gui.done"), FlatButton.Style.NORMAL);
        add(HELP_PREVIOUS, layout.innerLeft, layout.footerY, 70, tr("previous"), FlatButton.Style.NORMAL);
        add(HELP_NEXT, right - 70, layout.footerY, 70, tr("next"), FlatButton.Style.NORMAL);
        DirectoryPage page = viewPage();
        if (page != null) scroll = layout.clampScroll(scroll, page.rows.size());
        updateButtons();
    }
    private FlatButton add(int id, int x, int y, int width, String label, FlatButton.Style style) {
        FlatButton button = new FlatButton(id, x, y, width, label, style);
        buttonList.add(button); return button;
    }
    @Override public boolean doesGuiPauseGame() { return false; }
    @Override public void updateScreen() {
        if (state == null) return;
        if (mc.player == null || mc.world == null || mc.getConnection() != connection
                || mc.player.dimension != state.dimension || !mc.player.isEntityAlive() || mc.player.isSpectator()) {
            mc.displayGuiScreen(null); return;
        }
        search.updateCursorCounter();
        long now = System.nanoTime();
        RemoteOpenRequest expired = opening.expire(now);
        if (expired != null) { RemoteNetwork.cancel(expired); openStatus = "open_timeout"; }
        state.setPosition(playerPosition());
        // Names are usually ready before the first word is typed. A waiting search may take more of the frame.
        LocalItemNames.get().advance(state.search().isEmpty() ? 5_000_000L : 25_000_000L);
        DirectoryQuery query = state.poll(now);
        if (query != null) {
            lastSendConnection = connection;
            nextAllowedSend = now + 550_000_000L;
            DirectoryNetwork.request(query);
        }
        updateButtons();
    }
    public boolean receiveOpen(RemoteNetwork.Opened response) {
        if (state == null || !opening.accept(response.request)) return false;
        if (response.result == RemoteOpenResult.OPENED) {
            ContainerRemoteTrading container = new ContainerRemoteTrading(mc.player, response.context, null);
            mc.player.openContainer = container;
            mc.displayGuiScreen(new GuiRemoteTrading(container, state.bookmark(scroll), connection));
        } else {
            openStatus = "open_" + lower(response.result);
            if (response.result == RemoteOpenResult.STALE) { state.refresh(System.nanoTime()); renderedPage = null; }
            updateButtons();
        }
        return true;
    }
    public void receive(DirectoryPage page) {
        if (state != null && state.accept(page, System.nanoTime())) {
            renderedPage = null; rowLayout = null;
            cachedDetails = null;
            previewIcons.clear();
            if (!search.getText().equals(state.search())) search.setText(state.search());
            int restored = state.consumeRestoredScroll();
            if (state.page() != null) scroll = layout.clampScroll(restored, state.page().rows.size());
            updateButtons();
        }
    }

    /** The current listing, or the outgoing one while waiting. Only the current listing accepts input. */
    private DirectoryPage viewPage() { return state.page() != null ? state.page() : state.waiting() ? previousPage : null; }
    private DirectoryPage.Row viewSelection() {
        return state.page() != null ? state.selected() : state.waiting() ? previousSelection : null;
    }
    private boolean interactive() { return state.page() != null && !state.waiting() && !opening.waiting(); }

    private void updateButtons() {
        if (state == null || previous == null) return;
        DirectoryPage page = state.page();
        DirectoryPage.Row selected = state.selected();
        boolean changeable = !opening.waiting() && !state.favoriteChanging();
        previous.enabled = interactive() && page.query.page > 0;
        next.enabled = interactive() && page.query.page + 1 < page.pageCount();
        refresh.enabled = !state.waiting() && !opening.waiting();
        open.enabled = interactive() && selected != null && !unavailable(selected);
        if (favorite != null) favorite.enabled = interactive() && selected != null && canFavorite(selected);
        if (map != null) map.enabled = canMap(selected);
        scope.enabled = sort.enabled = changeable;
        scope.displayString = fit(tr("scope." + lower(state.scope())), scope.width - 8);
        sort.displayString = fit(tr("sort." + lower(state.sort())), sort.width - 8);
        search.setEnabled(!state.favoriteChanging());
        layoutTabs(changeable);
        for (GuiButton button : buttonList) {
            boolean help = button.id >= HELP_DONE && button.id <= HELP_NEXT;
            button.visible = details == help && (button.id != MAP || map != null);
            if (button.id == HELP_PREVIOUS) button.enabled = detailPage > 0;
            if (button.id == HELP_NEXT) button.enabled = details && detailPage + 1 < detailPages();
            ((FlatButton) button).focused = button.id == focus;
        }
    }
    /** Labels and counts arrive from the server, so the widths follow them. Counts give way before names do. */
    private void layoutTabs(boolean changeable) {
        DirectoryTab[] order = DirectoryTab.values();
        int[] wanted = new int[order.length];
        int available = layout.width - DirectoryLayout.CONTROL - 6 - 2 * (order.length - 1), total = 0, counts = 0;
        for (int i = 0; i < order.length; i++) {
            FlatButton tab = tabs.get(order[i]);
            int count = state.tabTotal(order[i]);
            tab.note = count < 0 ? "" : Integer.toString(count);
            wanted[i] = fontRenderer.getStringWidth(tabName(order[i])) + 12; total += wanted[i];
            counts += tab.note.isEmpty() ? 0 : fontRenderer.getStringWidth(tab.note) + 4;
        }
        boolean showCounts = total + counts <= available;
        for (int i = 0; i < order.length; i++) {
            FlatButton tab = tabs.get(order[i]);
            if (!showCounts) tab.note = "";
            else if (!tab.note.isEmpty()) wanted[i] += fontRenderer.getStringWidth(tab.note) + 4;
        }
        int[] widths = DirectoryLayout.fitWidths(wanted, available);
        int x = layout.left;
        for (int i = 0; i < order.length; i++) {
            FlatButton tab = tabs.get(order[i]);
            tab.x = x; tab.width = widths[i]; x += widths[i] + 2;
            tab.active = state.tab() == order[i]; tab.enabled = changeable && !tab.active;
            tab.displayString = showCounts ? tabName(order[i]) : fit(tabName(order[i]), widths[i] - 8);
        }
    }
    @Override protected void actionPerformed(GuiButton button) {
        updateButtons();
        if (!button.enabled || state == null) return;
        long now = System.nanoTime();
        switch (button.id) {
            case HELP: showDetails(true); return;
            case HELP_DONE: showDetails(false); return;
            case HELP_PREVIOUS: detailPage--; updateButtons(); return;
            case HELP_NEXT: detailPage++; updateButtons(); return;
            case DONE: mc.displayGuiScreen(null); return;
            case OPEN: openSelected(); return;
            case FAVORITE: changeFavorite(state.selected()); return;
            case MAP: addWaypoint(); return;
            case PREVIOUS: state.turnPage(-1, now); break;
            case NEXT: state.turnPage(1, now); break;
            case REFRESH: state.refresh(now); break;
            case SCOPE: state.setScope(SearchScope.values()[(state.scope().ordinal() + 1) % SearchScope.values().length], now); break;
            case SORT:
                state.setSort(DirectorySort.values()[(state.sort().ordinal() + 1) % DirectorySort.values().length], now);
                lastSort = state.sort(); break;
            default:
                for (Map.Entry<DirectoryTab, FlatButton> tab : tabs.entrySet()) if (tab.getValue() == button) {
                    state.setTab(tab.getKey(), now);
                    // Another tab's machines must not appear under this tab's name, even briefly.
                    previousPage = null; previousSelection = null; previewIcons.clear(); scroll = 0;
                }
        }
        openStatus = "open_hint"; renderedPage = null; updateButtons();
    }
    private void showDetails(boolean visible) { details = visible; detailPage = 0; setFocus(visible ? HELP_DONE : LIST); updateButtons(); }
    private void setFocus(int next) { focus = next; if (search != null) search.setFocused(next == SEARCH && !details); }
    private void cycleFocus(boolean backwards) {
        List<Integer> order = new ArrayList<>();
        if (!details) { order.add(SEARCH); order.add(LIST); }
        for (GuiButton button : buttonList) if (button.visible && button.enabled) order.add(button.id);
        if (order.isEmpty()) return;
        int current = order.indexOf(focus);
        setFocus(order.get(Math.floorMod(current + (backwards ? -1 : 1), order.size())));
        updateButtons();
    }
    private void pressFocused() {
        for (GuiButton button : buttonList) if (button.id == focus && button.visible) { actionPerformed(button); break; }
    }
    private void openSelected() {
        if (opening.waiting() || renderedPage == null || renderedPage != state.page() || state.waiting()) return;
        DirectoryPage.Row row = state.selected();
        if (row == null || !renderedPage.rows.contains(row)) return;
        if (unavailable(row)) { openStatus = "row." + lower(row.state); return; }
        RemoteOpenRequest request = opening.begin(renderedPage, row, System.nanoTime());
        if (request != null) { openStatus = "open_hint"; RemoteNetwork.request(request); updateButtons(); }
    }
    private boolean canMap(DirectoryPage.Row row) {
        return interactive() && row != null && row.state != DirectoryPage.State.REMOVED_DIMENSION && MapWaypoints.available();
    }
    private void addWaypoint() {
        DirectoryPage.Row row = state.selected();
        if (!canMap(row)) return;
        openingMap = true;
        openStatus = "open_hint";
        try {
            MapWaypoints.open(row.entry.name, I18n.format("tile.toms_trading_network.vending_machine.name"), row.entry.address);
        } finally { openingMap = false; }
        if (mc.currentScreen == this) openStatus = "open_map_failed";
        if (!MapWaypoints.available()) {
            cachedDetails = null;
            if (map != null) {
                map.enabled = false; map = null;
                open.width = layout.openWidth(false); open.displayString = tr("open");
            }
            setFocus(LIST); updateButtons();
        }
    }
    private void changeFavorite(DirectoryPage.Row row) {
        if (opening.waiting() || renderedPage == null || row == null || !canFavorite(row)) return;
        if (state.changeFavorite(renderedPage, row, scroll, System.nanoTime())) {
            renderedPage = null; cachedDetails = null; openStatus = "open_hint"; updateButtons();
        }
    }
    private void setSearch(String text) {
        search.setText(text);
        state.setSearch(text, System.nanoTime()); renderedPage = null; openStatus = "open_hint"; updateButtons();
    }
    private void showSelected() {
        int index = state.selectedIndex();
        if (index >= 0) scroll = layout.scrollTo(index, scroll, state.page().rows.size());
    }
    @Override protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (state == null) return;
        if (keyCode == Keyboard.KEY_F1 && !Keyboard.isRepeatEvent()) { showDetails(!details); return; }
        if (keyCode == Keyboard.KEY_TAB) { cycleFocus(isShiftKeyDown()); return; }
        boolean enter = keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER;
        if (details) {
            if (keyCode == Keyboard.KEY_ESCAPE) showDetails(false);
            else if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_PRIOR) detailPage = Math.max(0, detailPage - 1);
            else if (keyCode == Keyboard.KEY_DOWN || keyCode == Keyboard.KEY_NEXT) detailPage = Math.min(detailPages() - 1, detailPage + 1);
            else if (enter && !Keyboard.isRepeatEvent()) pressFocused();
            updateButtons(); return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        if (opening.waiting()) return;
        if (search == null) return;
        if (isCtrlKeyDown() && keyCode == Keyboard.KEY_F) { setFocus(SEARCH); updateButtons(); return; }
        // After a button click, Home, End, F and M return to the list. Search keeps these keys while typing.
        boolean mapKey = keyCode == Keyboard.KEY_M && MapWaypoints.available();
        if (keyCode == Keyboard.KEY_UP || keyCode == Keyboard.KEY_DOWN || keyCode == Keyboard.KEY_PRIOR || keyCode == Keyboard.KEY_NEXT
                || (focus != SEARCH && (keyCode == Keyboard.KEY_HOME || keyCode == Keyboard.KEY_END || keyCode == Keyboard.KEY_F || mapKey)))
            setFocus(LIST);
        if (focus == LIST) {
            if (keyCode == Keyboard.KEY_F && !Keyboard.isRepeatEvent()) { changeFavorite(state.selected()); return; }
            if (mapKey && !Keyboard.isRepeatEvent()) { addWaypoint(); return; }
            boolean moved = false;
            if (keyCode == Keyboard.KEY_UP) moved = state.moveSelection(-1);
            if (keyCode == Keyboard.KEY_DOWN) moved = state.moveSelection(1);
            if (keyCode == Keyboard.KEY_HOME) moved = state.selectIndex(0);
            if (keyCode == Keyboard.KEY_END && state.page() != null) moved = state.selectIndex(state.page().rows.size() - 1);
            if (moved) { showSelected(); openStatus = "open_hint"; }
            if (keyCode == Keyboard.KEY_PRIOR || keyCode == Keyboard.KEY_NEXT) {
                state.turnPage(keyCode == Keyboard.KEY_PRIOR ? -1 : 1, System.nanoTime()); renderedPage = state.page(); openStatus = "open_hint";
            }
            updateButtons();
        }
        if (enter) {
            if (Keyboard.isRepeatEvent()) return;
            if (focus == LIST) openSelected();
            else if (focus == SEARCH) {
                setFocus(LIST); if (state.selected() == null) state.selectIndex(0); showSelected(); updateButtons();
            } else pressFocused();
            return;
        }
        // A searched item leaves no text to edit, so Backspace removes it from any focus.
        if (keyCode == Keyboard.KEY_BACK && !state.item().isEmpty()) { setFocus(SEARCH); setSearch(""); updateButtons(); return; }
        String before = search.getText();
        if (search.textboxKeyTyped(typedChar, keyCode) && !before.equals(search.getText())) setSearch(search.getText());
    }
    private boolean overSearch(int x, int y) {
        return x >= layout.innerLeft && x < layout.innerLeft + layout.searchWidth
                && y >= layout.searchY && y < layout.searchY + DirectoryLayout.CONTROL;
    }
    private boolean searching() { return !search.getText().isEmpty() || !state.item().isEmpty(); }
    private boolean overClear(int x, int y) {
        return overSearch(x, y) && x >= layout.innerLeft + layout.searchWidth - 16 && searching();
    }
    @Override protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (state == null || layout == null) return;
        if (!details) {
            if (overSearch(mouseX, mouseY)) {
                boolean clear = overClear(mouseX, mouseY) || mouseButton == 1;
                if (clear && searching() && !state.favoriteChanging() && !opening.waiting()) setSearch("");
                setFocus(SEARCH);
                // The field itself is inset by the icon, so clicks on its frame also place the cursor.
                search.mouseClicked(MathHelper.clamp(mouseX, search.x, search.x + search.width - 1), search.y, 0);
            } else if (layout.inList(mouseX, mouseY)) {
                setFocus(LIST);
                if (mouseButton == 0) clickList(mouseX, mouseY);
            }
        }
        for (GuiButton button : buttonList) if (button.mousePressed(mc, mouseX, mouseY)) { setFocus(button.id); break; }
        super.mouseClicked(mouseX, mouseY, mouseButton);
        updateButtons();
    }
    private void clickList(int mouseX, int mouseY) {
        DirectoryPage page = viewPage();
        if (page == null) return;
        int rows = page.rows.size();
        if (layout.inScrollbar(mouseX, mouseY, rows)) {
            int thumb = layout.thumbY(scroll, rows), size = layout.thumbHeight(rows);
            // Clicking the track centers the thumb there; dragging continues from the same grip.
            thumbGrab = mouseY >= thumb && mouseY < thumb + size ? mouseY - thumb : size / 2;
            scroll = layout.scrollForThumb(mouseY - thumbGrab, rows);
            return;
        }
        int index = layout.rowAt(mouseX, mouseY, scroll, rows);
        if (index < 0 || !interactive() || renderedPage != page) return;
        DirectoryPage.Row row = page.rows.get(index);
        long now = Minecraft.getSystemTime();
        boolean twice = row == lastClicked && row == state.selected() && now - lastClickTime < 400L;
        if (!state.select(page, row)) return;
        openStatus = "open_hint";
        if (mouseX < layout.innerLeft + DirectoryPreviewLayout.STAR_WIDTH && canFavorite(row)) {
            lastClicked = null; changeFavorite(row); return;
        }
        lastClicked = twice ? null : row; lastClickTime = now;
        if (twice) openSelected();
    }
    @Override protected void mouseClickMove(int mouseX, int mouseY, int mouseButton, long timeSinceLastClick) {
        DirectoryPage page = state == null ? null : viewPage();
        if (thumbGrab >= 0 && page != null) scroll = layout.scrollForThumb(mouseY - thumbGrab, page.rows.size());
        super.mouseClickMove(mouseX, mouseY, mouseButton, timeSinceLastClick);
    }
    @Override protected void mouseReleased(int mouseX, int mouseY, int mouseButton) {
        thumbGrab = -1;
        super.mouseReleased(mouseX, mouseY, mouseButton);
    }
    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || state == null || layout == null) return;
        int direction = wheel > 0 ? -1 : 1;
        if (details) {
            detailPage = Math.max(0, Math.min(detailPages() - 1, detailPage + direction)); updateButtons();
        } else if (viewPage() != null) {
            scroll = layout.clampScroll(scroll + direction * DirectoryPreviewLayout.ROW_HEIGHT, viewPage().rows.size());
        }
    }
    @Override public void onGuiClosed() {
        if (search != null) search.setFocused(false);
        Keyboard.enableRepeatEvents(false);
        // Xaero can return to this same screen. No directory or trade request is pending here.
        if (openingMap) { super.onGuiClosed(); return; }
        RemoteOpenRequest cancelled = opening.close();
        if (cancelled != null && mc.getConnection() == connection) RemoteNetwork.cancel(cancelled);
        if (state != null) state.close();
        renderedPage = null; previousPage = null; previousSelection = null; lastClicked = null;
        previewIcons.clear();
        super.onGuiClosed();
    }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        if (state == null || layout == null) return;
        renderedPage = state.page();
        if (renderedPage != null) { previousPage = renderedPage; previousSelection = state.selected(); }
        hoveredPreview = null;
        previewMatrixDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        FlatButton.frame(layout.left, layout.panelTop, layout.width, layout.panelBottom - layout.panelTop, FlatButton.PANEL, FlatButton.BORDER);
        if (details) drawDetails();
        else {
            drawSearch(mouseX, mouseY);
            drawList(mouseX, mouseY);
            if (layout.detailsVisible) drawSelection(mouseX, mouseY);
            drawFooter();
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (details) return;
        if (map != null) icon(40, 9, 11, map.x + 4, map.y + 2, FlatButton.FOCUS, map.enabled ? 1 : 0.4f);
        if (favorite != null) {
            DirectoryPage.Row selected = viewSelection();
            drawStar(selected != null && selected.favorite, favorite.x + 4, favorite.y + 3, favorite.enabled ? 1 : 0.4f);
        }
        List<String> tooltip = tooltip(mouseX, mouseY);
        if (!tooltip.isEmpty()) drawHoveringText(tooltip, mouseX, mouseY);
    }
    private void icon(int u, int width, int height, int x, int y, int color, float brightness) {
        GlStateManager.enableBlend(); GlStateManager.enableAlpha();
        GlStateManager.color((color >> 16 & 255) / 255f * brightness, (color >> 8 & 255) / 255f * brightness, (color & 255) / 255f * brightness, 1);
        mc.getTextureManager().bindTexture(ICONS);
        drawModalRectWithCustomSizedTexture(x, y, u, 0, width, height, 64, 16);
        GlStateManager.color(1, 1, 1, 1);
    }
    private void drawStar(boolean filled, int x, int y, float brightness) {
        icon(filled ? 10 : 0, 9, 9, x, y, filled ? STAR_COLOR : FlatButton.FAINT, brightness);
    }
    private void drawSearch(int mouseX, int mouseY) {
        FlatButton.frame(layout.innerLeft, layout.searchY, layout.searchWidth, DirectoryLayout.CONTROL, FlatButton.WELL,
                focus == SEARCH ? FlatButton.FOCUS : FlatButton.BORDER);
        if (state.item().isEmpty()) {
            icon(20, 9, 9, layout.innerLeft + 5, layout.searchY + 4, FlatButton.FAINT, 1);
            search.drawTextBox();
            if (search.getText().isEmpty() && !search.isFocused())
                text(tr("search_hint"), search.x, search.y, search.width, FlatButton.FAINT);
        } else drawSearchedItem();
        if (searching()) fontRenderer.drawString("x", layout.innerLeft + layout.searchWidth - 11, layout.searchY + 4,
                overClear(mouseX, mouseY) ? FlatButton.TEXT : FlatButton.FAINT);
    }
    private void drawSearchedItem() {
        state.item().forEach((id, metadata) -> {
            OfferPreview.Item shown = new OfferPreview.Item(id, metadata == ItemFilter.ANY_METADATA ? 0 : metadata, 1, "", "", false, false);
            GlStateManager.pushMatrix();
            // The field is as tall as an icon, so the item is drawn slightly smaller to keep the frame visible.
            GlStateManager.translate(layout.innerLeft + 3, layout.searchY + 2, 0); GlStateManager.scale(0.75f, 0.75f, 1);
            previewMatrixDepth++;
            try { drawItem(shown, 0, 0, false); }
            finally { previewMatrixDepth--; GlStateManager.popMatrix(); }
        });
        text(state.itemName(), search.x + 1, search.y, search.width, FlatButton.NOTICE);
    }
    private void clip(int x, int y, int width, int height) {
        int scale = new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * scale, mc.displayHeight - (y + height) * scale, width * scale, height * scale);
    }
    private void drawList(int mouseX, int mouseY) {
        FlatButton.frame(layout.innerLeft - 1, layout.listTop - 1, layout.listWidth + 2, layout.listHeight() + 2, FlatButton.WELL,
                focus == LIST ? 0xFF5F8296 : 0xFF2B261F);
        DirectoryPage page = viewPage();
        if (page == null || page.rows.isEmpty()) { drawEmpty(page); return; }
        int rows = page.rows.size();
        if (rowLayout == null) {
            int payments = 0, sales = 0;
            for (DirectoryPage.Row row : page.rows) {
                payments = Math.max(payments, row.entry.preview.payment.size()); sales = Math.max(sales, row.entry.preview.sale.size());
            }
            rowLayout = new DirectoryPreviewLayout(layout.rowWidth(), payments, sales);
        }
        scroll = layout.clampScroll(scroll, rows);
        boolean live = renderedPage != null && !opening.waiting();
        int hovered = live ? layout.rowAt(mouseX, mouseY, scroll, rows) : -1;
        DirectoryPage.Row selected = viewSelection();
        clip(layout.innerLeft, layout.listTop, layout.listWidth, layout.listHeight());
        try {
            int first = scroll / DirectoryPreviewLayout.ROW_HEIGHT;
            for (int i = first; i < rows; i++) {
                int y = layout.listTop + i * DirectoryPreviewLayout.ROW_HEIGHT - scroll;
                if (y >= layout.listBottom) break;
                DirectoryPage.Row row = page.rows.get(i);
                drawRow(row, y, row.sameTarget(selected), i == hovered, mouseX, mouseY, live);
            }
            GlStateManager.disableDepth();
            if (!live) drawRect(layout.innerLeft, layout.listTop, layout.innerLeft + layout.listWidth, layout.listBottom, 0x9012100C);
        } finally { GL11.glDisable(GL11.GL_SCISSOR_TEST); }
        if (layout.maxScroll(rows) > 0) {
            int x = layout.innerLeft + layout.listWidth - DirectoryLayout.SCROLLBAR, y = layout.thumbY(scroll, rows);
            drawRect(x, layout.listTop, x + DirectoryLayout.SCROLLBAR, layout.listBottom, 0xFF1E1A15);
            drawRect(x + 1, y, x + DirectoryLayout.SCROLLBAR - 1, y + layout.thumbHeight(rows),
                    thumbGrab >= 0 || layout.inScrollbar(mouseX, mouseY, rows) ? 0xFFB9B2A6 : 0xFF6E675D);
        }
        if (!live && state.page() == null) {
            String loading = tr(state.status());
            int textWidth = Math.min(layout.listWidth - 24, fontRenderer.getStringWidth(loading));
            int x = layout.innerLeft + (layout.listWidth - textWidth) / 2, y = layout.listTop + layout.listHeight() / 2 - 4;
            FlatButton.frame(x - 6, y - 5, textWidth + 12, 18, FlatButton.PANEL, FlatButton.BORDER);
            text(loading, x, y, textWidth, FlatButton.NOTICE);
        }
    }
    private void drawEmpty(DirectoryPage page) {
        String key = page == null ? state.status() : !state.item().isEmpty() ? (state.scope() == SearchScope.SOLD ? "item_empty" : "item_empty_scope") : !state.search().isEmpty() || state.tab() == DirectoryTab.ALL ? "empty"
                : "tab." + lower(state.tab()) + "_empty";
        List<String> lines = fontRenderer.listFormattedStringToWidth(tr(key), layout.listWidth - 24);
        int y = layout.listTop + Math.max(4, (layout.listHeight() - lines.size() * 10) / 2);
        for (String line : lines) {
            fontRenderer.drawString(line, layout.innerLeft + (layout.listWidth - fontRenderer.getStringWidth(line)) / 2, y,
                    page == null ? FlatButton.NOTICE : FlatButton.MUTED);
            y += 10;
        }
    }
    private void drawRow(DirectoryPage.Row row, int y, boolean selected, boolean hovered, int mouseX, int mouseY, boolean live) {
        MachineDirectoryEntry entry = row.entry;
        int x = layout.innerLeft, right = x + layout.rowWidth(), bottom = y + DirectoryPreviewLayout.ROW_HEIGHT;
        if (selected || hovered) drawRect(x, y, right, bottom - 1, selected ? 0xFF2F3B42 : 0xFF231F18);
        if (selected) drawRect(x, y, x + 2, bottom - 1, FlatButton.FOCUS);
        drawRect(x, bottom - 1, right, bottom, 0xFF2B261F);
        if (canFavorite(row)) {
            boolean over = hovered && mouseX < x + DirectoryPreviewLayout.STAR_WIDTH;
            drawStar(row.favorite, x + 5, y + 9, over ? 1.4f : 1);
        }
        int textX = x + DirectoryPreviewLayout.STAR_WIDTH;
        boolean offer = !entry.preview.payment.isEmpty() || !entry.preview.sale.isEmpty();
        String owner = ownerName(entry);
        if (!offer) owner += " - " + tr(entry.preview.known ? "preview_unconfigured" : "preview_unknown");
        // Rows without icons use their empty offer columns for the explanation.
        int textWidth = offer ? rowLayout.nameWidth : layout.rowWidth() - DirectoryPreviewLayout.STAR_WIDTH - 4;
        text(machineName(entry), textX, y + 5, textWidth, unavailable(row) ? PROBLEM_COLOR : FlatButton.TEXT);
        text(owner, textX, y + 16, textWidth, OWNER_COLOR);
        if (!offer) return;
        icon(30, 10, 7, x + rowLayout.arrowX() + 3, y + 10, FlatButton.NOTICE, 1);
        drawOffer(entry.preview.payment, false, x, y, mouseX, mouseY, live);
        drawOffer(entry.preview.sale, true, x, y, mouseX, mouseY, live);
    }
    private void drawOffer(List<OfferPreview.Item> items, boolean sale, int x, int y, int mouseX, int mouseY, boolean live) {
        for (int i = 0; i < items.size(); i++) {
            int iconX = x + rowLayout.iconX(sale, i, items.size()), iconY = DirectoryPreviewLayout.iconY(y);
            drawItem(items.get(i), iconX, iconY, true);
            if (live && layout.inList(mouseX, mouseY) && DirectoryPreviewLayout.contains(iconX, iconY, mouseX, mouseY)) {
                hoveredPreview = items.get(i); hoveredSale = sale;
            }
        }
    }
    /** Selected machine beside the list. Everything here is the recorded offer, not live stock. */
    private void drawSelection(int mouseX, int mouseY) {
        FlatButton.frame(layout.detailsLeft, layout.listTop - 1, layout.detailsWidth, layout.listHeight() + 2, 0x26211A, 0xFF2B261F);
        int x = layout.detailsLeft + 7, width = layout.detailsWidth - 14, y = layout.listTop + 6, bottom = open.y - 4;
        DirectoryPage.Row row = viewSelection();
        if (row == null) {
            for (String line : fontRenderer.listFormattedStringToWidth(tr("select_hint"), width)) {
                if (y + 9 > bottom) break;
                fontRenderer.drawString(line, x, y, FlatButton.FAINT); y += 10;
            }
            return;
        }
        MachineDirectoryEntry entry = row.entry;
        List<String> name = fontRenderer.listFormattedStringToWidth(machineName(entry), width);
        for (int i = 0; i < Math.min(2, name.size()); i++, y += 10)
            text(name.get(i) + (i == 1 && name.size() > 2 ? "..." : ""), x, y, width, FlatButton.TEXT);
        text(tr("owner", ownerName(entry)), x, y, width, OWNER_COLOR); y += 14;
        List<String> notes = new ArrayList<>();
        if (row.state != DirectoryPage.State.RECORDED) notes.addAll(fontRenderer.listFormattedStringToWidth(status(row), width));
        int problems = notes.size();
        notes.add(location(entry.address));
        if (entry.address.dimension == mc.player.dimension)
            notes.add(tr("distance", (long) Math.sqrt(DirectorySort.squaredDistance(playerPosition(), entry.address))));
        OfferPreview offer = entry.preview;
        if (offer.known && !(offer.payment.isEmpty() && offer.sale.isEmpty())) {
            int items = Math.max(1, offer.payment.size()) + Math.max(1, offer.sale.size());
            // Up to eight items: large lines with icons when they fit, plain text lines otherwise.
            boolean icons = y + 28 + items * 18 + notes.size() * 10 <= bottom;
            y = drawItems(tr("you_pay"), FlatButton.NOTICE, offer.payment, false, x, y, width, bottom, icons, mouseX, mouseY) + 3;
            y = drawItems(tr("you_receive"), RECEIVE_COLOR, offer.sale, true, x, y, width, bottom, icons, mouseX, mouseY) + 3;
        } else {
            text(tr(offer.known ? "preview_unconfigured" : "preview_unknown"), x, y, width, FlatButton.FAINT); y += 14;
        }
        for (int i = 0; i < notes.size() && y + 9 <= bottom; i++, y += 10)
            text(notes.get(i), x, y, width, i < problems ? unavailable(row) ? PROBLEM_COLOR : FlatButton.NOTICE : FlatButton.FAINT);
    }
    private int drawItems(String title, int color, List<OfferPreview.Item> items, boolean sale, int x, int y, int width, int bottom,
                          boolean icons, int mouseX, int mouseY) {
        if (y + 9 > bottom) return y;
        text(title, x, y, width, color); y += 11;
        if (items.isEmpty()) { text(tr("preview_none"), x, y, width, FlatButton.FAINT); return y + (icons ? 18 : 10); }
        for (OfferPreview.Item item : items) {
            int height = icons ? 18 : 10;
            if (y + height > bottom) break;
            if (icons) drawItem(item, x, y, false);
            int inset = icons ? 20 : 4;
            text(tr("item_count", item.quantity, previewName(item)), x + inset, y + (icons ? 4 : 0), width - inset, 0xDDDDDD);
            if (renderedPage != null && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height) {
                hoveredPreview = item; hoveredSale = sale;
            }
            y += height;
        }
        return y;
    }
    private boolean tooBroad() {
        ItemNameIndex.Result found = LocalItemNames.get().find(state.search());
        return found != null && found.truncated;
    }
    private void drawFooter() {
        boolean idle = !opening.waiting() && openStatus.equals("open_hint");
        // Without a listing, its status is already written in the list area.
        boolean broad = idle && state.page() != null && !state.search().isEmpty() && tooBroad();
        List<String> lines = idle && state.page() == null ? Collections.emptyList()
                : fontRenderer.listFormattedStringToWidth(broad ? tr("search_broad") : feedbackText(), layout.innerWidth);
        for (int i = 0; i < Math.min(layout.feedbackLines, lines.size()); i++) {
            boolean more = i == layout.feedbackLines - 1 && lines.size() > layout.feedbackLines;
            String suffix = more ? "... [F1]" : "";
            text(more ? fontRenderer.trimStringToWidth(lines.get(i), layout.innerWidth - fontRenderer.getStringWidth(suffix)) + suffix
                    : lines.get(i), layout.innerLeft, layout.feedbackY + i * 10, layout.innerWidth, idle && !broad ? FlatButton.FAINT : FlatButton.NOTICE);
        }
        DirectoryPage page = viewPage();
        if (page == null) return;
        int x = next.x + next.width + 6, available = (layout.detailsVisible ? refresh.x : open.x) - 6 - x;
        String full = tr("page", page.query.page + 1, page.pageCount(), page.total);
        text(fontRenderer.getStringWidth(full) <= available ? full : (page.query.page + 1) + " / " + page.pageCount(),
                x, layout.footerY + 4, available, FlatButton.MUTED);
    }

    private static boolean over(GuiButton button, int mouseX, int mouseY) {
        return button != null && button.visible && mouseX >= button.x && mouseX < button.x + button.width
                && mouseY >= button.y && mouseY < button.y + button.height;
    }
    private List<String> tooltip(int mouseX, int mouseY) {
        int width = Math.max(120, Math.min(260, layout.innerWidth - 24));
        for (Map.Entry<DirectoryTab, FlatButton> tab : tabs.entrySet()) if (over(tab.getValue(), mouseX, mouseY)) {
            String name = tabName(tab.getKey());
            // Repeating a name that is already readable would only cover the list.
            return name.equals(tab.getValue().displayString) ? Collections.emptyList() : fontRenderer.listFormattedStringToWidth(name, width);
        }
        String key = over(scope, mouseX, mouseY) ? "scope_help" : over(sort, mouseX, mouseY) ? "sort_help"
                : over(map, mouseX, mouseY) ? "map_help"
                : over(favorite, mouseX, mouseY) && favorite.enabled ? state.selected().favorite ? "favorite_remove" : "favorite_add" : null;
        if (key != null) return fontRenderer.listFormattedStringToWidth(tr(key), width);
        List<String> lines = new ArrayList<>();
        if (hoveredPreview != null) {
            lines.add(previewName(hoveredPreview));
            lines.add(tr(hoveredSale ? "preview_receive" : "preview_pay", hoveredPreview.quantity));
            if (!hoveredPreview.oreName.isEmpty()) lines.add(tr("preview_group", hoveredPreview.oreName));
            else if (hoveredPreview.tagged || hoveredPreview.matchNbt)
                lines.add(tr(hoveredPreview.matchNbt ? "preview_nbt_exact" : "preview_nbt_any"));
            if (hoveredPreview.tagged) lines.add(tr("preview_generic_icon"));
            lines.add(tr("preview_cached"));
        } else if (renderedPage != null && !opening.waiting()) {
            int index = layout.rowAt(mouseX, mouseY, scroll, renderedPage.rows.size());
            if (index < 0) return lines;
            DirectoryPage.Row row = renderedPage.rows.get(index);
            if (mouseX < layout.innerLeft + DirectoryPreviewLayout.STAR_WIDTH) {
                if (canFavorite(row)) lines.add(tr(row.favorite ? "favorite_remove" : "favorite_add"));
            } else if (!layout.detailsVisible) {
                // Narrow screens have no panel, so the same facts appear here.
                lines.add(machineName(row.entry)); lines.add(tr("owner", ownerName(row.entry))); lines.add(location(row.entry.address));
                if (row.state != DirectoryPage.State.RECORDED) lines.add(status(row));
                appendOfferLines(lines, row.entry.preview, false);
            }
        }
        List<String> wrapped = new ArrayList<>();
        for (String line : lines) wrapped.addAll(fontRenderer.listFormattedStringToWidth(line, width));
        return wrapped;
    }
    private String feedbackText() {
        return tr(opening.waiting() ? "open_pending" : !openStatus.equals("open_hint") ? openStatus
                : state.page() == null ? state.status() : "open_hint");
    }
    private void appendOfferLines(List<String> lines, OfferPreview preview, boolean ids) {
        if (!preview.known) return;
        for (OfferPreview.Item item : preview.payment) lines.add(tr("price", offerLine(item, ids)));
        for (OfferPreview.Item item : preview.sale) lines.add(tr("product", offerLine(item, ids)));
    }
    private String offerLine(OfferPreview.Item item, boolean ids) {
        return tr("item_count", item.quantity, previewName(item)) + (ids ? " (" + item.itemId + " @ " + item.metadata + ")" : "");
    }
    private List<String> detailLines() {
        String feedback = feedbackText();
        if (cachedDetails != null && layout.width == cachedDetailsWidth && feedback.equals(cachedFeedback)
                && cachedDetailsPage == state.page() && cachedDetailsSelection == state.selected()) return cachedDetails;
        List<String> text = new ArrayList<>();
        DirectoryPage.Row selected = state.selected();
        if (!feedback.equals(tr("open_hint"))) text.add(feedback);
        if (selected != null) {
            MachineDirectoryEntry entry = selected.entry;
            text.add(machineName(entry)); text.add(tr("owner", ownerName(entry))); text.add(status(selected));
            text.add(location(entry.address));
            text.add(tr("machine_id", entry.machineId == null ? tr("pending_identity") : entry.machineId.toString()));
            text.add(tr("owner_id", entry.ownerId == null ? "-" : entry.ownerId.toString()));
            appendOfferLines(text, entry.preview, true);
            text.add(tr(entry.preview.known ? "preview_cached" : "preview_unknown_hint")); text.add(tr("access_unchecked"));
        }
        text.add(tr("keyboard_help")); text.add(tr("search_help"));
        text.add(tr("item_help", ItemLookupKeybind.keyName())); text.add(tr("scope_help")); text.add(tr("sort_help"));
        text.add(tr("favorites_help"));
        if (MapWaypoints.available()) text.add("M - " + tr("map_help"));
        text.add(tr("tab.shared_name", tabName(DirectoryTab.ECONOMY)));
        if (state.page() != null) text.add(tr(state.page().backfillComplete ? "coverage_snapshot" : "coverage_incomplete"));
        List<String> wrapped = new ArrayList<>();
        for (String line : text) { wrapped.addAll(fontRenderer.listFormattedStringToWidth(line, layout.width - 32)); wrapped.add(""); }
        cachedDetails = wrapped; cachedDetailsWidth = layout.width; cachedFeedback = feedback;
        cachedDetailsPage = state.page(); cachedDetailsSelection = selected; return wrapped;
    }
    private int detailRows() { return Math.max(1, (layout.footerY - layout.panelTop - 32) / 10); }
    private int detailPages() { return Math.max(1, (detailLines().size() + detailRows() - 1) / detailRows()); }
    private void drawDetails() {
        List<String> lines = detailLines(); int rows = detailRows();
        detailPage = Math.max(0, Math.min(detailPage, detailPages() - 1));
        drawCenteredString(fontRenderer, tr("details_title", detailPage + 1, detailPages()), width / 2, layout.panelTop + 8, 0xFFFFFF);
        for (int i = 0, start = detailPage * rows; i < rows && start + i < lines.size(); i++)
            fontRenderer.drawString(lines.get(start + i), layout.left + 16, layout.panelTop + 26 + i * 10, 0xDDDDDD);
    }

    private ItemStack previewIcon(OfferPreview.Item preview) {
        return previewIcons.computeIfAbsent(preview, key -> {
            try {
                ResourceLocation id = new ResourceLocation(key.itemId);
                // RegistryDefaulted must not turn an absent mod item into a misleading default icon.
                Item item = Item.REGISTRY.containsKey(id) ? Item.REGISTRY.getObject(id) : null;
                return item == null ? ItemStack.EMPTY : new ItemStack(item, 1, key.metadata);
            } catch (RuntimeException | LinkageError unavailable) { return ItemStack.EMPTY; }
        });
    }
    private String previewName(OfferPreview.Item preview) {
        // The player's own language, which the search understands too. Custom data can carry a custom name, so
        // those items keep the recorded one.
        if (!preview.tagged) {
            ItemStack stack = previewIcon(preview);
            try {
                String local = stack.isEmpty() ? "" : LocalItemNames.plainName(stack);
                if (!local.isEmpty()) return local;
            } catch (RuntimeException | LinkageError unavailable) { /* Use the recorded name. */ }
        }
        return preview.name.isEmpty() ? preview.itemId : preview.name;
    }
    private void drawItem(OfferPreview.Item preview, int x, int y, boolean counted) {
        String count = Integer.toString(preview.quantity);
        // Four digits are wider than an icon. They are drawn smaller instead of covering the next one.
        boolean small = count.length() > 3;
        drawRect(x - 1, y - 1, x + 17, y + 17, 0xFF1E1A15);
        boolean drawn = false;
        float previousZ = itemRender.zLevel;
        try {
            ItemStack stack = previewIcon(preview);
            if (!stack.isEmpty()) {
                RenderHelper.enableGUIStandardItemLighting(); GlStateManager.enableDepth();
                GlStateManager.color(1, 1, 1, 1);
                itemRender.renderItemAndEffectIntoGUI(stack, x, y);
                itemRender.renderItemOverlayIntoGUI(fontRenderer, stack, x, y, counted && !small ? count : "");
                drawn = true;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // Some mod renderers require private NBT. Keep the list usable with a labeled fallback.
            previewIcons.put(preview, ItemStack.EMPTY);
            // Vanilla's renderer does not unwind its matrix/zLevel on a rendering exception.
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
            while (depth-- > previewMatrixDepth) GlStateManager.popMatrix();
            mc.getTextureManager().getTexture(TextureMap.LOCATION_BLOCKS_TEXTURE).restoreLastBlurMipmap();
        } finally {
            itemRender.zLevel = previousZ;
            RenderHelper.disableStandardItemLighting(); GlStateManager.disableDepth();
            GlStateManager.disableRescaleNormal(); GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D(); GlStateManager.disableBlend(); GlStateManager.color(1, 1, 1, 1);
        }
        if (!drawn) fontRenderer.drawString("?", x + 5, y + (counted ? 0 : 4), FlatButton.NOTICE);
        if (counted && (small || !drawn)) {
            float size = small ? 2 / 3f : 1;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 17 - fontRenderer.getStringWidth(count) * size, y + 17 - 8 * size, 0);
            GlStateManager.scale(size, size, 1);
            fontRenderer.drawStringWithShadow(count, 0, 0, FlatButton.TEXT);
            GlStateManager.popMatrix();
        }
    }
}
