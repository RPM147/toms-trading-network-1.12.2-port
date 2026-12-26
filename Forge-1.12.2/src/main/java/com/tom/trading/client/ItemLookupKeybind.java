package com.tom.trading.client;

import com.tom.trading.BuildInfo;
import com.tom.trading.directory.ItemFilter;
import com.tom.trading.item.OreFilters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.input.Keyboard;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Opens the directory for the item under the mouse, in an inventory or in JEI when it is installed. */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BuildInfo.MOD_ID, value = Side.CLIENT)
public final class ItemLookupKeybind {
    // Control keeps the default out of the way of typing in search fields.
    private static final KeyBinding FIND = new KeyBinding("key.toms_trading_network.find_item",
            KeyConflictContext.GUI, KeyModifier.CONTROL, Keyboard.KEY_G, "key.categories.toms_trading_network");
    private static Supplier<ItemStack> overlayItem = () -> ItemStack.EMPTY;
    private static BooleanSupplier overlayTyping = () -> false;
    private static boolean registered;
    private ItemLookupKeybind() {}
    public static void register() { if (!registered) { ClientRegistry.registerKeyBinding(FIND); registered = true; } }
    /** Called by the optional JEI plugin; no JEI class is named here. */
    public static void setOverlay(Supplier<ItemStack> item, BooleanSupplier typing) { overlayItem = item; overlayTyping = typing; }
    static String keyName() { return FIND.getDisplayName(); }

    @SubscribeEvent public static void keyboard(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!Keyboard.getEventKeyState() || Keyboard.isRepeatEvent() || !FIND.isActiveAndMatches(Keyboard.getEventKey())) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || mc.getConnection() == null || mc.currentScreen instanceof GuiMachineDirectory
                || !mc.player.isEntityAlive() || mc.player.isSpectator()) return;
        // Closing a screen drops the stack on the cursor.
        if (!mc.player.inventory.getItemStack().isEmpty()) return;
        try {
            // A player can rebind this to a plain letter, which JEI's search field must still receive.
            if (FIND.getKeyModifier() == KeyModifier.NONE && overlayTyping.getAsBoolean()) return;
            ItemStack stack = overlayItem.get();
            if (stack.isEmpty() && mc.currentScreen instanceof GuiContainer) {
                Slot slot = ((GuiContainer) mc.currentScreen).getSlotUnderMouse();
                if (slot != null) stack = slot.getStack();
            }
            if (OreFilters.isFilter(stack)) stack = OreFilters.sampleOf(stack);
            ItemFilter filter = LocalItemNames.filterFor(stack);
            if (filter.isEmpty()) return;
            GuiMachineDirectory directory = new GuiMachineDirectory(filter, LocalItemNames.plainName(stack));
            event.setCanceled(true);
            // The server lists machines only for players without an open container.
            mc.player.closeScreen();
            mc.displayGuiScreen(directory);
        } catch (RuntimeException | LinkageError incompatible) {
            LogManager.getLogger(BuildInfo.MOD_ID).warn("The item under the mouse could not be looked up", incompatible);
        }
    }
}
