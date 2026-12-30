package com.feed_the_beast.ftblib.lib.math;

import net.minecraft.util.math.BlockPos;

public final class ChunkDimPos {
    public final BlockPos pos;
    public final int dim;
    public ChunkDimPos(BlockPos pos, int dim) { this.pos = pos; this.dim = dim; }
}
