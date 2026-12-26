package com.tom.trading.item;

import com.tom.trading.directory.ItemFilter;
import net.minecraft.init.Bootstrap;
import org.junit.*;
import java.util.Collections;
import static org.junit.Assert.*;

public class OreFiltersLookupTest {
    @BeforeClass public static void bootstrap() { Bootstrap.register(); }
    @Test public void groupsComeFromTheServerRegistryForExactAndWornItems() {
        assertEquals(ItemFilter.of("minecraft:iron_ingot", 0).withGroups(Collections.singleton("ingotIron")),
                OreFilters.withGroups(ItemFilter.of("minecraft:iron_ingot", 0)));
        assertEquals(ItemFilter.of("minecraft:stick", ItemFilter.ANY_METADATA).withGroups(Collections.singleton("stickWood")),
                OreFilters.withGroups(ItemFilter.of("minecraft:stick", ItemFilter.ANY_METADATA)));
        ItemFilter unknown = ItemFilter.of("missing:item", 0);
        assertEquals(unknown, OreFilters.withGroups(unknown)); assertSame(ItemFilter.NONE, OreFilters.withGroups(ItemFilter.NONE));
    }
}
