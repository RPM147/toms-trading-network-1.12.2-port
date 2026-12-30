package com.feed_the_beast.ftbutilities.data;

import com.feed_the_beast.ftblib.lib.data.Universe;
import com.feed_the_beast.ftblib.lib.math.ChunkDimPos;

public class ClaimedChunks {
    public static ClaimedChunks instance;
    public final Universe universe = new Universe();
    public ChunkDimPos queried;
    public boolean active = true;
    public static boolean isActive() { return instance.active; }
    public ClaimedChunk getChunk(ChunkDimPos pos) {
        queried = pos;
        return pos.dim == -1 ? new ClaimedChunk() : null;
    }
}
