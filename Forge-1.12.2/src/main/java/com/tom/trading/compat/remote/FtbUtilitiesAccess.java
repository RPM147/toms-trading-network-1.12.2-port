package com.tom.trading.compat.remote;

import com.tom.trading.remote.RemoteProtection;
import com.tom.trading.tile.TileVendingMachine;
import com.tom.trading.trade.TradeResultCode;
import net.minecraft.block.Block;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public final class FtbUtilitiesAccess implements RemoteProtection {
    private final Field instance, universe;
    private final Constructor<?> chunkPos;
    private final Method active, chunk, permission, team, data, status, player, hasStatus;

    public FtbUtilitiesAccess() { this(FtbUtilitiesAccess.class.getClassLoader()); }
    FtbUtilitiesAccess(ClassLoader loader) {
        try {
            String ftb = "com.feed_the_beast.ftbutilities.";
            Class<?> chunks = loader.loadClass(ftb + "data.ClaimedChunks");
            Class<?> pos = loader.loadClass("com.feed_the_beast.ftblib.lib.math.ChunkDimPos");
            Class<?> permissions = loader.loadClass(ftb + "FTBUtilitiesPermissions");
            instance = chunks.getField("instance");
            universe = chunks.getField("universe");
            active = chunks.getMethod("isActive");
            chunkPos = pos.getConstructor(BlockPos.class, int.class);
            chunk = chunks.getMethod("getChunk", pos);
            permission = permissions.getMethod("hasBlockInteractionPermission", EntityPlayer.class, Block.class);
            team = chunk.getReturnType().getMethod("getTeam");
            data = chunk.getReturnType().getMethod("getData");
            status = data.getReturnType().getMethod("getInteractWithBlocksStatus");
            player = universe.getType().getMethod("getPlayer", ICommandSender.class);
            hasStatus = team.getReturnType().getMethod("hasStatus", player.getReturnType(), status.getReturnType());
            if (instance.getType() != chunks || !Modifier.isStatic(instance.getModifiers())
                    || !Modifier.isStatic(active.getModifiers()) || !Modifier.isStatic(permission.getModifiers())
                    || active.getReturnType() != boolean.class || permission.getReturnType() != boolean.class
                    || hasStatus.getReturnType() != boolean.class) throw new IllegalStateException("Unexpected FTB Utilities API");
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
    @Override public TradeResultCode check(EntityPlayerMP viewer, TileVendingMachine target) {
        World world = target.getWorld();
        BlockPos pos = target.getPos();
        // ClaimedChunks.blockBlockInteractions uses the viewer's dimension.
        return check(viewer, pos, world.provider.getDimension(), world.getBlockState(pos).getBlock());
    }
    TradeResultCode check(EntityPlayer viewer, BlockPos pos, int dimension, Block block) {
        try {
            if (!(boolean) active.invoke(null)) return null;
            Object claims = instance.get(null);
            Object claim = chunk.invoke(claims, chunkPos.newInstance(pos, dimension));
            if (claim == null || (boolean) permission.invoke(null, viewer, block)) return null;
            Object member = player.invoke(universe.get(claims), viewer);
            Object required = status.invoke(data.invoke(claim));
            return (boolean) hasStatus.invoke(team.invoke(claim), member, required) ? null : TradeResultCode.ACCESS_DENIED;
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
