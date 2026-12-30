package com.tom.trading.compat.remote;

import com.feed_the_beast.ftblib.lib.math.ChunkDimPos;
import com.feed_the_beast.ftbutilities.FTBUtilitiesPermissions;
import com.feed_the_beast.ftbutilities.data.ClaimedChunk;
import com.feed_the_beast.ftbutilities.data.ClaimedChunks;
import com.tom.trading.trade.TradeResultCode;
import net.minecraft.util.math.BlockPos;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.InvocationTargetException;
import static org.junit.Assert.*;

public class FtbUtilitiesAccessTest {
    private final FtbUtilitiesAccess access = new FtbUtilitiesAccess();
    private final BlockPos pos = new BlockPos(-33, 65, 102);

    @Before public void setUp() { ClaimedChunks.instance = new ClaimedChunks(); }
    @After public void reset() { ClaimedChunks.instance = null; FTBUtilitiesPermissions.allowed = false; }

    @Test public void inactiveSkipsLookup() {
        ClaimedChunks.instance.active = false;
        assertNull(access.check(null, pos, -1, null));
        assertNull(ClaimedChunks.instance.queried);
    }
    @Test public void unclaimedAllows() { assertNull(access.check(null, pos, 0, null)); }
    @Test public void permissionAllowsStranger() {
        FTBUtilitiesPermissions.allowed = true;
        assertNull(access.check(null, pos, -1, null));
    }
    @Test public void memberMeetsRequiredStatus() {
        ClaimedChunks.instance.universe.player.member = true;
        assertNull(access.check(null, pos, -1, null));
    }
    @Test public void strangerDenied() {
        assertEquals(TradeResultCode.ACCESS_DENIED, access.check(null, pos, -1, null));
    }
    @Test public void samePositionUsesTargetDimension() {
        assertNull(access.check(null, pos, 0, null));
        assertEquals(TradeResultCode.ACCESS_DENIED, access.check(null, pos, -1, null));
        assertEquals(-1, ClaimedChunks.instance.queried.dim);
        assertEquals(pos, ClaimedChunks.instance.queried.pos);
    }
    @Test public void queryFailureReachesRemoteAccess() {
        ClaimedChunks.instance = new ClaimedChunks() {
            @Override public ClaimedChunk getChunk(ChunkDimPos pos) { throw new IllegalArgumentException(); }
        };
        RuntimeException failure = assertThrows(RuntimeException.class, () -> access.check(null, pos, -1, null));
        assertTrue(failure.getCause() instanceof InvocationTargetException);
        assertTrue(failure.getCause().getCause() instanceof IllegalArgumentException);
    }
    @Test public void missingPermissionMethodFailsAtConstruction() {
        ClassLoader incomplete = new ClassLoader(getClass().getClassLoader()) {
            @Override public Class<?> loadClass(String name) throws ClassNotFoundException {
                return name.equals(FTBUtilitiesPermissions.class.getName()) ? Object.class : super.loadClass(name);
            }
        };
        assertTrue(assertThrows(IllegalStateException.class, () -> new FtbUtilitiesAccess(incomplete))
                .getCause() instanceof NoSuchMethodException);
    }
}
