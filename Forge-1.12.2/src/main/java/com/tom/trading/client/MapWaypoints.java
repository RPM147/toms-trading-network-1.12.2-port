package com.tom.trading.client;

import com.tom.trading.BuildInfo;
import com.tom.trading.directory.DirectoryText;
import com.tom.trading.directory.MachineAddress;
import net.minecraft.util.text.TextFormatting;
import org.apache.logging.log4j.LogManager;
import java.lang.reflect.Method;

final class MapWaypoints {
    private final Method session, sharing, add;

    private MapWaypoints() throws ReflectiveOperationException {
        Class<?> type = Class.forName("xaero.common.XaeroMinimapSession", false, MapWaypoints.class.getClassLoader());
        session = type.getMethod("getCurrentSession");
        sharing = session.getReturnType().getMethod("getWaypointSharing");
        add = sharing.getReturnType().getMethod("onWaypointAdd", String[].class);
    }
    private static class Holder {
        static MapWaypoints api = resolve();
    }
    private static MapWaypoints resolve() {
        try {
            return new MapWaypoints();
        } catch (ClassNotFoundException absent) {
            LogManager.getLogger(BuildInfo.MOD_ID).debug("Xaero's Minimap is unavailable");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            LogManager.getLogger(BuildInfo.MOD_ID).warn("Cannot resolve Xaero waypoint API", ex);
        }
        return null;
    }
    static boolean available() { return Holder.api != null; }
    static void open(String name, String defaultName, MachineAddress address) {
        MapWaypoints api = Holder.api;
        if (api == null) return;
        try {
            Object current = api.session.invoke(null);
            if (current != null) api.add.invoke(api.sharing.invoke(current), (Object) arguments(name, defaultName, address));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            Holder.api = null;
            LogManager.getLogger(BuildInfo.MOD_ID).warn("Cannot open Xaero waypoint editor", ex);
        }
    }
    private static String clean(String value) {
        String plain = DirectoryText.label(TextFormatting.getTextWithoutFormattingCodes(value)).trim();
        int end = Math.min(32, plain.length());
        if (end > 0 && Character.isHighSurrogate(plain.charAt(end - 1))) end--;
        return plain.substring(0, end).trim();
    }
    static String[] arguments(String name, String defaultName, MachineAddress address) {
        name = clean(name);
        if (name.isEmpty()) name = clean(defaultName);
        if (name.isEmpty()) name = "V";
        int first = name.codePoints().filter(Character::isLetterOrDigit).findFirst().orElse('V');
        String symbol = new String(Character.toChars(Character.toUpperCase(first)));
        String world = "Internal-dim%" + Integer.toString(address.dimension).replace("-", "^min^") + "-waypoints";
        return new String[]{"xaero_waypoint_add", name.replace(":", "^col^"), symbol.replace(":", "^col^"),
                Integer.toString(address.x), Integer.toString(address.y), Integer.toString(address.z), "14", "false", "0", world};
    }
}
